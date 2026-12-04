package com.ktune.shared.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ktune.shared.model.Song
import com.ktune.shared.network.NetworkShares
import com.ktune.shared.network.SmbEntry
import com.ktune.shared.network.SmbServer
import com.ktune.shared.network.SmbSongs
import kotlinx.coroutines.launch
import kotlin.time.Clock

/** ライブラリの「ローカル」タブに出す、共有フォルダの接続先の一覧。 */
@Composable
internal fun SmbServerRows(
    servers: List<SmbServer>,
    onOpen: (SmbServer) -> Unit,
    onEdit: (SmbServer) -> Unit,
    onAdd: () -> Unit,
) {
    Column {
        servers.forEach { server ->
            Row(
                Modifier.fillMaxWidth().clickable { onOpen(server) }.padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(7.dp), modifier = Modifier.size(56.dp)) {
                    Box(contentAlignment = Alignment.Center) { Icon(Icons.Default.Storage, null) }
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(server.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        server.displayPath,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = { onEdit(server) }) { Icon(Icons.Default.Edit, "編集") }
            }
        }
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onAdd).padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(7.dp), modifier = Modifier.size(56.dp)) {
                Box(contentAlignment = Alignment.Center) { Icon(Icons.Default.Add, null, tint = MaterialTheme.colorScheme.primary) }
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text("共有フォルダを追加", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary)
                Text("NAS や Windows の共有フォルダ（SMB）", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** 共有フォルダの中身。フォルダを押すと中に入り、曲を押すとそのフォルダの曲を順に再生する。 */
@Composable
internal fun SmbFolderScreen(
    server: SmbServer,
    path: String,
    shares: NetworkShares,
    currentVideoId: String?,
    onOpenFolder: (String) -> Unit,
    onPlay: (songs: List<Song>, index: Int, shuffle: Boolean) -> Unit,
    contentPadding: PaddingValues,
) {
    var entries by remember(server, path) { mutableStateOf<List<SmbEntry>?>(null) }
    var error by remember(server, path) { mutableStateOf<String?>(null) }
    var attempt by remember(server, path) { mutableIntStateOf(0) }
    LaunchedEffect(server, path, attempt) {
        error = null
        runCatching { shares.list(server.id, path) }
            .onSuccess { entries = it }
            .onFailure { error = smbErrorMessage(it) }
    }
    val list = entries
    when {
        error != null && list == null -> ErrorMessage(error!!, onRetry = { attempt++ }, modifier = Modifier.fillMaxSize())
        list == null -> Loading(Modifier.fillMaxSize())
        else -> {
            val folders = list.filter { it.isDirectory }
            val audio = list.filter { !it.isDirectory && shares.isAudio(it.name) }
            val songs = audio.map { SmbSongs.song(server, it) }
            LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding) {
                item {
                    Text(
                        "\\\\${server.host}\\${server.share}" + (if (path.isBlank()) "" else "\\" + path.replace('/', '\\')),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
                if (songs.isNotEmpty()) {
                    item {
                        Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Button(onClick = { onPlay(songs, 0, false) }) {
                                Icon(Icons.Default.PlayArrow, null)
                                Spacer(Modifier.size(4.dp))
                                Text("再生")
                            }
                            FilledTonalButton(onClick = { onPlay(songs, 0, true) }) {
                                Icon(Icons.Default.Shuffle, null)
                                Spacer(Modifier.size(4.dp))
                                Text("シャッフル")
                            }
                        }
                    }
                }
                items(folders, key = { "f-${it.path}" }) { folder ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onOpenFolder(folder.path) }.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Default.Folder, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(16.dp))
                        Text(folder.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                items(songs.size, key = { "s-${songs[it].videoId}" }) { index ->
                    val song = songs[index]
                    Row(
                        Modifier.fillMaxWidth().clickable { onPlay(songs, index, false) }.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Default.MusicNote,
                            null,
                            tint = if (song.videoId == currentVideoId) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                audio[index].name,
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (song.videoId == currentVideoId) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(formatSize(audio[index].size), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                if (folders.isEmpty() && songs.isEmpty()) {
                    item {
                        Text(
                            "このフォルダには、フォルダも再生できる曲もありません",
                            modifier = Modifier.fillMaxWidth().padding(32.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

/** 接続先の追加・編集。接続テストもここでできる。 */
@Composable
internal fun SmbServerDialog(
    initial: SmbServer?,
    shares: NetworkShares,
    onDismiss: () -> Unit,
    onSaved: (SmbServer) -> Unit,
    onDeleted: (SmbServer) -> Unit,
) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var address by remember { mutableStateOf(initial?.let { it.displayPath } ?: "") }
    var port by remember { mutableStateOf((initial?.port ?: 445).toString()) }
    var guest by remember { mutableStateOf(initial?.guest ?: false) }
    var username by remember { mutableStateOf(initial?.username.orEmpty()) }
    var domain by remember { mutableStateOf(initial?.domain.orEmpty()) }
    // 編集のときは、入力しなければ保存済みのパスワードを使う
    var password by remember { mutableStateOf("") }
    var testing by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val parsed = parseSmbAddress(address)
    fun build(): SmbServer? {
        val (host, share, path) = parsed ?: return null
        return SmbServer(
            id = initial?.id ?: ("s" + Clock.System.now().toEpochMilliseconds()),
            name = name.trim().ifBlank { share },
            host = host,
            share = share,
            path = path,
            port = port.toIntOrNull()?.takeIf { it in 1..65535 } ?: 445,
            username = if (guest) "" else username.trim(),
            domain = if (guest) "" else domain.trim(),
            guest = guest,
        )
    }
    val passwordArg: String? = if (guest) "" else password.takeIf { it.isNotEmpty() || initial == null }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "共有フォルダを追加" else "共有フォルダを編集") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    address,
                    { address = it; testResult = null },
                    label = { Text("場所") },
                    placeholder = { Text("\\\\NAS\\Music または smb://192.168.1.10/Music") },
                    singleLine = true,
                    isError = address.isNotBlank() && parsed == null,
                    supportingText = { Text(if (address.isNotBlank() && parsed == null) "「\\\\サーバー名\\共有名」の形で入力してください" else "サーバー名（または IP アドレス）と共有名。続けてフォルダも指定できます") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(name, { name = it }, label = { Text("表示名（省略可）") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { guest = !guest; testResult = null }) {
                    Checkbox(checked = guest, onCheckedChange = { guest = it; testResult = null })
                    Text("ゲスト（ユーザー名なし）で接続")
                }
                if (!guest) {
                    OutlinedTextField(username, { username = it; testResult = null }, label = { Text("ユーザー名") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(
                        password,
                        { password = it; testResult = null },
                        label = { Text("パスワード") },
                        placeholder = { if (initial != null) Text("変更しないときは空のまま") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(domain, { domain = it }, label = { Text("ドメイン（省略可）") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                OutlinedTextField(
                    port,
                    { port = it.filter(Char::isDigit).take(5); testResult = null },
                    label = { Text("ポート") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        enabled = parsed != null && !testing,
                        onClick = {
                            val server = build() ?: return@TextButton
                            testing = true
                            testResult = null
                            scope.launch {
                                testResult = runCatching { shares.test(server, passwordArg) }
                                    .fold({ "接続できました" }, { "接続できませんでした：" + smbErrorMessage(it) })
                                testing = false
                            }
                        },
                    ) { Text("接続テスト") }
                    if (testing) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                }
                testResult?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (it.startsWith("接続できました")) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    )
                }
                Text(
                    "パスワードは端末の中で暗号化して保存します。SMB2・SMB3 に対応しています（古い SMB1 だけの機器にはつながりません）。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (initial != null) {
                    TextButton(onClick = { confirmDelete = true }) { Text("この共有フォルダを削除", color = MaterialTheme.colorScheme.error) }
                }
                Spacer(Modifier.height(4.dp))
            }
        },
        confirmButton = {
            TextButton(enabled = parsed != null, onClick = {
                val server = build() ?: return@TextButton
                shares.save(server, passwordArg)
                onSaved(server)
            }) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("キャンセル") } },
    )

    if (confirmDelete && initial != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("共有フォルダを削除") },
            text = { Text("「${initial.name}」を一覧から削除しますか？（共有フォルダの中のファイルは消えません）") },
            confirmButton = {
                TextButton(onClick = {
                    shares.remove(initial.id)
                    confirmDelete = false
                    onDeleted(initial)
                }) { Text("削除") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("キャンセル") } },
        )
    }
}

/**
 * 「\\host\share\folder」「smb://host/share/folder」「host/share」などを、(ホスト, 共有名, フォルダ) に分ける。
 * 共有名がなければ null。
 */
fun parseSmbAddress(input: String): Triple<String, String, String>? {
    val text = input.trim().removePrefix("smb:").replace('\\', '/').trimStart('/').trimEnd('/')
    val parts = text.split('/').filter { it.isNotBlank() }
    if (parts.size < 2) return null
    val host = parts[0].substringAfterLast('@')
    if (host.isBlank()) return null
    return Triple(host, parts[1], parts.drop(2).joinToString("/"))
}

/** 接続できなかった理由を、わかりやすい言葉にする。 */
internal fun smbErrorMessage(e: Throwable): String {
    val text = generateSequence(e) { it.cause }.mapNotNull { it.message }.joinToString(" / ")
    return when {
        "STATUS_LOGON_FAILURE" in text -> "ユーザー名かパスワードが違います"
        "STATUS_ACCESS_DENIED" in text -> "アクセスが拒否されました（権限がありません）"
        "STATUS_BAD_NETWORK_NAME" in text -> "共有名が見つかりません"
        "STATUS_OBJECT_NAME_NOT_FOUND" in text || "STATUS_OBJECT_PATH_NOT_FOUND" in text -> "フォルダが見つかりません"
        "STATUS_ACCOUNT_DISABLED" in text || "STATUS_ACCOUNT_RESTRICTION" in text -> "このアカウントでは接続できません（ゲストが無効など）"
        "UnknownHost" in text || "Unable to resolve" in text -> "サーバーが見つかりません（名前や IP アドレスを確認してください）"
        "timed out" in text.lowercase() || "Timeout" in text -> "時間内に応答がありませんでした（同じネットワークにいるか確認してください）"
        "Connection refused" in text || "ECONNREFUSED" in text -> "接続を拒否されました（SMB が有効か、ポート番号を確認してください）"
        else -> text.ifBlank { "不明なエラー" }
    }
}

private fun formatSize(bytes: Long): String = when {
    bytes >= 1024L * 1024 * 1024 -> "${(bytes * 10 / (1024L * 1024 * 1024)) / 10.0} GB"
    bytes >= 1024L * 1024 -> "${(bytes * 10 / (1024L * 1024)) / 10.0} MB"
    bytes >= 1024 -> "${bytes / 1024} KB"
    else -> "$bytes B"
}
