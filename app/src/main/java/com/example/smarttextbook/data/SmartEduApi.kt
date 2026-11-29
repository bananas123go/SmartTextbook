package com.example.smarttextbook.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * @param privateUrl 需要登录签名的平台 CDN 地址
 * @param publicUrl  匿名也能访问的公开 CDN 地址（部分教材可用）
 */
data class PdfResource(
    val privateUrl: String,
    val publicUrl: String,
    val size: Long
)

/**
 * 国家中小学智慧教育平台的公开目录/详情接口。
 *
 * 教材列表已经打进 assets；这里只在真正下载某一本时，
 * 用教材 id 换出 PDF 地址。
 */
class SmartEduApi {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    suspend fun resolvePdf(textbookId: String): PdfResource = withContext(Dispatchers.IO) {
        val detailUrl =
            "https://s-file-1.ykt.cbern.com.cn/zxx/ndrv2/resources/tch_material/details/$textbookId.json"
        val request = Request.Builder()
            .url(detailUrl)
            .header("User-Agent", USER_AGENT)
            .header("Referer", "https://basic.smartedu.cn/")
            .build()

        val body = client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("教材信息获取失败（HTTP ${response.code}）")
            }
            response.body?.string() ?: throw IOException("教材信息为空")
        }

        val items = JSONObject(body).optJSONArray("ti_items")
            ?: throw IOException("该教材没有可下载的文件")

        var storageUrl: String? = null
        var size = 0L
        for (index in 0 until items.length()) {
            val item = items.optJSONObject(index) ?: continue
            if (item.optString("ti_file_flag") != "source") continue
            if (!item.optString("ti_format").equals("pdf", ignoreCase = true)) continue
            val storages = item.optJSONArray("ti_storages") ?: continue
            for (s in 0 until storages.length()) {
                val raw = storages.optString(s)
                if (raw.isBlank()) continue
                storageUrl = raw
                size = item.optLong("ti_size")
                break
            }
            if (storageUrl != null) break
        }

        val raw = storageUrl ?: throw IOException("该教材暂未提供 PDF 下载")
        PdfResource(
            privateUrl = raw,
            publicUrl = raw.replace("-private.ykt.cbern.com.cn", ".ykt.cbern.com.cn"),
            size = size
        )
    }

    companion object {
        const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36"
    }
}
