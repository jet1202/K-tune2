package com.ktune.android.login

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import com.ktune.shared.model.AuthSession
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

private const val LOGIN_URL =
    "https://accounts.google.com/ServiceLogin?continue=https%3A%2F%2Fmusic.youtube.com"
private const val MUSIC_ORIGIN = "https://music.youtube.com"

/** ページ内の yt.config_ から、ログインに必要な値を取り出すスクリプト。 */
private const val READ_CONFIG_JS = """
(function() {
  var c = window.yt && window.yt.config_;
  if (!c) return null;
  return JSON.stringify({
    visitorData: c.VISITOR_DATA || null,
    dataSyncId: c.DATASYNC_ID || null,
    authUser: c.SESSION_INDEX != null ? String(c.SESSION_INDEX) : null
  });
})();
"""

/**
 * Googleのログインページを WebView で表示し、YouTube Music に戻ってきたら
 * Cookie などを取り出して [onLoggedIn] に渡す。
 * パスワードはGoogleのページに直接入力され、アプリは受け取らない。
 */
@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LoginScreen(onLoggedIn: (AuthSession) -> Unit, onCancel: () -> Unit) {
    var loading by remember { mutableStateOf(true) }
    var onMusicPage by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var webView by remember { mutableStateOf<WebView?>(null) }
    var finished by remember { mutableStateOf(false) }

    fun tryExtract(view: WebView) {
        if (finished) return
        val cookie = CookieManager.getInstance().getCookie(MUSIC_ORIGIN)
        if (cookie.isNullOrBlank() || !cookie.contains("SAPISID")) {
            message = "まだログインが完了していません"
            return
        }
        view.evaluateJavascript(READ_CONFIG_JS) { raw ->
            if (finished) return@evaluateJavascript
            val config = parseConfig(raw)
            if (config?.get("visitorData")?.str() == null) {
                message = "ログイン情報を読み取れませんでした。ページの読み込み後に「完了」を押してください"
                return@evaluateJavascript
            }
            finished = true
            onLoggedIn(
                AuthSession(
                    cookie = cookie,
                    visitorData = config["visitorData"]?.str(),
                    dataSyncId = config["dataSyncId"]?.str()?.let(::sanitizeDataSyncId),
                    authUser = config["authUser"]?.str(),
                ),
            )
        }
    }

    DisposableEffect(Unit) {
        onDispose { webView?.destroy() }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("YouTube Music にログイン") },
                navigationIcon = {
                    IconButton(onClick = onCancel) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "戻る") }
                },
                actions = {
                    if (onMusicPage) {
                        TextButton(onClick = { webView?.let(::tryExtract) }) { Text("完了") }
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            message?.let {
                Text(
                    it,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            Box(Modifier.fillMaxSize()) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { context ->
                        // 前回のログイン情報が残らないように消してから始める
                        CookieManager.getInstance().removeAllCookies(null)
                        WebView(context).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                            webViewClient = object : WebViewClient() {
                                override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                                    loading = true
                                }

                                override fun onPageFinished(view: WebView, url: String?) {
                                    loading = false
                                    onMusicPage = url?.toUri()?.host == "music.youtube.com"
                                    if (onMusicPage) tryExtract(view)
                                }
                            }
                            loadUrl(LOGIN_URL)
                            webView = this
                        }
                    },
                )
            }
        }
    }
}

private fun parseConfig(raw: String?): JsonObject? {
    if (raw.isNullOrBlank() || raw == "null") return null
    return runCatching {
        // evaluateJavascript の結果は「JSON文字列をさらにJSONにしたもの」なので2回読む
        val inner = (Json.parseToJsonElement(raw) as JsonPrimitive).content
        Json.parseToJsonElement(inner) as JsonObject
    }.getOrNull()
}

private fun kotlinx.serialization.json.JsonElement.str(): String? =
    (this as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() && it != "null" }

/** DATASYNC_ID は「チャンネルID||アカウントID」の形なので、使う部分だけ取り出す。 */
private fun sanitizeDataSyncId(value: String): String =
    if ("||" in value) value.substringBefore("||").ifBlank { value.substringAfter("||") } else value
