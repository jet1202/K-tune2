package com.ktune.shared.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ktune.shared.i18n.tr
import com.ktune.shared.model.Song
import com.ktune.shared.network.NetworkShares
import com.ktune.shared.network.SmbServer
import com.ktune.shared.network.SmbSongs
import com.ktune.shared.util.runCatchingCancellable
import kotlinx.coroutines.flow.drop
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
            TwoLineRow(
                title = server.name,
                subtitle = server.displayPath,
                onClick = { onOpen(server) },
                artwork = { IconTile(Icons.Default.Storage, MaterialTheme.colorScheme.secondaryContainer) },
                trailing = { IconButton(onClick = { onEdit(server) }) { Icon(Icons.Default.Edit, tr("編集", "Edit")) } },
            )
        }
        TwoLineRow(
            title = tr("共有フォルダを追加", "Add shared folder"),
            subtitle = tr("NAS や Windows の共有フォルダ（SMB）", "NAS or Windows shared folders (SMB)"),
            onClick = onAdd,
            titleColor = MaterialTheme.colorScheme.primary,
            artwork = { IconTile(Icons.Default.Add, MaterialTheme.colorScheme.surfaceVariant, tint = MaterialTheme.colorScheme.primary) },
        )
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
    val (load, retry) = rememberLoad(server, path, errorMessage = ::smbErrorMessage) { shares.list(server.id, path) }
    when (load) {
        is Load.Failed -> ErrorMessage(load.message, onRetry = retry, modifier = Modifier.fillMaxSize())
        Load.Loading -> Loading(Modifier.fillMaxSize())
        is Load.Ready -> {
            val list = load.value
            val folders = list.filter { it.isDirectory }
            val audio = list.filter { !it.isDirectory && shares.isAudio(it.name) }
            val songs = audio.map { SmbSongs.song(server, it) }
            LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding) {
                item {
                    Text(
                        server.copy(path = path).displayPath,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
                if (songs.isNotEmpty()) {
                    item {
                        PlayShuffleButtons(
                            onPlay = { onPlay(songs, 0, false) },
                            onShuffle = { onPlay(songs, 0, true) },
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        )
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
                            Text(formatBytes(audio[index].size), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                if (folders.isEmpty() && songs.isEmpty()) {
                    item {
                        Text(
                            tr("このフォルダには、フォルダも再生できる曲もありません", "This folder has no subfolders or playable songs"),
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
    var address by remember { mutableStateOf(initial?.displayPath.orEmpty()) }
    var port by remember { mutableStateOf((initial?.port ?: 445).toString()) }
    var guest by remember { mutableStateOf(initial?.guest ?: false) }
    var username by remember { mutableStateOf(initial?.username.orEmpty()) }
    var domain by remember { mutableStateOf(initial?.domain.orEmpty()) }
    // 編集のときは、入力しなければ保存済みのパスワードを使う
    val passwordState = rememberTextFieldState()
    val password = passwordState.text.toString()
    var testing by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    // パスワードを打ち直したら、前の接続テストの結果は消す
    LaunchedEffect(passwordState) { snapshotFlow { passwordState.text.toString() }.drop(1).collect { testResult = null } }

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
        title = { Text(if (initial == null) tr("共有フォルダを追加", "Add shared folder") else tr("共有フォルダを編集", "Edit shared folder")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    address,
                    { address = it; testResult = null },
                    label = { Text(tr("場所", "Location")) },
                    placeholder = { Text(tr("\\\\NAS\\Music または smb://192.168.1.10/Music", "\\\\NAS\\Music or smb://192.168.1.10/Music")) },
                    singleLine = true,
                    isError = address.isNotBlank() && parsed == null,
                    supportingText = { Text(if (address.isNotBlank() && parsed == null) tr("「\\\\サーバー名\\共有名」の形で入力してください", "Enter it as \\\\server\\share") else tr("サーバー名（または IP アドレス）と共有名。続けてフォルダも指定できます", "Server name (or IP address) and share name, optionally followed by a folder")) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(name, { name = it }, label = { Text(tr("表示名（省略可）", "Display name (optional)")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { guest = !guest; testResult = null }) {
                    Checkbox(checked = guest, onCheckedChange = { guest = it; testResult = null })
                    Text(tr("ゲスト（ユーザー名なし）で接続", "Connect as guest (no username)"))
                }
                if (!guest) {
                    OutlinedTextField(username, { username = it; testResult = null }, label = { Text(tr("ユーザー名", "Username")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedSecureTextField(
                        state = passwordState,
                        label = { Text(tr("パスワード", "Password")) },
                        placeholder = { if (initial != null) Text(tr("変更しないときは空のまま", "Leave empty to keep the current one")) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(domain, { domain = it }, label = { Text(tr("ドメイン（省略可）", "Domain (optional)")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                OutlinedTextField(
                    port,
                    { port = it.filter(Char::isDigit).take(5); testResult = null },
                    label = { Text(tr("ポート", "Port")) },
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
                                testResult = runCatchingCancellable { shares.test(server, passwordArg) }
                                    .fold({ tr("接続できました", "Connected") }, { tr("接続できませんでした：", "Couldn't connect: ") + smbErrorMessage(it) })
                                testing = false
                            }
                        },
                    ) { Text(tr("接続テスト", "Test connection")) }
                    if (testing) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                }
                testResult?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (it.startsWith(tr("接続できました", "Connected"))) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    )
                }
                Text(
                    tr("パスワードは端末の中で暗号化して保存します。SMB2・SMB3 に対応しています（古い SMB1 だけの機器にはつながりません）。", "Passwords are stored encrypted on this device. SMB2 and SMB3 are supported (devices that only speak the old SMB1 won't connect)."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (initial != null) {
                    TextButton(onClick = { confirmDelete = true }) { Text(tr("この共有フォルダを削除", "Remove this shared folder"), color = MaterialTheme.colorScheme.error) }
                }
                Spacer(Modifier.height(4.dp))
            }
        },
        confirmButton = {
            TextButton(enabled = parsed != null, onClick = {
                val server = build() ?: return@TextButton
                shares.save(server, passwordArg)
                onSaved(server)
            }) { Text(tr("保存", "Save")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("キャンセル", "Cancel")) } },
    )

    if (confirmDelete && initial != null) {
        ConfirmDialog(
            title = tr("共有フォルダを削除", "Remove shared folder"),
            text = tr("「${initial.name}」を一覧から削除しますか？（共有フォルダの中のファイルは消えません）", "Remove \"${initial.name}\" from the list? (Files in the shared folder are not deleted.)"),
            confirmLabel = tr("削除", "Delete"),
            onConfirm = {
                shares.remove(initial.id)
                onDeleted(initial)
            },
            onDismiss = { confirmDelete = false },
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
        "STATUS_LOGON_FAILURE" in text -> tr("ユーザー名かパスワードが違います", "Wrong username or password")
        "STATUS_ACCESS_DENIED" in text -> tr("アクセスが拒否されました（権限がありません）", "Access denied (no permission)")
        "STATUS_BAD_NETWORK_NAME" in text -> tr("共有名が見つかりません", "Share not found")
        "STATUS_OBJECT_NAME_NOT_FOUND" in text || "STATUS_OBJECT_PATH_NOT_FOUND" in text -> tr("フォルダが見つかりません", "Folder not found")
        "STATUS_ACCOUNT_DISABLED" in text || "STATUS_ACCOUNT_RESTRICTION" in text -> tr("このアカウントでは接続できません（ゲストが無効など）", "This account can't connect (guest access may be disabled)")
        "UnknownHost" in text || "Unable to resolve" in text -> tr("サーバーが見つかりません（名前や IP アドレスを確認してください）", "Server not found (check the name or IP address)")
        "timed out" in text.lowercase() || "Timeout" in text -> tr("時間内に応答がありませんでした（同じネットワークにいるか確認してください）", "No response in time (make sure you're on the same network)")
        "Connection refused" in text || "ECONNREFUSED" in text -> tr("接続を拒否されました（SMB が有効か、ポート番号を確認してください）", "Connection refused (check that SMB is enabled and the port number)")
        else -> text.ifBlank { tr("不明なエラー", "Unknown error") }
    }
}
