package com.example.smarttextbook.download

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.smarttextbook.data.AuthRepository
import com.example.smarttextbook.data.SettingsRepository
import com.example.smarttextbook.data.SmartEduApi
import com.example.smarttextbook.data.Textbook
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * 应用内下载器：单例（随 AppContainer 创建），支持断点续传、暂停、进度和速度。
 *
 * 下载文件保存在 App 专属外部目录，卸载 App 会一起删除；
 * 需要长期保存时用「另存为 / 分享」导出。
 */
class DownloadManager(
    private val context: Context,
    private val api: SmartEduApi,
    private val settings: SettingsRepository,
    private val auth: AuthRepository
) {

    enum class Status { QUEUED, RESOLVING, RUNNING, PAUSED, DONE, FAILED }

    data class Task(
        val id: String,
        val title: String,
        val coverUrl: String,
        val total: Long = 0L,
        val done: Long = 0L,
        val status: Status = Status.QUEUED,
        val speed: Long = 0L,
        val error: String? = null,
        val fileName: String = ""
    ) {
        val progress: Float
            get() = if (total > 0L) (done.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobs = ConcurrentHashMap<String, Job>()
    private val calls = ConcurrentHashMap<String, Call>()
    private val prefs = context.getSharedPreferences("library", Context.MODE_PRIVATE)

    private val _tasks = MutableStateFlow<Map<String, Task>>(emptyMap())
    val tasks: StateFlow<Map<String, Task>> = _tasks.asStateFlow()

    init {
        scope.launch { _tasks.value = loadStored() }
    }

    // ---------------------------------------------------------------- 目录

    fun downloadDir(): File {
        val base = context.getExternalFilesDir(null) ?: context.filesDir
        val dir = File(base, "Download")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun fileFor(fileName: String): File = File(downloadDir(), fileName)

    fun fileOf(task: Task): File = File(downloadDir(), task.fileName.ifBlank { "${task.id}.pdf" })

    fun totalDownloadedBytes(): Long =
        _tasks.value.values.filter { it.status == Status.DONE }.sumOf { it.total }

    // ---------------------------------------------------------------- 操作

    fun start(book: Textbook) {
        val existing = _tasks.value[book.id]
        if (existing != null && (existing.status == Status.RUNNING ||
                existing.status == Status.RESOLVING || existing.status == Status.QUEUED)
        ) {
            return
        }
        val target = File(downloadDir(), "${book.id}.pdf")
        if (existing?.status == Status.DONE && target.exists()) return

        _tasks.update { current ->
            current + (book.id to Task(
                id = book.id,
                title = book.title,
                coverUrl = book.coverUrl,
                total = book.size,
                fileName = target.name
            ))
        }
        launchTask(book.id)
    }

    fun pause(id: String) {
        val task = _tasks.value[id] ?: return
        if (task.status != Status.RUNNING && task.status != Status.RESOLVING && task.status != Status.QUEUED) {
            return
        }
        mutate(id) { it.copy(status = Status.PAUSED, speed = 0L) }
        calls[id]?.cancel()
        jobs[id]?.cancel()
    }

    fun resume(id: String) {
        val task = _tasks.value[id] ?: return
        if (task.status == Status.DONE) return
        launchTask(id)
    }

    fun remove(id: String) {
        calls[id]?.cancel()
        jobs[id]?.cancel()
        calls.remove(id)
        jobs.remove(id)
        File(downloadDir(), "$id.pdf").delete()
        File(downloadDir(), "$id.pdf.part").delete()
        _tasks.update { it - id }
        persist()
    }

    fun clearAll() {
        _tasks.value.keys.toList().forEach { remove(it) }
        persist()
    }

    // ---------------------------------------------------------------- 内部实现

    private fun launchTask(id: String) {
        jobs[id]?.cancel()
        jobs[id] = scope.launch {
            try {
                if (_tasks.value[id] == null) return@launch
                if (settings.wifiOnly.value && !isOnWifi()) {
                    throw IOException("已开启「仅 WLAN 下载」，请连接 WLAN 后重试")
                }
                mutate(id) { it.copy(status = Status.RESOLVING, error = null) }
                val pdf = api.resolvePdf(id)
                currentCoroutineContext().ensureActive()
                val url = if (auth.buildNdAuth(pdf.privateUrl) != null) {
                    pdf.privateUrl
                } else {
                    pdf.publicUrl
                }
                mutate(id) { it.copy(status = Status.RUNNING, total = maxOf(it.total, pdf.size)) }
                perform(id, url)
            } catch (e: CancellationException) {
                // 任务被取消（暂停 / 删除）；如果状态还停在运行中，回写为暂停
                mutate(id) { task ->
                    if (task.status == Status.RUNNING || task.status == Status.RESOLVING) {
                        task.copy(status = Status.PAUSED, speed = 0L)
                    } else {
                        task
                    }
                }
                throw e
            } catch (e: Exception) {
                if (!isActive) return@launch
                mutate(id) {
                    it.copy(status = Status.FAILED, error = e.message ?: "下载失败", speed = 0L)
                }
            } finally {
                calls.remove(id)
            }
        }
    }

    private suspend fun perform(id: String, url: String) {
        val dir = downloadDir()
        val partFile = File(dir, "$id.pdf.part")
        val target = File(dir, "$id.pdf")
        val offset = if (partFile.exists()) partFile.length() else 0L

        val requestBuilder = Request.Builder()
            .url(url)
            .header("User-Agent", SmartEduApi.USER_AGENT)
            .header("Origin", "https://basic.smartedu.cn")
            .header("Referer", "https://basic.smartedu.cn/")
        auth.bearerToken()?.let { requestBuilder.header("Authorization", "Bearer $it") }
        auth.buildNdAuth(url)?.let { requestBuilder.header("X-ND-AUTH", it) }
        if (offset > 0L) {
            requestBuilder.header("Range", "bytes=$offset-")
        }

        val call = client.newCall(requestBuilder.build())
        calls[id] = call
        val response = call.execute()

        response.use { resp ->
            if (!resp.isSuccessful) {
                if (resp.code == 416) {
                    partFile.delete()
                    throw IOException("本地缓存与文件不一致，已清除，请重新下载")
                }
                throw IOException(httpMessage(resp.code))
            }
            val body = resp.body ?: throw IOException("服务器没有返回内容")

            val partial = resp.code == 206
            val startAt = if (partial) offset else 0L
            if (!partial && offset > 0L) partFile.delete()

            val totalFromRange = parseContentRangeTotal(resp.header("Content-Range"))
            val total = when {
                totalFromRange > 0L -> totalFromRange
                body.contentLength() > 0L -> body.contentLength() + startAt
                else -> 0L
            }

            mutate(id) {
                it.copy(
                    status = Status.RUNNING,
                    done = startAt,
                    total = if (total > 0L) total else it.total,
                    speed = 0L
                )
            }

            var written = startAt
            var lastTick = System.currentTimeMillis()
            var lastWritten = startAt
            var lastEmit = 0L

            FileOutputStream(partFile, startAt > 0L).use { output ->
                body.byteStream().use { input ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        written += read

                        val now = System.currentTimeMillis()
                        if (now - lastEmit >= 200L) {
                            val speed = if (now > lastTick) {
                                (written - lastWritten) * 1000L / (now - lastTick)
                            } else {
                                0L
                            }
                            mutate(id) { it.copy(done = written, speed = speed) }
                            lastEmit = now
                            lastTick = now
                            lastWritten = written
                        }
                    }
                }
            }

            if (total > 0L && written < total) {
                throw IOException("连接中断，已保留进度，可继续下载")
            }

            if (target.exists()) target.delete()
            if (!partFile.renameTo(target)) {
                partFile.copyTo(target, overwrite = true)
                partFile.delete()
            }
            mutate(id) {
                it.copy(
                    status = Status.DONE,
                    done = written,
                    total = if (total > 0L) total else written,
                    speed = 0L,
                    fileName = target.name
                )
            }
            persist()
        }
    }

    private fun mutate(id: String, block: (Task) -> Task) {
        _tasks.update { current ->
            val task = current[id] ?: return@update current
            current + (id to block(task))
        }
    }

    private fun httpMessage(code: Int): String = when (code) {
        401, 403 -> if (auth.bearerToken() != null) {
            "登录已过期或该账号无权下载，请到「设置 → 账号」重新登录后重试"
        } else {
            "该教材需要登录后才能下载，请先到「设置 → 账号」登录"
        }
        404 -> "文件不存在（404）"
        416 -> "下载范围无效，请重试"
        in 500..599 -> "平台服务器繁忙（$code），稍后再试"
        else -> "下载失败（HTTP $code）"
    }

    private fun parseContentRangeTotal(value: String?): Long {
        if (value == null) return 0L
        val slash = value.lastIndexOf('/')
        if (slash < 0) return 0L
        return value.substring(slash + 1).trim().toLongOrNull() ?: 0L
    }

    private fun isOnWifi(): Boolean {
        val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        val network = manager.activeNetwork ?: return false
        val capabilities = manager.getNetworkCapabilities(network) ?: return false
        return capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    // ---------------------------------------------------------------- 持久化

    private fun persist() {
        val array = JSONArray()
        _tasks.value.values
            .filter { it.status == Status.DONE }
            .forEach { task ->
                array.put(JSONObject().apply {
                    put("id", task.id)
                    put("title", task.title)
                    put("cover", task.coverUrl)
                    put("file", task.fileName)
                    put("total", task.total)
                })
            }
        prefs.edit().putString(KEY_LIBRARY, array.toString()).apply()
    }

    private fun loadStored(): Map<String, Task> {
        val text = prefs.getString(KEY_LIBRARY, null) ?: return emptyMap()
        return try {
            val array = JSONArray(text)
            val result = HashMap<String, Task>()
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val id = item.optString("id")
                val fileName = item.optString("file")
                if (id.isBlank() || fileName.isBlank()) continue
                if (!File(downloadDir(), fileName).exists()) continue
                result[id] = Task(
                    id = id,
                    title = item.optString("title"),
                    coverUrl = item.optString("cover"),
                    total = item.optLong("total"),
                    done = item.optLong("total"),
                    status = Status.DONE,
                    fileName = fileName
                )
            }
            result
        } catch (e: Exception) {
            emptyMap()
        }
    }

    private companion object {
        const val KEY_LIBRARY = "library"
    }
}
