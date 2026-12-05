package com.ktune.desktop.login

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.SwingPanel
import androidx.compose.ui.unit.dp
import com.ktune.desktop.storage.AppDirs
import com.ktune.shared.model.AuthSession
import com.ktune.shared.session.WebLogin
import dev.datlag.kcef.KCEF
import dev.datlag.kcef.KCEFBrowser
import dev.datlag.kcef.KCEFClient
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.cef.browser.CefBrowser
import org.cef.browser.CefRendering
import org.cef.callback.CefCookieVisitor
import org.cef.handler.CefDisplayHandlerAdapter
import org.cef.handler.CefLoadHandlerAdapter
import org.cef.misc.BoolRef
import org.cef.network.CefCookie
import org.cef.network.CefCookieManager
import java.net.URI

/**
 * アプリ内のブラウザ（Chromium。KCEF を使う）。初めて使うときに、Chromium をダウンロードして準備する。
 */
object EmbeddedBrowser {
    sealed interface State {
        data object NotStarted : State
        /** ダウンロード中。[percent] は 0〜100（分からなければ null）。 */
        data class Downloading(val percent: Float?) : State
        data object Preparing : State
        data object Ready : State
        data class Failed(val message: String) : State
        /** 準備はできたが、アプリを起動し直す必要がある。 */
        data object RestartRequired : State
    }

    private val _state = MutableStateFlow<State>(State.NotStarted)
    val state: StateFlow<State> = _state.asStateFlow()

    /** 準備を始める（済んでいれば何もしない）。 */
    @OptIn(kotlinx.coroutines.DelicateCoroutinesApi::class)
    fun start() {
        val now = _state.value
        if (now != State.NotStarted && now !is State.Failed) return
        _state.value = State.Preparing
        GlobalScope.launch(Dispatchers.IO) {
            try {
                KCEF.init(
                    builder = {
                        installDir(AppDirs.dir("kcef-bundle"))
                        progress {
                            onDownloading { percent -> _state.value = State.Downloading(percent.takeIf { it >= 0 }) }
                            onExtracting { _state.value = State.Preparing }
                            onInstall { _state.value = State.Preparing }
                            onInitializing { _state.value = State.Preparing }
                            onInitialized { _state.value = State.Ready }
                        }
                        settings {
                            cachePath = AppDirs.dir("kcef-cache").absolutePath
                        }
                    },
                    onError = { e -> _state.value = State.Failed(e?.message ?: "ブラウザを準備できませんでした") },
                    onRestartRequired = { _state.value = State.RestartRequired },
                )
            } catch (e: Throwable) {
                _state.value = State.Failed(e.message ?: e.javaClass.simpleName)
            }
        }
    }

    fun shutdown() {
        if (_state.value == State.Ready) runCatching { KCEF.disposeBlocking() }
    }
}

/**
 * Google のログインページをアプリ内のブラウザで表示し、YouTube Music に戻ってきたら
 * Cookie などを取り出して [onLoggedIn] に渡す（Android 版の LoginScreen と同じ流れ）。
 */
@Composable
fun LoginContent(onLoggedIn: (AuthSession) -> Unit, onCancel: () -> Unit) {
    val state by EmbeddedBrowser.state.collectAsState()
    LaunchedEffect(Unit) { EmbeddedBrowser.start() }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        when (val s = state) {
            EmbeddedBrowser.State.Ready -> LoginBrowser(onLoggedIn, onCancel)
            else -> Column(
                Modifier.fillMaxSize().padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val (text, progress) = when (s) {
                    is EmbeddedBrowser.State.Downloading ->
                        "ログイン用のブラウザをダウンロードしています（初回のみ）" + (s.percent?.let { "　${it.toInt()}%" } ?: "") to s.percent?.div(100f)
                    is EmbeddedBrowser.State.Failed -> "ログイン用のブラウザを準備できませんでした: ${s.message}" to null
                    EmbeddedBrowser.State.RestartRequired -> "準備ができました。アプリを起動し直してから、もう一度ログインしてください" to null
                    else -> "ログイン用のブラウザを準備しています…" to null
                }
                Text(text, style = MaterialTheme.typography.bodyLarge)
                if (s !is EmbeddedBrowser.State.Failed && s != EmbeddedBrowser.State.RestartRequired) {
                    if (progress != null) {
                        LinearProgressIndicator(progress = { progress }, modifier = Modifier.padding(top = 16.dp).width(320.dp))
                    } else {
                        LinearProgressIndicator(Modifier.padding(top = 16.dp).width(320.dp))
                    }
                }
                Row(Modifier.padding(top = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (s is EmbeddedBrowser.State.Failed) Button(onClick = EmbeddedBrowser::start) { Text("もう一度試す") }
                    TextButton(onClick = onCancel) { Text("キャンセル") }
                }
            }
        }
    }
}

@Composable
private fun LoginBrowser(onLoggedIn: (AuthSession) -> Unit, onCancel: () -> Unit) {
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }
    var onMusicPage by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    var finished by remember { mutableStateOf(false) }
    val configResult = remember { mutableStateOf<CompletableDeferred<String?>?>(null) }

    val client: KCEFClient = remember { KCEF.newClientBlocking() }
    val browser: KCEFBrowser = remember {
        // 前回のログイン情報が残らないように消してから始める
        CefCookieManager.getGlobalManager()?.deleteCookies("", "")
        client.createBrowser(WebLogin.LOGIN_URL, CefRendering.DEFAULT, false)
    }

    fun tryExtract() {
        if (finished) return
        scope.launch {
            val cookie = withContext(Dispatchers.IO) { readCookies(WebLogin.MUSIC_ORIGIN) }
            if (cookie == null || !WebLogin.isLoggedInCookie(cookie)) {
                message = "まだログインが完了していません"
                return@launch
            }
            // ページ内の値は、コンソールへの出力として受け取る
            val deferred = CompletableDeferred<String?>()
            configResult.value = deferred
            browser.executeJavaScript("console.log('$CONSOLE_PREFIX' + (${WebLogin.READ_CONFIG_JS}));", browser.url, 0)
            val config = withTimeoutOrNull(5_000) { deferred.await() }
            val session = WebLogin.session(cookie, config)
            if (session == null) {
                message = "ログイン情報を読み取れませんでした。ページの読み込み後に「完了」を押してください"
                return@launch
            }
            finished = true
            onLoggedIn(session)
        }
    }

    DisposableEffect(Unit) {
        client.addLoadHandler(object : CefLoadHandlerAdapter() {
            override fun onLoadingStateChange(b: CefBrowser?, isLoading: Boolean, canGoBack: Boolean, canGoForward: Boolean) {
                scope.launch {
                    loading = isLoading
                    if (!isLoading) {
                        onMusicPage = runCatching { URI(b?.url ?: "").host }.getOrNull() == WebLogin.MUSIC_HOST
                        if (onMusicPage) tryExtract()
                    }
                }
            }
        })
        client.addDisplayHandler(object : CefDisplayHandlerAdapter() {
            override fun onConsoleMessage(
                b: CefBrowser?,
                level: org.cef.CefSettings.LogSeverity?,
                text: String?,
                source: String?,
                line: Int,
            ): Boolean {
                if (text != null && text.startsWith(CONSOLE_PREFIX)) {
                    configResult.value?.complete(text.removePrefix(CONSOLE_PREFIX).takeIf { it != "null" })
                    return true
                }
                return false
            }
        })
        onDispose {
            runCatching { browser.dispose() }
            runCatching { client.dispose() }
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("YouTube Music にログイン", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            if (onMusicPage) TextButton(onClick = ::tryExtract) { Text("完了") }
            TextButton(onClick = onCancel) { Text("キャンセル") }
        }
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
            SwingPanel(modifier = Modifier.fillMaxSize(), factory = { browser.uiComponent })
        }
    }
}

private const val CONSOLE_PREFIX = "KTUNE_LOGIN_CONFIG:"

/** [url] で送られる Cookie を「名前=値; …」の形で返す（HttpOnly のものも含む）。 */
private suspend fun readCookies(url: String): String? {
    val manager = CefCookieManager.getGlobalManager() ?: return null
    val done = CompletableDeferred<List<CefCookie>>()
    val collected = mutableListOf<CefCookie>()
    val started = manager.visitUrlCookies(url, true, object : CefCookieVisitor {
        override fun visit(cookie: CefCookie, count: Int, total: Int, delete: BoolRef): Boolean {
            synchronized(collected) {
                collected += cookie
                if (count >= total - 1) done.complete(collected.toList())
            }
            return true
        }
    })
    if (!started) return null
    // Cookie が1つも無いと visit が呼ばれないので、少し待って打ち切る
    val cookies = withTimeoutOrNull(3_000) { done.await() } ?: synchronized(collected) { collected.toList() }
    if (cookies.isEmpty()) return null
    return cookies.joinToString("; ") { "${it.name}=${it.value}" }
}
