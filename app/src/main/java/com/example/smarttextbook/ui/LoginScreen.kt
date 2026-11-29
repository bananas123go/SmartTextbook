package com.example.smarttextbook.ui

import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import org.json.JSONObject
import org.json.JSONTokener

private const val LOGIN_URL = "https://auth.smartedu.cn/uias/login"

/**
 * 读取官网存在 localStorage 里的 UC SDK 凭据。
 * 和官网控制台里那段脚本等价，只是不需要用户去开开发者工具。
 */
private const val READ_CREDENTIALS_JS = """
(function () {
  try {
    var key = Object.keys(localStorage).find(function (k) {
      return /^ND_UC_AUTH-[^&]+&[^&]+&token${'$'}/.test(k);
    });
    if (!key) {
      return JSON.stringify({ok:false, message:"还没有找到登录凭据，请先完成登录"});
    }
    var raw = JSON.parse(localStorage.getItem(key));
    var data = JSON.parse(raw.value);
    return JSON.stringify({
      ok: true,
      access_token: data.access_token,
      mac_key: data.mac_key,
      diff: data.diff
    });
  } catch (e) {
    return JSON.stringify({ok:false, message:"读取失败：" + e});
  }
})()
"""

/**
 * App 内登录页：加载官方登录页面，登录后点「读取登录」把凭据取回来。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoginScreen(
    onClose: () -> Unit,
    onLoggedIn: (accessToken: String, macKey: String, diff: Long) -> Unit,
    onMessage: (String) -> Unit
) {
    var webView by remember { mutableStateOf<WebView?>(null) }
    var reading by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(100) }

    BackHandler(onBack = onClose)

    DisposableEffect(Unit) {
        onDispose {
            webView?.stopLoading()
            webView?.destroy()
        }
    }

    fun readCredentials() {
        val view = webView ?: run {
            onMessage("登录页还没准备好")
            return
        }
        reading = true
        view.evaluateJavascript(READ_CREDENTIALS_JS) { raw ->
            reading = false
            val payload = decodeJsString(raw)
            if (payload == null) {
                onMessage("读取失败，请确认已经登录")
                return@evaluateJavascript
            }
            try {
                val json = JSONObject(payload)
                if (!json.optBoolean("ok")) {
                    onMessage(json.optString("message", "还没有找到登录凭据"))
                    return@evaluateJavascript
                }
                val token = json.optString("access_token")
                val mac = json.optString("mac_key")
                if (token.isBlank() || mac.isBlank()) {
                    onMessage("凭据不完整，请刷新页面重新登录")
                    return@evaluateJavascript
                }
                onLoggedIn(token, mac, json.optLong("diff", 0L))
            } catch (e: Exception) {
                onMessage("凭据解析失败：${e.message}")
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("登录平台账号") },
            navigationIcon = {
                IconButton(onClick = onClose) {
                    Icon(Icons.Filled.ArrowBack, contentDescription = "返回")
                }
            },
            actions = {
                if (reading) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .padding(end = 16.dp)
                            .size(20.dp),
                        strokeWidth = 2.dp
                    )
                } else {
                    TextButton(onClick = { readCredentials() }) { Text("读取登录") }
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.surface
            )
        )

        Surface(
            color = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
        ) {
            Text(
                text = "用你的账号登录后，点右上角「读取登录」即可下载平台授权教材。凭据只保存在本机，不会上传。",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp)
            )
        }

        if (progress in 0..99) {
            LinearProgressIndicator(
                progress = progress / 100f,
                modifier = Modifier.fillMaxWidth()
            )
        }

        AndroidView(
            factory = { context ->
                WebView(context).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.databaseEnabled = true
                    settings.loadWithOverviewMode = true
                    settings.useWideViewPort = true
                    settings.setSupportMultipleWindows(false)
                    CookieManager.getInstance().setAcceptCookie(true)
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                    webViewClient = WebViewClient()
                    webChromeClient = object : WebChromeClient() {
                        override fun onProgressChanged(view: WebView?, newProgress: Int) {
                            progress = newProgress
                        }
                    }
                    loadUrl(LOGIN_URL)
                    webView = this
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        )
    }
}

/** evaluateJavascript 返回的是 JSON 字面量，字符串结果外面还套了一层引号。 */
private fun decodeJsString(raw: String?): String? {
    if (raw.isNullOrBlank() || raw == "null") return null
    return try {
        val value = JSONTokener(raw).nextValue()
        if (value is String) value else raw
    } catch (e: Exception) {
        null
    }
}
