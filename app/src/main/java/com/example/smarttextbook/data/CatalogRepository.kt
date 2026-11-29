package com.example.smarttextbook.data

import android.content.Context
import org.json.JSONArray
import java.io.File
import java.io.IOException

data class CatalogInfo(
    val count: Int,
    val fromCache: Boolean,
    val updatedAt: Long
)

/**
 * 读取教材目录：优先用「在线更新」下载并校验过的本地缓存，
 * 没有缓存或缓存损坏时回退到 assets 里的内置快照。
 */
class CatalogRepository(private val context: Context) {

    private val prefs = context.getSharedPreferences("catalog", Context.MODE_PRIVATE)

    fun cacheFile(): File = File(context.filesDir, "catalog.json")

    fun isUsingCache(): Boolean {
        val file = cacheFile()
        return file.exists() && file.length() > 10_000L
    }

    fun updatedAt(): Long = prefs.getLong(KEY_UPDATED_AT, 0L)

    fun info(count: Int): CatalogInfo = CatalogInfo(
        count = count,
        fromCache = isUsingCache(),
        updatedAt = updatedAt()
    )

    fun markUpdated(count: Int) {
        prefs.edit()
            .putLong(KEY_UPDATED_AT, System.currentTimeMillis())
            .putInt(KEY_COUNT, count)
            .apply()
    }

    fun clearCache() {
        cacheFile().delete()
        prefs.edit().clear().apply()
    }

    @Throws(IOException::class)
    fun load(): List<Textbook> {
        if (isUsingCache()) {
            try {
                val text = cacheFile().readText(Charsets.UTF_8)
                val list = parseCompact(JSONArray(text))
                if (list.isNotEmpty()) return list
            } catch (e: Exception) {
                // 缓存坏了就删掉，回退到内置目录
                cacheFile().delete()
            }
        }
        val text = context.assets.open("catalog.json").use { stream ->
            stream.bufferedReader(Charsets.UTF_8).readText()
        }
        return parseCompact(JSONArray(text))
    }

    private fun parseCompact(array: JSONArray): List<Textbook> {
        val result = ArrayList<Textbook>(array.length())
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val id = item.optString("id")
            val title = item.optString("title")
            if (id.isBlank() || title.isBlank()) continue
            result.add(
                Textbook(
                    id = id,
                    title = title,
                    stage = item.optString("stage"),
                    subject = item.optString("subject"),
                    grade = item.optString("grade"),
                    volume = item.optString("volume"),
                    version = item.optString("version"),
                    size = item.optLong("size"),
                    coverUrl = item.optString("cover")
                )
            )
        }
        return result
    }

    private companion object {
        const val KEY_UPDATED_AT = "updated_at"
        const val KEY_COUNT = "count"
    }
}
