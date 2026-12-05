package com.ktune.desktop.login

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.ktune.shared.model.AuthSession
import com.ktune.shared.session.WebLogin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.Desktop
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration

/**
 * PC 版のログイン。普段使いのブラウザで YouTube Music を開いてログインしてもらい、
 * 開発者ツールからコピーした Cookie を貼り付けてもらう。残りの値はアプリが YouTube Music のページから読む。
 * パスワードはブラウザで Google のページに直接入力され、アプリは受け取らない。
 */
@Composable
fun LoginContent(onLoggedIn: (AuthSession) -> Unit, onCancel: () -> Unit) {
    val scope = rememberCoroutineScope()
    var cookie by remember { mutableStateOf("") }
    var working by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    fun submit() {
        if (working) return
        working = true
        message = null
        scope.launch {
            val result = CookieLogin.session(cookie)
            working = false
            result.onSuccess(onLoggedIn).onFailure { message = it.message }
        }
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("YouTube Music にログイン", style = MaterialTheme.typography.titleLarge)
            Step("1", "ブラウザで YouTube Music を開き、右上の「ログイン」からログインします（ログイン済みならそのままで大丈夫です）。")
            OutlinedButton(onClick = { openInBrowser(WebLogin.MUSIC_ORIGIN) }, modifier = Modifier.padding(start = 28.dp)) {
                Text("ブラウザで YouTube Music を開く")
            }
            Step("2", "そのページで F12 キー（Mac は ⌥⌘I）を押して開発者ツールを開き、上のタブから「ネットワーク（Network）」を選びます（見当たらなければ「≫」の中にあります）。")
            Step("3", "ネットワークの左上の「フィルタ（Filter）」欄に browse と入力し、YouTube Music の画面で「ホーム」や「ライブラリ」を押します。一覧に「browse?...」の行が出てきます。")
            Step("4", "その行を押し、右に出る「ヘッダー（Headers）」タブを下へスクロールします。「リクエスト ヘッダー（Request Headers）」の中の「cookie:」の値を右クリックし、「値をコピー（Copy value）」を選びます。")
            Step("5", "コピーした値を下に貼り付けて「ログイン」を押します。")
            Text(
                "見つからないとき：「暫定ヘッダーを表示しています」と出たら、「キャッシュを無効化（Disable cache）」にチェックを入れてページを再読み込みしてください。" +
                    "画像や googlevideo.com の行には cookie がありません。Firefox では「リクエストヘッダー」の「Cookie」です。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 28.dp),
            )
            OutlinedTextField(
                value = cookie,
                onValueChange = { cookie = it; message = null },
                label = { Text("cookie の値") },
                singleLine = true,
                // ログイン情報なので、画面には表示しない
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
            )
            message?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            Text(
                "Cookie はログイン情報そのものです。ほかの人に見せたり、ほかのアプリに貼り付けたりしないでください。" +
                    "K-tune2 は暗号化してこの PC の中にだけ保存します。ブラウザで YouTube からログアウトすると、アプリのログインも切れます。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                if (working) CircularProgressIndicator(Modifier.size(24.dp).padding(end = 8.dp), strokeWidth = 2.dp)
                TextButton(onClick = onCancel) { Text("キャンセル") }
                Button(onClick = ::submit, enabled = cookie.isNotBlank() && !working) { Text("ログイン") }
            }
        }
    }
}

@Composable
private fun Step(number: String, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(number, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

/** 普段使いのブラウザで開く。 */
private fun openInBrowser(url: String) {
    runCatching {
        if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
            Desktop.getDesktop().browse(URI(url))
        } else {
            // Linux で Desktop が使えないときの代わり
            ProcessBuilder("xdg-open", url).start()
        }
    }
}

/** 貼り付けられた Cookie から、ログイン情報を作る。 */
internal object CookieLogin {
    private val client: HttpClient = HttpClient.newBuilder()
        .followRedirects(HttpClient.Redirect.NORMAL)
        .connectTimeout(Duration.ofSeconds(15))
        .build()

    /** ページに ytcfg が入るように、パソコンのブラウザとして読む。 */
    private const val BROWSER_USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    suspend fun session(pasted: String): Result<AuthSession> = withContext(Dispatchers.IO) {
        val cookie = WebLogin.normalizeCookie(pasted)
        if (!WebLogin.isLoggedInCookie(cookie)) {
            return@withContext Result.failure(IllegalArgumentException("ログイン済みの Cookie ではないようです。cookie の値をすべてコピーしたか確かめてください（SAPISID が含まれているはずです）"))
        }
        runCatching {
            val request = HttpRequest.newBuilder(URI(WebLogin.MUSIC_ORIGIN + "/"))
                .timeout(Duration.ofSeconds(20))
                .header("Cookie", cookie)
                .header("User-Agent", BROWSER_USER_AGENT)
                .header("Accept-Language", "ja,en;q=0.8")
                .GET()
                .build()
            client.send(request, HttpResponse.BodyHandlers.ofString())
        }.fold(
            onSuccess = { response ->
                val config = WebLogin.configFromPage(response.body())
                val session = config?.let { WebLogin.session(cookie, it) }
                if (session != null) Result.success(session)
                else Result.failure(IllegalStateException("この Cookie ではログインできませんでした。ブラウザでログインし直してから、もう一度コピーしてください"))
            },
            onFailure = { Result.failure(IllegalStateException("YouTube Music につながりませんでした: ${it.message}")) },
        )
    }
}
