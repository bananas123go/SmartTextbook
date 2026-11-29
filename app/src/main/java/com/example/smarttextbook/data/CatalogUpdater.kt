package com.example.smarttextbook.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * 在线更新教材目录。
 *
 * 平台把目录拆成 4 个 JSON 分片（gzip 后共约 1.5 MB），
 * 这里顺序下载、按和内置快照相同的规则解析，最后写成紧凑的本地缓存。
 * 更新失败时保留旧目录，不会把 App 弄成空列表。
 */
class CatalogUpdater(private val catalog: CatalogRepository) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    suspend fun update(onProgress: suspend (done: Int, total: Int) -> Unit): Int =
        withContext(Dispatchers.IO) {
            val indexUrl =
                "https://s-file-1.ykt.cbern.com.cn/zxx/ndrs/resources/tch_material/version/data_version.json"
            val index = JSONObject(getText(indexUrl))
            val urls = index.optString("urls")
                .split(",")
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            if (urls.isEmpty()) throw IOException("目录索引为空")

            val merged = LinkedHashMap<String, Textbook>()
            urls.forEachIndexed { indexOfPart, url ->
                onProgress(indexOfPart, urls.size)
                val array = JSONArray(getText(url))
                for (i in 0 until array.length()) {
                    val book = parseRaw(array.optJSONObject(i) ?: continue) ?: continue
                    val key = listOf(book.title, book.version, book.volume, book.stage)
                        .joinToString("|")
                    if (!merged.containsKey(key)) merged[key] = book
                }
            }
            if (merged.isEmpty()) throw IOException("没有解析到教材，请稍后重试")

            val output = JSONArray()
            merged.values.forEach { book ->
                output.put(JSONObject().apply {
                    put("id", book.id)
                    put("title", book.title)
                    put("stage", book.stage)
                    put("subject", book.subject)
                    put("grade", book.grade)
                    put("version", book.version)
                    put("volume", book.volume)
                    put("size", book.size)
                    put("cover", book.coverUrl)
                })
            }

            val target = catalog.cacheFile()
            val temp = File(target.parentFile, "catalog.json.tmp")
            temp.writeText(output.toString(), Charsets.UTF_8)
            if (target.exists()) target.delete()
            if (!temp.renameTo(target)) {
                temp.copyTo(target, overwrite = true)
                temp.delete()
            }
            catalog.markUpdated(merged.size)
            merged.size
        }

    private fun getText(url: String): String {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", SmartEduApi.USER_AGENT)
            .header("Referer", "https://basic.smartedu.cn/")
            .build()
        return client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("目录下载失败（HTTP ${response.code}）")
            }
            response.body?.string() ?: throw IOException("目录响应为空")
        }
    }

    private fun parseRaw(item: JSONObject): Textbook? {
        if (item.optString("resource_type_code") != "assets_document") return null
        val tags = item.optJSONArray("tag_list") ?: return null

        var isTextbook = false
        val dimensions = HashMap<String, String>()
        for (i in 0 until tags.length()) {
            val tag = tags.optJSONObject(i) ?: continue
            val name = tag.optString("tag_name")
            val dimension = tag.optString("tag_dimension_id")
            if (name == "电子教材") isTextbook = true
            if (dimension.isNotEmpty() && !dimensions.containsKey(dimension)) {
                dimensions[dimension] = name
            }
        }
        if (!isTextbook) return null

        val properties = item.optJSONObject("custom_properties") ?: return null
        if (!properties.optString("format").equals("pdf", ignoreCase = true)) return null
        val thumbnails = properties.optJSONArray("thumbnails") ?: return null
        if (thumbnails.length() == 0) return null

        val id = item.optString("id")
        val title = cleanTitle(item.optString("title"))
        if (id.isBlank() || title.isBlank()) return null

        return Textbook(
            id = id,
            title = title,
            stage = dimensions["zxxxd"].orEmpty().replace("（五•四学制）", "").ifBlank { "其他" },
            subject = dimensions["zxxxk"].orEmpty().ifBlank { "其他" },
            grade = dimensions["zxxnj"].orEmpty(),
            version = dimensions["zxxbb"].orEmpty(),
            volume = dimensions["zxxcc"].orEmpty(),
            size = properties.optLong("size"),
            coverUrl = thumbnails.optString(0)
        )
    }

    private fun cleanTitle(raw: String): String {
        var text = raw.trim()
        text = PARENTHESIS_PREFIX.replace(text, "")
        text = BOOK_PREFIX.replace(text, "")
        text = LEADING_PUNCTUATION.replace(text, "")
        text = WHITESPACE.replace(text, " ")
        text = text.trim(' ', '·', '\u3000')
        if (text.startsWith("_")) {
            text = text.replace('_', ' ').trim()
        }
        return text
    }

    private companion object {
        val PARENTHESIS_PREFIX = Regex("^[（(][^）)]*[）)]\\s*")
        val BOOK_PREFIX = Regex("^(义务教育教科书|普通高中教科书|义务教育|普通高中)[\\s·]*")
        val LEADING_PUNCTUATION = Regex("^[\\s.·•\u3000]+")
        val WHITESPACE = Regex("\\s+")
    }
}
