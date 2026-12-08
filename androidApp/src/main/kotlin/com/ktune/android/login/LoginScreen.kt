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
import com.ktune.shared.i18n.tr
import com.ktune.shared.model.AuthSession
import com.ktune.shared.session.WebLogin
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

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
        val cookie = CookieManager.getInstance().getCookie(WebLogin.MUSIC_ORIGIN)
        if (cookie == null || !WebLogin.isLoggedInCookie(cookie)) {
            message = tr("まだログインが完了していません", "You haven't finished logging in yet", "لم تُكمل تسجيل الدخول بعد", "Vi ankoraŭ ne finis ensaluti")
            return
        }
        view.evaluateJavascript(WebLogin.READ_CONFIG_JS) { raw ->
            if (finished) return@evaluateJavascript
            val session = WebLogin.session(cookie, unwrapJsResult(raw))
            if (session == null) {
                message = tr("ログイン情報を読み取れませんでした。ページの読み込み後に「完了」を押してください", "Couldn't read the login. Press \"Done\" after the page has loaded", "تعذّرت قراءة بيانات الدخول. اضغط «تم» بعد تحميل الصفحة", "Ne eblis legi la ensaluton. Premu „Farite“ post kiam la paĝo ŝargiĝis")
                return@evaluateJavascript
            }
            finished = true
            onLoggedIn(session)
        }
    }

    DisposableEffect(Unit) {
        onDispose { webView?.destroy() }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tr("YouTube Music にログイン", "Log in to YouTube Music", "تسجيل الدخول إلى YouTube Music", "Ensaluti al YouTube Music")) },
                navigationIcon = {
                    IconButton(onClick = onCancel) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("戻る", "Back", "رجوع", "Reen")) }
                },
                actions = {
                    if (onMusicPage) {
                        TextButton(onClick = { webView?.let(::tryExtract) }) { Text(tr("完了", "Done", "تم", "Farite")) }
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
                                    onMusicPage = url?.toUri()?.host == WebLogin.MUSIC_HOST
                                    if (onMusicPage) tryExtract(view)
                                }
                            }
                            loadUrl(WebLogin.LOGIN_URL)
                            webView = this
                        }
                    },
                )
            }
        }
    }
}

/** evaluateJavascript の結果は「JSON の文字列をさらに JSON にしたもの」なので、中の文字列を取り出す。 */
private fun unwrapJsResult(raw: String?): String? {
    if (raw.isNullOrBlank() || raw == "null") return null
    return (runCatching { Json.parseToJsonElement(raw) }.getOrNull() as? JsonPrimitive)?.contentOrNull
}
