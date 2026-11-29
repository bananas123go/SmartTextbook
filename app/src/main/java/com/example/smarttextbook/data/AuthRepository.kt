package com.example.smarttextbook.data

import android.content.Context
import android.net.Uri
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.util.concurrent.TimeUnit
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.random.Random

/**
 * 平台账号凭据。
 *
 * 用户在 App 内用官方网页登录后，页面会把 UC SDK 的凭据（access_token / mac_key / diff）
 * 写进 localStorage；[LoginScreen] 把它们读出来交给这里保存。
 * 下载时按官网同一套规则生成 `X-ND-AUTH`（HMAC-SHA256 + nonce），
 * 这样登录用户才能访问需要授权的教材文件。凭据只存在本机。
 */
class AuthRepository(context: Context) {

    data class Credentials(
        val accessToken: String,
        val macKey: String,
        val diff: Long,
        val savedAt: Long
    ) {
        /** 平台 Token 一般 7 天有效，这里保守按 7 天提示。 */
        val expiresAt: Long get() = savedAt + TimeUnit.DAYS.toMillis(7)
        val daysLeft: Int
            get() = ((expiresAt - System.currentTimeMillis()) / TimeUnit.DAYS.toMillis(1))
                .toInt()
                .coerceAtLeast(0)
    }

    private val prefs = context.getSharedPreferences("auth", Context.MODE_PRIVATE)

    private val _credentials = MutableStateFlow(load())
    val credentials: StateFlow<Credentials?> = _credentials.asStateFlow()

    fun save(accessToken: String, macKey: String, diff: Long) {
        val token = accessToken.trim()
        val mac = macKey.trim()
        if (token.isEmpty() || mac.isEmpty()) return
        val value = Credentials(token, mac, diff, System.currentTimeMillis())
        prefs.edit()
            .putString(KEY_ACCESS_TOKEN, token)
            .putString(KEY_MAC_KEY, mac)
            .putLong(KEY_DIFF, diff)
            .putLong(KEY_SAVED_AT, value.savedAt)
            .apply()
        _credentials.value = value
    }

    fun clear() {
        prefs.edit().clear().apply()
        _credentials.value = null
    }

    fun bearerToken(): String? = _credentials.value?.accessToken

    /**
     * 生成当前 URL 的 `X-ND-AUTH` 头；未登录或缺少 mac_key 时返回 null。
     *
     * 签名原文（末尾必须有换行）：
     * `{nonce}\n{GET}\n{解码后的 path}{?query}\n{hostname}\n`
     */
    fun buildNdAuth(url: String, method: String = "GET"): String? {
        val value = _credentials.value ?: return null
        if (value.macKey.isBlank()) return null
        val parsed = url.toHttpUrlOrNull() ?: return null

        val nonce = "${System.currentTimeMillis() + value.diff}:${randomSuffix()}"
        val relative = Uri.decode(parsed.encodedPath) +
            (parsed.encodedQuery?.let { "?$it" } ?: "")
        val plain = "$nonce\n${method.uppercase()}\n$relative\n${parsed.host}\n"
        val mac = hmacSha256(value.macKey, plain) ?: return null
        return "MAC id=\"${value.accessToken}\",nonce=\"$nonce\",mac=\"$mac\""
    }

    private fun load(): Credentials? {
        val token = prefs.getString(KEY_ACCESS_TOKEN, null) ?: return null
        val mac = prefs.getString(KEY_MAC_KEY, null) ?: return null
        if (token.isBlank() || mac.isBlank()) return null
        return Credentials(
            accessToken = token,
            macKey = mac,
            diff = prefs.getLong(KEY_DIFF, 0L),
            savedAt = prefs.getLong(KEY_SAVED_AT, 0L)
        )
    }

    private fun randomSuffix(): String = buildString {
        repeat(8) { append(ALPHABET[Random.nextInt(1, ALPHABET.length)]) }
    }

    private fun hmacSha256(key: String, text: String): String? = try {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        Base64.encodeToString(
            mac.doFinal(text.toByteArray(Charsets.UTF_8)),
            Base64.NO_WRAP
        )
    } catch (e: Exception) {
        null
    }

    private companion object {
        const val KEY_ACCESS_TOKEN = "access_token"
        const val KEY_MAC_KEY = "mac_key"
        const val KEY_DIFF = "diff"
        const val KEY_SAVED_AT = "saved_at"

        /** 官网 Ze() 用的字符表：下标 1–35 对应 1-9A-Z。 */
        const val ALPHABET = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ"
    }
}
