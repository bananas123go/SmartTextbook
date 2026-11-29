package com.example.smarttextbook.ui

import android.app.Application
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.smarttextbook.SmartTextbookApp
import com.example.smarttextbook.data.CatalogInfo
import com.example.smarttextbook.data.Textbook
import com.example.smarttextbook.download.DownloadManager
import com.example.smarttextbook.util.Files
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

sealed interface CatalogUpdateState {
    object Idle : CatalogUpdateState
    data class Running(val done: Int, val total: Int) : CatalogUpdateState
    data class Done(val count: Int) : CatalogUpdateState
    data class Failed(val message: String) : CatalogUpdateState
}

class AppViewModel(application: Application) : AndroidViewModel(application) {

    private val container = (application as SmartTextbookApp).container

    val downloads: StateFlow<Map<String, DownloadManager.Task>> = container.downloads.tasks
    val wifiOnly: StateFlow<Boolean> = container.settings.wifiOnly
    val themeMode: StateFlow<Int> = container.settings.themeMode
    val dynamicColor: StateFlow<Boolean> = container.settings.dynamicColor
    val credentials = container.auth.credentials

    private val _books = MutableStateFlow<List<Textbook>>(emptyList())
    val books: StateFlow<List<Textbook>> = _books.asStateFlow()

    private val _loading = MutableStateFlow(true)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    private val _stages = MutableStateFlow<List<String>>(emptyList())
    val stages: StateFlow<List<String>> = _stages.asStateFlow()

    private val _subjects = MutableStateFlow<List<String>>(emptyList())
    val subjects: StateFlow<List<String>> = _subjects.asStateFlow()

    var catalogInfo by mutableStateOf(CatalogInfo(0, false, 0L))
        private set

    var catalogUpdate by mutableStateOf<CatalogUpdateState>(CatalogUpdateState.Idle)
        private set

    /** 教材库筛选条件 */
    var query by mutableStateOf("")
    var selectedStage by mutableStateOf<String?>(null)
    var selectedSubject by mutableStateOf<String?>(null)

    /** 当前打开的教材详情 / 在线阅读页面 */
    var detail by mutableStateOf<Textbook?>(null)
    var readerUrl by mutableStateOf<String?>(null)

    init {
        viewModelScope.launch {
            val all = withContext(Dispatchers.IO) { container.catalog.load() }
            applyBooks(all)
            catalogInfo = container.catalog.info(all.size)
            _loading.value = false
        }
    }

    private fun applyBooks(all: List<Textbook>) {
        _books.value = all
        _stages.value = orderStages(all)
        _subjects.value = all
            .groupingBy { it.subject }
            .eachCount()
            .entries
            .sortedWith(
                compareByDescending<Map.Entry<String, Int>> { it.value }
                    .thenBy { it.key }
            )
            .map { it.key }
    }

    // ------------------------------------------------------------ 教材库

    fun onlineUrl(book: Textbook): String =
        "https://basic.smartedu.cn/tchMaterial/detail?contentType=assets_document&contentId=${book.id}"

    fun openUrl(url: String): Boolean {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            getApplication<Application>().startActivity(intent)
            true
        } catch (e: ActivityNotFoundException) {
            false
        }
    }

    // ------------------------------------------------------------ 账号

    fun saveCredentials(accessToken: String, macKey: String, diff: Long) {
        container.auth.save(accessToken, macKey, diff)
    }

    fun logout() = container.auth.clear()

    // ------------------------------------------------------------ 目录更新

    fun updateCatalog() {
        if (catalogUpdate is CatalogUpdateState.Running) return
        catalogUpdate = CatalogUpdateState.Running(0, 0)
        viewModelScope.launch {
            try {
                val count = container.catalogUpdater.update { done, total ->
                    withContext(Dispatchers.Main) {
                        catalogUpdate = CatalogUpdateState.Running(done, total)
                    }
                }
                val all = withContext(Dispatchers.IO) { container.catalog.load() }
                applyBooks(all)
                catalogInfo = container.catalog.info(all.size)
                catalogUpdate = CatalogUpdateState.Done(count)
            } catch (e: Exception) {
                catalogUpdate = CatalogUpdateState.Failed(e.message ?: "更新失败")
            }
        }
    }

    fun restoreBundledCatalog() {
        viewModelScope.launch {
            val all = withContext(Dispatchers.IO) {
                container.catalog.clearCache()
                container.catalog.load()
            }
            applyBooks(all)
            catalogInfo = container.catalog.info(all.size)
            catalogUpdate = CatalogUpdateState.Idle
        }
    }

    // ------------------------------------------------------------ 下载

    fun startDownload(book: Textbook) = container.downloads.start(book)

    fun pauseDownload(id: String) = container.downloads.pause(id)

    fun resumeDownload(id: String) = container.downloads.resume(id)

    fun removeDownload(id: String) = container.downloads.remove(id)

    fun fileOf(task: DownloadManager.Task): File = container.downloads.fileOf(task)

    fun openDownloaded(task: DownloadManager.Task): String? {
        val file = container.downloads.fileOf(task)
        if (!file.exists()) return "文件已不存在，请重新下载"
        return try {
            Files.openPdf(getApplication(), file)
            null
        } catch (e: Exception) {
            "没有找到可打开 PDF 的应用"
        }
    }

    fun shareDownloaded(task: DownloadManager.Task): String? {
        val file = container.downloads.fileOf(task)
        if (!file.exists()) return "文件已不存在，请重新下载"
        return try {
            Files.sharePdf(getApplication(), file, task.title)
            null
        } catch (e: Exception) {
            "分享失败：${e.message}"
        }
    }

    fun exportDownloaded(task: DownloadManager.Task, uri: Uri, onResult: (String) -> Unit) {
        viewModelScope.launch {
            val message = withContext(Dispatchers.IO) {
                try {
                    val file = container.downloads.fileOf(task)
                    if (!file.exists()) throw IOException("文件已不存在")
                    val resolver = getApplication<Application>().contentResolver
                    val output = resolver.openOutputStream(uri) ?: throw IOException("无法写入所选位置")
                    output.use { out -> file.inputStream().use { input -> input.copyTo(out) } }
                    "已保存到所选位置"
                } catch (e: Exception) {
                    "保存失败：${e.message ?: "未知错误"}"
                }
            }
            onResult(message)
        }
    }

    // ------------------------------------------------------------ 设置

    fun setWifiOnly(value: Boolean) = container.settings.setWifiOnly(value)

    fun setThemeMode(value: Int) = container.settings.setThemeMode(value)

    fun setDynamicColor(value: Boolean) = container.settings.setDynamicColor(value)

    fun clearAllDownloads() = container.downloads.clearAll()

    fun downloadDirPath(): String = container.downloads.downloadDir().absolutePath

    fun totalDownloadedBytes(): Long = container.downloads.totalDownloadedBytes()

    private fun orderStages(all: List<Textbook>): List<String> {
        val present = all.map { it.stage }.filter { it.isNotBlank() }.distinct()
        return present.sortedBy { stageOrder.indexOf(it).takeIf { index -> index >= 0 } ?: stageOrder.size }
    }

    private companion object {
        val stageOrder = listOf("小学", "初中", "高中", "特殊教育")
    }
}
