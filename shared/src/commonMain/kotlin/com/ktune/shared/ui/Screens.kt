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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ktune.shared.download.DownloadEntry
import com.ktune.shared.download.DownloadStatus
import com.ktune.shared.i18n.tr
import com.ktune.shared.model.AccountInfo
import com.ktune.shared.model.CollectionChunk
import com.ktune.shared.model.CollectionPage
import com.ktune.shared.model.HomeSection
import com.ktune.shared.model.MusicItem
import com.ktune.shared.model.Song
import com.ktune.shared.model.SongSort
import com.ktune.shared.network.SmbServer
import com.ktune.shared.storage.LocalPlaylist
import com.ktune.shared.util.runCatchingCancellable
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

/** 読み込み状態。 */
sealed interface Load<out T> {
    data object Loading : Load<Nothing>
    data class Ready<T>(val value: T) : Load<T>
    data class Failed(val message: String) : Load<Nothing>
}

/**
 * [keys] が変わるか、返した関数を呼ぶと読み込み直す。
 * [errorMessage] で、失敗したときに画面に出す文言を決められる。
 */
@Composable
fun <T> rememberLoad(
    vararg keys: Any?,
    errorMessage: (Throwable) -> String = { it.message ?: it.toString() },
    block: suspend () -> T,
): Pair<Load<T>, () -> Unit> {
    var attempt by remember { mutableIntStateOf(0) }
    var state by remember(*keys) { mutableStateOf<Load<T>>(Load.Loading) }
    LaunchedEffect(*keys, attempt) {
        state = Load.Loading
        state = runCatchingCancellable { block() }.fold({ Load.Ready(it) }, { Load.Failed(errorMessage(it)) })
    }
    return state to { attempt++ }
}

/** 読み込み直しても、読み込み済みの中身を出したままにする読み込み（引っ張って更新する画面用）。 */
class RefreshableLoad<T>(
    val load: Load<T>,
    /** 中身を出したまま読み込み直している。 */
    val refreshing: Boolean,
    /** 読み込み直す。 */
    val refresh: () -> Unit,
)

/**
 * [rememberLoad] と同じだが、読み込み済みのときに読み込み直しても [Load.Loading] に戻さない。
 * 失敗したら [Load.Failed] にする。
 */
@Composable
fun <T> rememberRefreshableLoad(
    vararg keys: Any?,
    errorMessage: (Throwable) -> String = { it.message ?: it.toString() },
    block: suspend () -> T,
): RefreshableLoad<T> {
    var attempt by remember { mutableIntStateOf(0) }
    var state by remember(*keys) { mutableStateOf<Load<T>>(Load.Loading) }
    var refreshing by remember(*keys) { mutableStateOf(false) }
    LaunchedEffect(*keys, attempt) {
        if (state is Load.Ready) refreshing = true else state = Load.Loading
        try {
            state = runCatchingCancellable { block() }.fold({ Load.Ready(it) }, { Load.Failed(errorMessage(it)) })
        } finally {
            refreshing = false
        }
    }
    return RefreshableLoad(state, refreshing) { attempt++ }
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
            Text(tr("ホーム", "Home", "الرئيسية", "Hejmo"), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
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

/** ライブラリで選んでいるタブ。プレイリストを開いて戻ってきても同じタブを出すため、画面の外で持つ。 */
class LibraryTabs {
    /** 0：YouTube Music、1：ローカル。 */
    var tab by mutableIntStateOf(0)
    /** YouTube Music の中の「共有」を出している。 */
    var showShared by mutableStateOf(false)
}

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
    downloadSort: SongSort = SongSort.AddedReverse,
    onDownloadSortChange: (SongSort) -> Unit = {},
    localPlaylists: List<LocalPlaylist> = emptyList(),
    onOpenLocalPlaylist: (LocalPlaylist) -> Unit = {},
    onCreatePlaylist: () -> Unit = {},
    /** YouTube Music に新しいプレイリストを作る（ログインしているときだけ出す）。 */
    onCreateYouTubePlaylist: () -> Unit = {},
    /** 共有された URL から、プレイリスト・ミックスリストを取り込む。 */
    onImportPlaylist: () -> Unit = {},
    /** YouTube Music のライブラリを、中身を出したまま読み込み直している（引っ張って更新）。 */
    libraryRefreshing: Boolean = false,
    onRefreshLibrary: () -> Unit = onRetry,
    /** URL から取り込んだ他の人のプレイリスト（「共有」）。 */
    sharedPlaylists: List<MusicItem.CollectionItem> = emptyList(),
    tabs: LibraryTabs = remember { LibraryTabs() },
    smbServers: List<SmbServer>? = null,
    onOpenSmb: (SmbServer) -> Unit = {},
    onEditSmb: (SmbServer) -> Unit = {},
    onAddSmb: () -> Unit = {},
) {
    val tab = tabs.tab
    Column(Modifier.fillMaxSize()) {
        Text(
            tr("ライブラリ", "Library", "المكتبة", "Biblioteko"),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 8.dp),
        )
        PrimaryTabRow(selectedTabIndex = tab) {
            Tab(selected = tab == 0, onClick = { tabs.tab = 0 }, text = { Text("YouTube Music") }, unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant)
            Tab(selected = tab == 1, onClick = { tabs.tab = 1 }, text = { Text(tr("ローカル", "Local", "محلي", "Lokaj")) }, unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        when (tab) {
            0 -> YouTubeLibrary(
                isLoggedIn, pins, load, sharedPlaylists, tabs, onRetry, onLogin, onOpen, onCreateYouTubePlaylist, onImportPlaylist,
                libraryRefreshing, onRefreshLibrary, contentPadding,
            )
            else -> LocalLibrary(
                localPlaylists, onOpenLocalPlaylist, onCreatePlaylist,
                downloads, currentVideoId, onPlayDownloads, onRetryDownload, downloadSort, onDownloadSortChange, contentPadding,
                smbServers, onOpenSmb, onEditSmb, onAddSmb,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun YouTubeLibrary(
    isLoggedIn: Boolean,
    pins: List<MusicItem.CollectionItem>,
    load: Load<List<MusicItem.CollectionItem>>,
    shared: List<MusicItem.CollectionItem>,
    tabs: LibraryTabs,
    onRetry: () -> Unit,
    onLogin: () -> Unit,
    onOpen: (MusicItem.CollectionItem) -> Unit,
    onCreatePlaylist: () -> Unit,
    onImportPlaylist: () -> Unit,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    contentPadding: PaddingValues,
) {
    val showShared = tabs.showShared
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = !showShared,
                onClick = { tabs.showShared = false },
                label = { Text(tr("自分", "Mine", "قوائمي", "Miaj")) },
            )
            FilterChip(
                selected = showShared,
                onClick = { tabs.showShared = true },
                label = { Text(tr("共有", "Shared", "المشتركة", "Komunaj") + if (shared.isNotEmpty()) " ${shared.size}" else "") },
            )
        }
        // いちばん上でさらに下に引っ張ると、読み込み直す
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize(),
            enabled = if (showShared) shared.isNotEmpty() else isLoggedIn,
        ) {
            if (showShared) {
                SharedYouTubeLibrary(shared, onOpen, onImportPlaylist, contentPadding)
            } else {
                MyYouTubeLibrary(isLoggedIn, pins, load, onRetry, onLogin, onOpen, onCreatePlaylist, contentPadding)
            }
        }
    }
}

/** 「自分」：ピン止めと、YouTube Music のアカウントのライブラリのプレイリスト。 */
@Composable
private fun MyYouTubeLibrary(
    isLoggedIn: Boolean,
    pins: List<MusicItem.CollectionItem>,
    load: Load<List<MusicItem.CollectionItem>>,
    onRetry: () -> Unit,
    onLogin: () -> Unit,
    onOpen: (MusicItem.CollectionItem) -> Unit,
    onCreatePlaylist: () -> Unit,
    contentPadding: PaddingValues,
) {
    LazyColumn(contentPadding = contentPadding, modifier = Modifier.fillMaxSize()) {
        if (pins.isNotEmpty()) {
            item { SectionTitle(tr("ピン止め", "Pin", "تثبيت", "Fiksi")) }
            items(pins, key = { "pin-${it.browseId}" }) { CollectionRow(it, pinned = true, onClick = { onOpen(it) }) }
        }
        if (!isLoggedIn) {
            item {
                Column(
                    Modifier.fillMaxWidth().padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        tr("YouTube Music にログインすると、プレイリストや高く評価した曲を表示できます。", "Log in to YouTube Music to see your playlists and liked songs.", "سجّل الدخول إلى YouTube Music لعرض قوائمك والأغاني التي أعجبتك.", "Ensalutu al YouTube Music por vidi viajn ludlistojn kaj ŝatatajn kantojn."),
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = onLogin) { Text(tr("ログイン", "Log in", "تسجيل الدخول", "Ensaluti")) }
                }
            }
            return@LazyColumn
        }
        when (load) {
            Load.Loading -> item { Loading(Modifier.height(240.dp)) }
            is Load.Failed -> item { ErrorMessage(load.message, onRetry, Modifier.height(240.dp)) }
            is Load.Ready -> {
                item { SectionTitle(tr("プレイリスト", "Playlists", "القوائم", "Ludlistoj")) }
                item(key = "new-playlist") {
                    TwoLineRow(
                        title = tr("新しいプレイリスト", "New playlist", "قائمة جديدة", "Nova ludlisto"),
                        subtitle = "",
                        onClick = onCreatePlaylist,
                        titleColor = MaterialTheme.colorScheme.primary,
                        artwork = { IconTile(Icons.Default.Add, MaterialTheme.colorScheme.surfaceVariant, tint = MaterialTheme.colorScheme.primary) },
                    )
                }
                items(load.value, key = { it.browseId }) { CollectionRow(it, pinned = false, onClick = { onOpen(it) }) }
            }
        }
    }
}

/** 「共有」：URL から取り込んだ他の人のプレイリスト。ログインしていなくても使える。 */
@Composable
private fun SharedYouTubeLibrary(
    shared: List<MusicItem.CollectionItem>,
    onOpen: (MusicItem.CollectionItem) -> Unit,
    onImportPlaylist: () -> Unit,
    contentPadding: PaddingValues,
) {
    LazyColumn(contentPadding = contentPadding, modifier = Modifier.fillMaxSize()) {
        item(key = "import") {
            TwoLineRow(
                title = tr("URL から取り込む", "Import from URL", "استيراد من رابط", "Importi el URL"),
                subtitle = tr("YouTube のプレイリスト・ミックスリスト", "YouTube playlists and mixes", "قوائم ومزيجات YouTube", "Ludlistoj kaj miksaĵoj de YouTube"),
                onClick = onImportPlaylist,
                titleColor = MaterialTheme.colorScheme.primary,
                artwork = { IconTile(Icons.Default.Link, MaterialTheme.colorScheme.surfaceVariant, tint = MaterialTheme.colorScheme.primary) },
            )
        }
        if (shared.isEmpty()) {
            item {
                LocalMessage(
                    tr(
                        "他の人のプレイリストの URL を取り込むと、ここに表示されます。曲は写さず、開くたびに YouTube の最新の内容を読み込みます。",
                        "Playlists you import from other people's URLs appear here. Songs aren't copied: the latest version is loaded from YouTube each time you open one.",
                        "تظهر هنا القوائم التي تستوردها من روابط الآخرين. لا تُنسخ الأغاني: يُحمّل أحدث محتوى من YouTube في كل مرة تفتحها.",
                        "Ludlistoj importitaj el URL-oj de aliaj homoj aperas ĉi tie. Kantoj ne estas kopiitaj: la plej nova versio estas ŝargata el YouTube ĉiufoje.",
                    ),
                )
            }
        }
        items(shared, key = { "shared-${it.browseId}" }) { CollectionRow(it, pinned = false, onClick = { onOpen(it) }) }
    }
}

@Composable
private fun CollectionRow(item: MusicItem.CollectionItem, pinned: Boolean, onClick: () -> Unit) {
    TwoLineRow(
        title = item.title,
        subtitle = item.subtitle,
        onClick = onClick,
        artwork = { Artwork(item.thumbnailUrl, 56.dp) },
        trailing = if (pinned) {
            { Icon(Icons.Default.PushPin, contentDescription = tr("ピン止め中", "Pinned", "مثبّتة", "Fiksitaj"), tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp)) }
        } else null,
    )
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
    sort: SongSort,
    onSortChange: (SongSort) -> Unit,
    contentPadding: PaddingValues,
    smbServers: List<SmbServer>?,
    onOpenSmb: (SmbServer) -> Unit,
    onEditSmb: (SmbServer) -> Unit,
    onAddSmb: () -> Unit,
) {
    val pending = entries.orEmpty().filter { it.status != DownloadStatus.Completed }
    // entries は新しいものが先。追加した順（古いものが先）にしてから並べ替える
    val songs = remember(entries, sort) {
        sort.apply(entries.orEmpty().filter { it.status == DownloadStatus.Completed }.map { it.song }.reversed())
    }
    LazyColumn(contentPadding = contentPadding, modifier = Modifier.fillMaxSize()) {
        item { SectionTitle(tr("プレイリスト", "Playlists", "القوائم", "Ludlistoj")) }
        item {
            TwoLineRow(
                title = tr("新しいプレイリスト", "New playlist", "قائمة جديدة", "Nova ludlisto"),
                subtitle = "",
                onClick = onCreatePlaylist,
                titleColor = MaterialTheme.colorScheme.primary,
                artwork = { IconTile(Icons.Default.Add, MaterialTheme.colorScheme.surfaceVariant, tint = MaterialTheme.colorScheme.primary) },
            )
        }
        items(playlists, key = { "lp-${it.id}" }) { p -> LocalPlaylistRow(p, onClick = { onOpenPlaylist(p) }) }

        if (smbServers != null) {
            item { SectionTitle(tr("共有フォルダ", "Shared folders", "المجلدات المشتركة", "Komunaj dosierujoj")) }
            item { SmbServerRows(smbServers, onOpenSmb, onEditSmb, onAddSmb) }
        }

        item { SectionTitle(tr("ダウンロード", "Downloads", "التنزيلات", "Elŝutoj")) }
        if (entries == null) {
            item { LocalMessage(tr("この環境ではダウンロードできません", "Downloads aren't available here", "التنزيلات غير متاحة هنا", "Elŝutoj ne disponeblas ĉi tie")) }
            return@LazyColumn
        }
        if (entries.isEmpty()) {
            item { LocalMessage(tr("ダウンロードした曲がここに表示されます。曲やプレイリストのメニューから「ダウンロード」を選んでください。", "Downloaded songs appear here. Choose \"Download\" from a song or playlist menu.", "تظهر الأغاني المنزّلة هنا. اختر «تنزيل» من قائمة أغنية أو قائمة تشغيل.", "Elŝutitaj kantoj aperas ĉi tie. Elektu „Elŝuti“ en la menuo de kanto aŭ ludlisto.")) }
            return@LazyColumn
        }
        item {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                Text(
                    downloadSummary(entries),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                PlayShuffleButtons(
                    onPlay = { onPlay(songs, 0, false) },
                    onShuffle = { onPlay(songs, 0, true) },
                    enabled = songs.isNotEmpty(),
                    trailing = if (songs.size > 1) ({ SongSortButton(sort, SongSort.downloadOptions, onSortChange) }) else null,
                )
            }
        }
        if (pending.isNotEmpty()) {
            item {
                Text(
                    tr("ダウンロード中（${pending.size}曲）", "Downloading (${pending.size} songs)", "جارٍ التنزيل (الأغاني: ${pending.size})", "Elŝutante (${pending.size} kantojn)"),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 4.dp),
                )
            }
            items(pending, key = { "p-${it.song.videoId}" }) { entry -> PendingDownloadRow(entry, onRetry) }
        }
        itemsIndexed(songs, key = { _, s -> "d-${s.videoId}" }) { index, song ->
            SongRow(song, onClick = { onPlay(songs, index, false) }, isCurrent = song.videoId == currentVideoId)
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
                    DownloadStatus.Queued -> tr("順番を待っています", "Waiting in line", "في الانتظار", "Atendas en vico")
                    DownloadStatus.WaitingForNetwork -> tr("Wi-Fi への接続を待っています", "Waiting for Wi-Fi", "بانتظار Wi-Fi", "Atendas Wi-Fi")
                    DownloadStatus.Downloading -> entry.progress?.let { tr("ダウンロード中 ${(it * 100).toInt()}%", "Downloading ${(it * 100).toInt()}%", "جارٍ التنزيل ${(it * 100).toInt()}%", "Elŝutante ${(it * 100).toInt()}%") } ?: tr("ダウンロード中", "Downloading", "جارٍ التنزيل", "Elŝutante")
                    DownloadStatus.Failed -> tr("失敗しました（タップでやり直す）", "Failed (tap to retry)", "فشل (اضغط لإعادة المحاولة)", "Malsukcesis (tuŝetu por reprovi)")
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

/** ダウンロードし終えた曲の数と大きさ（「12曲・45.6 MB」）。 */
fun downloadSummary(entries: List<DownloadEntry>): String {
    val done = entries.filter { it.status == DownloadStatus.Completed }
    return tr("${done.size}曲・${formatBytes(done.sumOf { it.bytes })}", "${done.size} songs · ${formatBytes(done.sumOf { it.bytes })}", "الأغاني: ${done.size} · ${formatBytes(done.sumOf { it.bytes })}", "${done.size} kantoj · ${formatBytes(done.sumOf { it.bytes })}")
}

// ---------------- プレイリスト / アルバム ----------------

/**
 * プレイリスト・アルバムの画面。
 * - 「再生」「シャッフル」はキューを入れ替える
 * - 曲をタップすると、その曲から最後までをキューに入れる
 * - 自分の YouTube Music のプレイリスト（[CollectionPage.editable]）では、曲の削除と並べ替えができる
 */
@Composable
fun CollectionScreen(
    load: Load<CollectionPage>,
    onRetry: () -> Unit,
    loadMore: suspend (String) -> CollectionChunk,
    currentVideoId: String?,
    onPlaySongs: (songs: List<Song>, startIndex: Int) -> Unit,
    onPlayAll: (shuffle: Boolean) -> Unit,
    contentPadding: PaddingValues,
    /** 曲の並べ替えを出すか（アルバムは曲順に意味があるので出さない）。 */
    sortable: Boolean = true,
    sort: SongSort = SongSort.Default,
    onSortChange: (SongSort) -> Unit = {},
    /** 右上のメニューの「並べ替え」で入る、手で並べ替える状態か。自分のプレイリストを「デフォルト」で表示しているときだけ使える。 */
    reordering: Boolean = false,
    /** 自分のプレイリストから曲を消す（setVideoId を渡す）。画面からはすぐに消す。 */
    onRemoveSong: (song: Song, setVideoId: String) -> Unit = { _, _ -> },
    /** 自分のプレイリストで曲を動かす。[successor] の前へ（null なら最後へ）。 */
    onMoveSong: (setVideoId: String, successor: String?) -> Unit = { _, _ -> },
) {
    when (load) {
        Load.Loading -> Loading()
        is Load.Failed -> ErrorMessage(load.message, onRetry)
        is Load.Ready -> {
            val page = load.value
            // 同じ曲が何回入っていても、行ごとに別のキーを持たせる（キーが重なると一覧が落ちる）
            var rows by remember(page) { mutableStateOf(playlistRows(page.songs, page.setVideoIds)) }
            var continuation by remember(page) { mutableStateOf(page.continuation) }
            var loadingMore by remember(page) { mutableStateOf(false) }
            val songs = remember(rows) { rows.map { it.song } }
            val shownRows = remember(rows, sort) { sort.applyBy(rows) { it.song } }
            val shown = remember(shownRows) { shownRows.map { it.song } }
            // 手で並べ替えられるのは、自分のプレイリストを「デフォルト」で表示していて、全部の曲がそろっているときだけ
            val reorderable = reordering && page.editable && sort == SongSort.Default && continuation == null
            var dragFrom by remember { mutableStateOf<Int?>(null) }
            val listState = rememberLazyListState()
            val reorderState = rememberReorderableLazyListState(listState) { from, to ->
                val fromIndex = rows.indexOfFirst { it.key == from.key }
                val toIndex = rows.indexOfFirst { it.key == to.key }
                if (fromIndex >= 0 && toIndex >= 0) rows = rows.toMutableList().apply { add(toIndex, removeAt(fromIndex)) }
            }
            val nearEnd by remember {
                derivedStateOf {
                    val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                    last >= listState.layoutInfo.totalItemsCount - 5
                }
            }
            // 並べ替えや編集には全部の曲がそろっている必要があるので、そのときは続きを最後まで読み込む
            val currentSort by rememberUpdatedState(sort)
            val currentLoadMore by rememberUpdatedState(loadMore)
            // issue #12: 読み込み中にスクロールして末尾から離れても、読み込みを取り消さない。
            // 条件（末尾の近く・並べ方）が変わるたびに作り直すのではなく、画面を開いているあいだ1つだけ動かし、
            // 「続きが要る」になるたびに1ページずつ読む（読み込み中に変わった分は、読み終わってから見る）
            LaunchedEffect(page) {
                snapshotFlow { continuation.takeIf { nearEnd || currentSort != SongSort.Default || page.editable } }
                    .collect { token ->
                        if (token == null) return@collect
                        loadingMore = true
                        try {
                            runCatchingCancellable { currentLoadMore(token) }
                                .onSuccess { chunk ->
                                    // 続きが前と重なって届いたときは、同じ行（同じ setVideoId）を2回入れない
                                    val known = rows.mapNotNullTo(HashSet()) { it.setVideoId }
                                    val fresh = chunk.songs.indices.filter { i -> chunk.setVideoIds.getOrNull(i)?.let { it !in known } ?: true }
                                    rows = playlistRows(
                                        rows.map { it.song } + fresh.map { chunk.songs[it] },
                                        rows.map { it.setVideoId } + fresh.map { chunk.setVideoIds.getOrNull(it) },
                                    )
                                    // 同じ続きが返ってきたら、そこで終わりにする（同じページを読み続けない）
                                    continuation = chunk.continuation?.takeIf { it != token }
                                }
                                .onFailure { continuation = null }
                        } finally {
                            // 画面を閉じて取り消されたときも、読み込み中のまま残さない
                            loadingMore = false
                        }
                    }
            }

            LazyColumn(state = listState, contentPadding = contentPadding, modifier = Modifier.fillMaxSize()) {
                item(key = "header") {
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
                        PlayShuffleButtons(
                            onPlay = { if (sort == SongSort.Default && !page.editable) onPlayAll(false) else onPlaySongs(shown, 0) },
                            onShuffle = { onPlayAll(true) },
                            enabled = songs.isNotEmpty(),
                            trailing = if (sortable && songs.size > 1 && !reordering) ({ SongSortButton(sort, SongSort.playlistOptions, onSortChange) }) else null,
                        )
                        if (reordering) ReorderHint(loading = continuation != null)
                        ListDownloadProgress(songs, Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                    }
                }
                if (songs.isEmpty()) {
                    item(key = "empty") {
                        Text(
                            tr("再生できる曲がありません", "No playable songs", "لا توجد أغانٍ قابلة للتشغيل", "Neniuj ludeblaj kantoj"),
                            modifier = Modifier.fillMaxWidth().padding(24.dp),
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                itemsIndexed(shownRows, key = { _, r -> r.key }) { index, row ->
                    val song = row.song
                    val setVideoId = row.setVideoId
                    ReorderableItem(reorderState, key = row.key, enabled = reorderable) { isDragging ->
                        Surface(color = if (isDragging) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surface) {
                            SongRow(
                                song,
                                onClick = { onPlaySongs(shown, index) },
                                isCurrent = song.videoId == currentVideoId,
                                onRemoveFromPlaylist = if (page.editable && setVideoId != null) {
                                    {
                                        rows = rows.filterNot { it.key == row.key }
                                        onRemoveSong(song, setVideoId)
                                    }
                                } else null,
                                leading = if (reorderable && setVideoId != null) {
                                    {
                                        DragHandle(
                                            onDragStarted = { dragFrom = rows.indexOfFirst { it.key == row.key } },
                                            onDragStopped = {
                                                val from = dragFrom
                                                val to = rows.indexOfFirst { it.key == row.key }
                                                dragFrom = null
                                                if (from != null && to >= 0 && from != to) {
                                                    val successor = rows.getOrNull(to + 1)?.setVideoId
                                                    onMoveSong(setVideoId, successor)
                                                }
                                            },
                                            modifier = Modifier.padding(end = 8.dp),
                                        )
                                    }
                                } else null,
                            )
                        }
                    }
                }
                if (loadingMore) item(key = "loading") { Loading(Modifier.height(64.dp)) }
            }
        }
    }
}
