package com.ktune.shared.ui

import com.ktune.shared.network.SmbServer

import com.ktune.shared.storage.LocalPlaylist
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.Box
import com.ktune.shared.download.DownloadEntry
import com.ktune.shared.download.DownloadStatus
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.DownloadForOffline
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ktune.shared.model.AccountInfo
import com.ktune.shared.model.CollectionPage
import com.ktune.shared.model.HomeSection
import com.ktune.shared.model.MusicItem
import com.ktune.shared.model.Song

/** 読み込み状態。 */
sealed interface Load<out T> {
    data object Loading : Load<Nothing>
    data class Ready<T>(val value: T) : Load<T>
    data class Failed(val message: String) : Load<Nothing>
}

/** [keys] が変わるか、返した関数を呼ぶと読み込み直す。 */
@Composable
fun <T> rememberLoad(vararg keys: Any?, block: suspend () -> T): Pair<Load<T>, () -> Unit> {
    var attempt by remember { mutableIntStateOf(0) }
    var state by remember(*keys) { mutableStateOf<Load<T>>(Load.Loading) }
    LaunchedEffect(*keys, attempt) {
        state = Load.Loading
        state = try {
            Load.Ready(block())
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Throwable) {
            Load.Failed(e.message ?: e.toString())
        }
    }
    return state to { attempt++ }
}

// ---------------- ホーム ----------------

@Composable
fun HomeScreen(
    load: Load<List<HomeSection>>,
    onRetry: () -> Unit,
    onItemClick: (MusicItem) -> Unit,
    accountButton: @Composable () -> Unit,
    contentPadding: PaddingValues,
) {
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("ホーム", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            accountButton()
        }
        when (load) {
            Load.Loading -> Loading()
            is Load.Failed -> ErrorMessage(load.message, onRetry)
            is Load.Ready -> LazyColumn(contentPadding = contentPadding, modifier = Modifier.fillMaxSize()) {
                items(load.value) { section ->
                    SectionTitle(section.title)
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        items(section.items) { item -> ItemCard(item, onClick = { onItemClick(item) }) }
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }
        }
    }
}

/** ホーム右上のアカウントボタン。 */
@Composable
fun AccountButton(account: AccountInfo?, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        AccountAvatar(account, 32.dp)
    }
}

// ---------------- ライブラリ ----------------

@Composable
fun LibraryScreen(
    isLoggedIn: Boolean,
    pins: List<MusicItem.CollectionItem>,
    load: Load<List<MusicItem.CollectionItem>>,
    onRetry: () -> Unit,
    onLogin: () -> Unit,
    onOpen: (MusicItem.CollectionItem) -> Unit,
    contentPadding: PaddingValues,
    downloads: List<DownloadEntry>? = null,
    currentVideoId: String? = null,
    onPlayDownloads: (songs: List<Song>, startIndex: Int, shuffle: Boolean) -> Unit = { _, _, _ -> },
    onRetryDownload: (Song) -> Unit = {},
    localPlaylists: List<LocalPlaylist> = emptyList(),
    onOpenLocalPlaylist: (LocalPlaylist) -> Unit = {},
    onCreatePlaylist: () -> Unit = {},
    smbServers: List<SmbServer>? = null,
    onOpenSmb: (SmbServer) -> Unit = {},
    onEditSmb: (SmbServer) -> Unit = {},
    onAddSmb: () -> Unit = {},
) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        Text(
            "ライブラリ",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 8.dp),
        )
        PrimaryTabRow(selectedTabIndex = tab) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("YouTube Music") }, unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant)
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("ローカル") }, unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        when (tab) {
            0 -> YouTubeLibrary(isLoggedIn, pins, load, onRetry, onLogin, onOpen, contentPadding)
            else -> LocalLibrary(
                localPlaylists, onOpenLocalPlaylist, onCreatePlaylist,
                downloads, currentVideoId, onPlayDownloads, onRetryDownload, contentPadding,
                smbServers, onOpenSmb, onEditSmb, onAddSmb,
            )
        }
    }
}

@Composable
private fun YouTubeLibrary(
    isLoggedIn: Boolean,
    pins: List<MusicItem.CollectionItem>,
    load: Load<List<MusicItem.CollectionItem>>,
    onRetry: () -> Unit,
    onLogin: () -> Unit,
    onOpen: (MusicItem.CollectionItem) -> Unit,
    contentPadding: PaddingValues,
) {
    LazyColumn(contentPadding = contentPadding, modifier = Modifier.fillMaxSize()) {
        if (pins.isNotEmpty()) {
            item { SectionTitle("ピン止め") }
            items(pins, key = { "pin-${it.browseId}" }) { CollectionRow(it, pinned = true, onClick = { onOpen(it) }) }
        }
        if (!isLoggedIn) {
            item {
                Column(
                    Modifier.fillMaxWidth().padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        "YouTube Music にログインすると、プレイリストや高く評価した曲を表示できます。",
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = onLogin) { Text("ログイン") }
                }
            }
            return@LazyColumn
        }
        when (load) {
            Load.Loading -> item { Loading(Modifier.height(240.dp)) }
            is Load.Failed -> item { ErrorMessage(load.message, onRetry, Modifier.height(240.dp)) }
            is Load.Ready -> {
                item { SectionTitle("プレイリスト") }
                items(load.value, key = { it.browseId }) { CollectionRow(it, pinned = false, onClick = { onOpen(it) }) }
            }
        }
    }
}

@Composable
private fun CollectionRow(item: MusicItem.CollectionItem, pinned: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Artwork(item.thumbnailUrl, 56.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(item.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
            Text(
                item.subtitle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (pinned) Icon(Icons.Default.PushPin, contentDescription = "ピン止め中", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
    }
}

/** ライブラリの「ローカル」タブ：アプリ内のプレイリストと、ダウンロードした曲。 */
@Composable
private fun LocalLibrary(
    playlists: List<LocalPlaylist>,
    onOpenPlaylist: (LocalPlaylist) -> Unit,
    onCreatePlaylist: () -> Unit,
    entries: List<DownloadEntry>?,
    currentVideoId: String?,
    onPlay: (songs: List<Song>, startIndex: Int, shuffle: Boolean) -> Unit,
    onRetry: (Song) -> Unit,
    contentPadding: PaddingValues,
    smbServers: List<SmbServer>?,
    onOpenSmb: (SmbServer) -> Unit,
    onEditSmb: (SmbServer) -> Unit,
    onAddSmb: () -> Unit,
) {
    val done = entries.orEmpty().filter { it.status == DownloadStatus.Completed }
    val pending = entries.orEmpty().filter { it.status != DownloadStatus.Completed }
    val songs = done.map { it.song }
    LazyColumn(contentPadding = contentPadding, modifier = Modifier.fillMaxSize()) {
        item { SectionTitle("プレイリスト") }
        item {
            Row(
                Modifier.fillMaxWidth().clickable(onClick = onCreatePlaylist).padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(7.dp), modifier = Modifier.size(56.dp)) {
                    Box(contentAlignment = Alignment.Center) { Icon(Icons.Default.Add, null, tint = MaterialTheme.colorScheme.primary) }
                }
                Spacer(Modifier.width(12.dp))
                Text("新しいプレイリスト", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary)
            }
        }
        items(playlists, key = { "lp-${it.id}" }) { p -> LocalPlaylistRow(p, onClick = { onOpenPlaylist(p) }) }

        if (smbServers != null) {
            item { SectionTitle("共有フォルダ") }
            item { SmbServerRows(smbServers, onOpenSmb, onEditSmb, onAddSmb) }
        }

        item { SectionTitle("ダウンロード") }
        if (entries == null) {
            item { LocalMessage("この環境ではダウンロードできません") }
            return@LazyColumn
        }
        if (entries.isEmpty()) {
            item { LocalMessage("ダウンロードした曲がここに表示されます。曲やプレイリストのメニューから「ダウンロード」を選んでください。") }
            return@LazyColumn
        }
        item {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                Text(
                    "${done.size}曲・${formatBytes(done.sumOf { it.bytes })}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(onClick = { onPlay(songs, 0, false) }, enabled = songs.isNotEmpty()) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null)
                        Spacer(Modifier.size(4.dp))
                        Text("再生")
                    }
                    FilledTonalButton(onClick = { onPlay(songs, 0, true) }, enabled = songs.isNotEmpty()) {
                        Icon(Icons.Default.Shuffle, contentDescription = null)
                        Spacer(Modifier.size(4.dp))
                        Text("シャッフル")
                    }
                }
            }
        }
        if (pending.isNotEmpty()) {
            item {
                Text(
                    "ダウンロード中（${pending.size}曲）",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 4.dp),
                )
            }
            items(pending, key = { "p-${it.song.videoId}" }) { entry -> PendingDownloadRow(entry, onRetry) }
        }
        itemsIndexed(done, key = { _, e -> "d-${e.song.videoId}" }) { index, entry ->
            SongRow(entry.song, onClick = { onPlay(songs, index, false) }, isCurrent = entry.song.videoId == currentVideoId)
        }
    }
}

@Composable
private fun LocalMessage(text: String) {
    Text(
        text,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp),
        textAlign = TextAlign.Center,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodyMedium,
    )
}

@Composable
private fun PendingDownloadRow(entry: DownloadEntry, onRetry: (Song) -> Unit) {
    val failed = entry.status == DownloadStatus.Failed
    Row(
        Modifier.fillMaxWidth()
            .clickable(enabled = failed) { onRetry(entry.song) }
            .padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Artwork(entry.song.thumbnailUrl, 48.dp, shape = RoundedCornerShape(6.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(entry.song.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                when (entry.status) {
                    DownloadStatus.Queued -> "順番を待っています"
                    DownloadStatus.WaitingForNetwork -> "Wi-Fi への接続を待っています"
                    DownloadStatus.Downloading -> entry.progress?.let { "ダウンロード中 ${(it * 100).toInt()}%" } ?: "ダウンロード中"
                    DownloadStatus.Failed -> "失敗しました（タップでやり直す）"
                    DownloadStatus.Completed -> ""
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
            if (entry.status == DownloadStatus.Downloading) {
                Spacer(Modifier.height(4.dp))
                val progress = entry.progress
                if (progress != null) LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                else LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }
        SongMenuButton(entry.song)
    }
}

/** バイト数を「12.3 MB」のように表示する。 */
fun formatBytes(bytes: Long): String {
    val mb = bytes / (1024.0 * 1024.0)
    return when {
        mb >= 1024 -> "${(mb / 1024 * 10).toLong() / 10.0} GB"
        mb >= 1 -> "${(mb * 10).toLong() / 10.0} MB"
        else -> "${bytes / 1024} KB"
    }
}

// ---------------- プレイリスト / アルバム ----------------

/**
 * プレイリスト・アルバムの画面。
 * - 「再生」「シャッフル」はキューを入れ替える
 * - 曲をタップすると、その曲から最後までをキューに入れる
 */
@Composable
fun CollectionScreen(
    load: Load<CollectionPage>,
    onRetry: () -> Unit,
    loadMore: suspend (String) -> Pair<List<Song>, String?>,
    currentVideoId: String?,
    onPlaySongs: (songs: List<Song>, startIndex: Int) -> Unit,
    onPlayAll: (shuffle: Boolean) -> Unit,
    contentPadding: PaddingValues,
) {
    when (load) {
        Load.Loading -> Loading()
        is Load.Failed -> ErrorMessage(load.message, onRetry)
        is Load.Ready -> {
            val page = load.value
            var songs by remember(page) { mutableStateOf(page.songs) }
            var continuation by remember(page) { mutableStateOf(page.continuation) }
            var loadingMore by remember(page) { mutableStateOf(false) }
            val listState = rememberLazyListState()
            val nearEnd by remember {
                derivedStateOf {
                    val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                    last >= listState.layoutInfo.totalItemsCount - 5
                }
            }
            LaunchedEffect(nearEnd, continuation) {
                val token = continuation
                if (nearEnd && token != null && !loadingMore) {
                    loadingMore = true
                    runCatching { loadMore(token) }
                        .onSuccess { (more, next) ->
                            songs = (songs + more).distinctBy { it.videoId }
                            continuation = next
                        }
                        .onFailure { continuation = null }
                    loadingMore = false
                }
            }

            LazyColumn(state = listState, contentPadding = contentPadding, modifier = Modifier.fillMaxSize()) {
                item {
                    Column(
                        Modifier.fillMaxWidth().padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Artwork(page.thumbnailUrl, 200.dp, shape = RoundedCornerShape(12.dp))
                        Spacer(Modifier.height(12.dp))
                        Text(page.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                        if (page.subtitle.isNotBlank()) {
                            Text(
                                page.subtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Button(onClick = { onPlayAll(false) }, enabled = songs.isNotEmpty()) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null)
                                Spacer(Modifier.size(4.dp))
                                Text("再生")
                            }
                            FilledTonalButton(onClick = { onPlayAll(true) }, enabled = songs.isNotEmpty()) {
                                Icon(Icons.Default.Shuffle, contentDescription = null)
                                Spacer(Modifier.size(4.dp))
                                Text("シャッフル")
                            }
                        }
                    }
                }
                if (songs.isEmpty()) {
                    item {
                        Text(
                            "再生できる曲がありません",
                            modifier = Modifier.fillMaxWidth().padding(24.dp),
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                itemsIndexed(songs, key = { i, s -> "$i-${s.videoId}" }) { index, song ->
                    SongRow(song, onClick = { onPlaySongs(songs, index) }, isCurrent = song.videoId == currentVideoId)
                }
                if (loadingMore) item { Loading(Modifier.height(64.dp)) }
            }
        }
    }
}

@Composable
fun ScreenHeader(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.headlineMedium,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp),
    )
}
