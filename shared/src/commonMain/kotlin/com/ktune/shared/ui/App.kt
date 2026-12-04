package com.ktune.shared.ui

import com.ktune.shared.session.AccountStore
import com.ktune.shared.session.SavedAccount

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.ManageAccounts
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ktune.shared.model.CollectionKind
import com.ktune.shared.model.CollectionPage
import com.ktune.shared.model.MusicItem
import com.ktune.shared.model.Song
import com.ktune.shared.player.PlayerController
import com.ktune.shared.player.PlaybackDetails
import com.ktune.shared.download.Downloads
import com.ktune.shared.download.DownloadStatus
import kotlinx.coroutines.flow.StateFlow
import com.ktune.shared.storage.PinStore
import com.ktune.shared.storage.LocalPlaylistStore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import com.ktune.shared.settings.AppSettings
import com.ktune.shared.network.NetworkShares
import com.ktune.shared.network.SmbServer
import com.ktune.shared.network.SmbSongs
import com.ktune.shared.model.CommentPage
import com.ktune.shared.settings.EqualizerInfo
import com.ktune.shared.youtube.YouTubeMusic
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.launch

private enum class Tab(val label: String, val icon: ImageVector) {
    Home("ホーム", Icons.Default.Home),
    Search("検索", Icons.Default.Search),
    Library("ライブラリ", Icons.Default.LibraryMusic),
}

/** タブの上に重ねて開く画面。 */
private sealed interface Route {
    data class Collection(val item: MusicItem.CollectionItem) : Route
    data object Account : Route
    data object Settings : Route
    data object Equalizer : Route
    data object LyricsSources : Route
    data object SongSources : Route
    data object Licenses : Route
    data class LocalPlaylist(val id: String) : Route
    data class SmbFolder(val serverId: String, val path: String) : Route
}


/** プラットフォームごとの機能。無いものは null。 */
class PlatformFeatures(
    val appVersion: String = "",
    /** 再生デバイス（スピーカー・Bluetoothなど）を選ぶ画面を開く。 */
    val openOutputSwitcher: (() -> Unit)? = null,
    /** 端末のイコライザー。無ければ null。 */
    val equalizer: EqualizerInfo? = null,
    /** 再生中の曲の音声の情報（音質・正規化の量など）。 */
    val playbackDetails: StateFlow<PlaybackDetails?>? = null,
    /** 曲のダウンロード。対応していない環境では null。 */
    val downloads: Downloads? = null,
    /** 共有フォルダ（SMB）への接続。対応していない環境では null。 */
    val networkShares: NetworkShares? = null,
)

/**
 * アプリのルート画面。Android・PCで共通。
 * ログイン画面と再生の仕組みだけはプラットフォーム側から受け取る。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KtuneApp(
    youTube: YouTubeMusic,
    player: PlayerController,
    pinStore: PinStore,
    settings: AppSettings,
    playlistStore: LocalPlaylistStore,
    accountStore: AccountStore,
    onLoginClick: () -> Unit,
    platform: PlatformFeatures = PlatformFeatures(),
) {
    val themeSettings by settings.state.collectAsState()
    KtuneTheme(themeSettings) {
        val session by youTube.session.collectAsState()
        val playerState by player.state.collectAsState()
        val pins by pinStore.pins.collectAsState()
        val localPlaylists by playlistStore.playlists.collectAsState()
        // プレイリストに追加しようとしている曲（ダイアログを出す）
        var addingToPlaylist by remember { mutableStateOf<List<Song>?>(null) }
        var creatingPlaylist by remember { mutableStateOf(false) }
        val smbServers = platform.networkShares?.servers?.collectAsState()?.value
        var editingSmb by remember { mutableStateOf<SmbServer?>(null) }
        var addingSmb by remember { mutableStateOf(false) }
        var renamingPlaylist by remember { mutableStateOf<String?>(null) }
        var deletingPlaylist by remember { mutableStateOf<String?>(null) }
        val appSettings by settings.state.collectAsState()
        val downloadEntries = platform.downloads?.entries?.collectAsState()?.value
        val downloadStates = remember(downloadEntries) { downloadEntries?.associateBy { it.song.videoId } }
        val scope = rememberCoroutineScope()
        val snackbar = remember { SnackbarHostState() }

        var tab by remember { mutableStateOf(Tab.Home) }
        val stack = remember { mutableStateListOf<Route>() }
        var nowPlayingOpen by remember { mutableStateOf(false) }
        var infoSong by remember { mutableStateOf<Song?>(null) }

        val (home, retryHome) = rememberLoad(session) { youTube.home() }
        val (library, retryLibrary) = rememberLoad(session) { if (session != null) youTube.libraryPlaylists() else emptyList() }
        val (account, _) = rememberLoad(session) { youTube.account() }
        val savedAccounts by accountStore.accounts.collectAsState()
        val activeAccountId by accountStore.activeId.collectAsState()
        // 名前やアイコンを取得できたら、アカウントの一覧に保存しておく
        LaunchedEffect(account, activeAccountId) {
            val info = (account as? Load.Ready)?.value ?: return@LaunchedEffect
            activeAccountId?.let { accountStore.updateInfo(it, info) }
        }

        // プレイリストの全曲（まだ読み込んでいない続きも含む）。何度も取りに行かないよう覚えておく
        val fullLists = remember { mutableStateMapOf<String, Deferred<List<Song>>>() }
        fun fullSongs(browseId: String, page: CollectionPage): Deferred<List<Song>> =
            fullLists.getOrPut(browseId) {
                scope.async {
                    (page.songs + runCatching { youTube.collectionRest(page.continuation) }.getOrDefault(emptyList()))
                        .distinctBy { it.videoId }
                }
            }

        fun toast(message: String) {
            scope.launch { snackbar.currentSnackbarData?.dismiss(); snackbar.showSnackbar(message) }
        }

        fun switchAccount(id: String) {
            if (id == activeAccountId) return
            val target = accountStore.switchTo(id) ?: return
            youTube.applySession(target.session)
            stack.clear()
            toast("${target.info?.name ?: "アカウント"} に切り替えました")
        }

        fun removeAccount(id: String) {
            val wasActive = id == activeAccountId
            val next = accountStore.remove(id)
            if (wasActive) {
                youTube.applySession(next?.session)
                stack.clear()
            }
            toast(if (wasActive && next != null) "ログアウトし、${next.info?.name ?: "別のアカウント"} に切り替えました" else "ログアウトしました")
        }

        val songActions = remember(player) {
            object : SongActions {
                override fun playNext(songs: List<Song>) {
                    player.playNext(songs); toast("次に再生します")
                }

                override fun addToQueue(songs: List<Song>) {
                    player.addToQueue(songs); toast("再生キューに追加しました")
                }

                override fun showInfo(song: Song) {
                    infoSong = song
                }

                override fun download(songs: List<Song>) {
                    val downloads = platform.downloads ?: return
                    downloads.download(songs)
                    val wifiOnly = settings.state.value.downloadWifiOnly
                    toast(
                        (if (songs.size == 1) "ダウンロードを開始しました" else "${songs.size}曲のダウンロードを開始しました") +
                            if (wifiOnly) "（Wi-Fi のときだけ）" else "",
                    )
                }

                override fun addToPlaylist(songs: List<Song>) {
                    if (songs.isNotEmpty()) addingToPlaylist = songs
                }

                override fun removeDownload(song: Song) {
                    platform.downloads?.remove(listOf(song.videoId))
                    toast("ダウンロードを削除しました")
                }
            }
        }

        /** 曲一覧から1曲選んだとき：その曲から一覧の最後までをキューに入れる。 */
        fun playFromList(songs: List<Song>, index: Int) {
            player.playQueue(songs.drop(index), 0)
        }

        fun openItem(item: MusicItem, siblings: List<MusicItem> = emptyList()) {
            when (item) {
                is MusicItem.SongItem -> {
                    val songs = siblings.filterIsInstance<MusicItem.SongItem>().map { it.song }
                    val index = songs.indexOfFirst { it.videoId == item.song.videoId }
                    if (index >= 0) playFromList(songs, index) else player.playQueue(listOf(item.song))
                }
                is MusicItem.CollectionItem -> stack += Route.Collection(item)
            }
        }

        PlatformBackHandler(enabled = nowPlayingOpen || stack.isNotEmpty()) {
            if (nowPlayingOpen) nowPlayingOpen = false else stack.removeLastOrNull()
        }

        CompositionLocalProvider(LocalSongActions provides songActions, LocalDownloadStates provides downloadStates) {
            Box(Modifier.fillMaxSize()) {
                val route = stack.lastOrNull()
                // 開いているプレイリストの読み込み結果（上部バーのメニューでも使う）
                val collectionRoute = route as? Route.Collection
                val (page, retryPage) = rememberLoad(collectionRoute?.item?.browseId, session) {
                    collectionRoute?.let { youTube.collection(it.item.browseId) }
                }

                fun withFullSongs(action: (List<Song>) -> Unit) {
                    val r = collectionRoute ?: return
                    val p = (page as? Load.Ready)?.value ?: return
                    scope.launch {
                        val deferred = fullSongs(r.item.browseId, p)
                        if (!deferred.isCompleted) toast("曲を読み込んでいます…")
                        action(deferred.await())
                    }
                }

                Scaffold(
                    snackbarHost = { SnackbarHost(snackbar) },
                    topBar = {
                        if (route != null) {
                            TopAppBar(
                                title = {
                                    Text(
                                        when (route) {
                                            is Route.Collection -> route.item.title
                                            Route.Account -> "アカウントの管理"
                                            Route.Settings -> "設定"
                                            Route.Equalizer -> "イコライザー・バランス"
                                            Route.LyricsSources -> "歌詞の取得元"
                                            Route.SongSources -> "曲の取得元"
                                            Route.Licenses -> "オープンソースライセンス"
                                            is Route.LocalPlaylist -> playlistStore.get(route.id)?.name.orEmpty()
                                            is Route.SmbFolder -> route.path.substringAfterLast('/').ifBlank {
                                                smbServers?.firstOrNull { it.id == route.serverId }?.name.orEmpty()
                                            }
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                navigationIcon = {
                                    IconButton(onClick = { stack.removeLastOrNull() }) {
                                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "戻る")
                                    }
                                },
                                actions = {
                                    if (route is Route.Collection && route.item.kind != CollectionKind.Artist) {
                                        val pinned = pins.any { it.browseId == route.item.browseId }
                                        IconButton(onClick = {
                                            val p = (page as? Load.Ready)?.value
                                            pinStore.toggle(
                                                route.item.copy(
                                                    thumbnailUrl = route.item.thumbnailUrl ?: p?.thumbnailUrl,
                                                    subtitle = route.item.subtitle.ifBlank { p?.subtitle.orEmpty() },
                                                ),
                                            )
                                            toast(if (pinned) "ピン止めを外しました" else "ライブラリにピン止めしました")
                                        }) {
                                            Icon(
                                                if (pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                                                contentDescription = "ピン止め",
                                                tint = if (pinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                            )
                                        }
                                        CollectionMenuButton(
                                            onPlayNext = { withFullSongs { songActions.playNext(it) } },
                                            onAddToQueue = { withFullSongs { songActions.addToQueue(it) } },
                                            onAddToQueueShuffled = { withFullSongs { songActions.addToQueue(it.shuffled()) } },
                                            onDownloadAll = platform.downloads?.let { { withFullSongs { songActions.download(it) } } },
                                            onAddToPlaylist = { withFullSongs { songActions.addToPlaylist(it) } },
                                        )
                                    }
                                    if (route is Route.LocalPlaylist) {
                                        val songs = localPlaylists.firstOrNull { it.id == route.id }?.songs.orEmpty()
                                        LocalPlaylistMenuButton(
                                            hasSongs = songs.isNotEmpty(),
                                            onPlayNext = { songActions.playNext(songs) },
                                            onAddToQueue = { songActions.addToQueue(songs) },
                                            onDownloadAll = platform.downloads?.let { { songActions.download(songs) } },
                                            onRename = { renamingPlaylist = route.id },
                                            onDelete = { deletingPlaylist = route.id },
                                        )
                                    }
                                },
                            )
                        }
                    },
                    bottomBar = {
                        Column {
                            playerState.error?.let { ErrorBanner(it, onDismiss = player::clearError) }
                            MiniPlayer(playerState, player, onExpand = { nowPlayingOpen = true })
                            BottomBar(tab) { tab = it; stack.clear() }
                        }
                    },
                ) { padding ->
                    val content = Modifier.padding(top = padding.calculateTopPadding())
                    val listPadding = PaddingValues(bottom = padding.calculateBottomPadding())
                    Box(content) {
                        when (route) {
                            is Route.Collection -> CollectionScreen(
                                load = page.mapReady { it ?: CollectionPage("", "", null, emptyList(), null) },
                                onRetry = retryPage,
                                loadMore = youTube::collectionMore,
                                currentVideoId = playerState.current?.videoId,
                                onPlaySongs = { songs, index ->
                                    playFromList(songs, index)
                                    // 画面にまだ出ていない続きの曲も、裏で取得してキューの後ろに足す
                                    val p = (page as? Load.Ready)?.value ?: return@CollectionScreen
                                    if (p.continuation != null) {
                                        scope.launch {
                                            val all = fullSongs(route.item.browseId, p).await()
                                            val queued = songs.mapTo(HashSet()) { it.videoId }
                                            player.addToQueue(all.filterNot { it.videoId in queued })
                                        }
                                    }
                                },
                                onPlayAll = { shuffle -> withFullSongs { player.playQueue(it, 0, shuffle) } },
                                contentPadding = listPadding,
                            )
                            is Route.LocalPlaylist -> {
                                val playlist = localPlaylists.firstOrNull { it.id == route.id }
                                if (playlist == null) {
                                    LaunchedEffect(Unit) { stack.removeLastOrNull() }
                                } else {
                                    LocalPlaylistScreen(
                                        playlist = playlist,
                                        currentVideoId = playerState.current?.videoId,
                                        onPlay = { songs, index, shuffle ->
                                            if (shuffle) player.playQueue(songs, 0, shuffle = true) else playFromList(songs, index)
                                        },
                                        onMove = { from, to -> playlistStore.move(playlist.id, from, to) },
                                        onRemove = { index ->
                                            playlistStore.removeAt(playlist.id, index)
                                            toast("プレイリストから削除しました")
                                        },
                                        contentPadding = listPadding,
                                    )
                                }
                            }
                            Route.Account -> AccountScreen(
                                accounts = savedAccounts,
                                activeId = activeAccountId,
                                onSwitch = ::switchAccount,
                                onAddAccount = onLoginClick,
                                onLogout = ::removeAccount,
                                contentPadding = listPadding,
                            )
                            Route.Settings -> SettingsScreen(
                                settings = appSettings,
                                onChange = settings::update,
                                equalizerAvailable = platform.equalizer != null,
                                onOpenEqualizer = { stack += Route.Equalizer },
                                onOpenLyricsSources = { stack += Route.LyricsSources },
                                onOpenSongSources = { stack += Route.SongSources },
                                onOpenLicenses = { stack += Route.Licenses },
                                appVersion = platform.appVersion,
                                contentPadding = listPadding,
                                downloadSummary = downloadEntries?.let { list ->
                                    val done = list.filter { it.status == DownloadStatus.Completed }
                                    "${done.size}曲・${formatBytes(done.sumOf { it.bytes })}"
                                },
                                onDeleteAllDownloads = platform.downloads?.let { d -> { d.removeAll(); toast("ダウンロードした曲をすべて削除しました") } },
                            )
                            is Route.SmbFolder -> {
                                val server = smbServers?.firstOrNull { it.id == route.serverId }
                                val shares = platform.networkShares
                                if (server != null && shares != null) {
                                    SmbFolderScreen(
                                        server = server,
                                        path = route.path,
                                        shares = shares,
                                        currentVideoId = playerState.current?.videoId,
                                        onOpenFolder = { stack += Route.SmbFolder(server.id, it) },
                                        onPlay = { songs, index, shuffle ->
                                            if (shuffle) player.playQueue(songs, 0, shuffle = true) else playFromList(songs, index)
                                        },
                                        contentPadding = listPadding,
                                    )
                                }
                            }
                            Route.Licenses -> LicensesScreen(contentPadding = listPadding)
                            Route.LyricsSources -> LyricsSourcesScreen(
                                settings = appSettings,
                                onChange = settings::update,
                                contentPadding = listPadding,
                            )
                            Route.SongSources -> SongSourcesScreen(
                                settings = appSettings,
                                onChange = settings::update,
                                contentPadding = listPadding,
                            )
                            Route.Equalizer -> EqualizerScreen(
                                settings = appSettings,
                                onChange = settings::update,
                                info = platform.equalizer,
                                contentPadding = listPadding,
                            )
                            null -> when (tab) {
                                Tab.Home -> HomeScreen(
                                    load = home,
                                    onRetry = retryHome,
                                    onItemClick = { item ->
                                        val section = (home as? Load.Ready)?.value?.firstOrNull { item in it.items }
                                        openItem(item, section?.items.orEmpty())
                                    },
                                    accountButton = {
                                        AccountMenu(
                                            account = (account as? Load.Ready)?.value,
                                            otherAccounts = savedAccounts.filter { it.id != activeAccountId },
                                            onSwitch = ::switchAccount,
                                            onAddAccount = onLoginClick,
                                            onManage = { stack += Route.Account },
                                            onSettings = { stack += Route.Settings },
                                        )
                                    },
                                    contentPadding = listPadding,
                                )
                                Tab.Search -> SearchScreen(
                                    youTube = youTube,
                                    currentVideoId = playerState.current?.videoId,
                                    onPlaySong = { item, sectionSongs -> openItem(item, sectionSongs) },
                                    onOpen = { openItem(it) },
                                    contentPadding = listPadding,
                                )
                                Tab.Library -> LibraryScreen(
                                    isLoggedIn = session != null,
                                    pins = pins,
                                    load = library,
                                    onRetry = retryLibrary,
                                    onLogin = onLoginClick,
                                    onOpen = { openItem(it) },
                                    contentPadding = listPadding,
                                    downloads = downloadEntries,
                                    currentVideoId = playerState.current?.videoId,
                                    onPlayDownloads = { songs, index, shuffle ->
                                        if (shuffle) player.playQueue(songs, 0, shuffle = true) else playFromList(songs, index)
                                    },
                                    onRetryDownload = { songActions.download(listOf(it)) },
                                    localPlaylists = localPlaylists,
                                    onOpenLocalPlaylist = { stack += Route.LocalPlaylist(it.id) },
                                    onCreatePlaylist = { creatingPlaylist = true },
                                    smbServers = smbServers,
                                    onOpenSmb = { stack += Route.SmbFolder(it.id, it.path) },
                                    onEditSmb = { editingSmb = it },
                                    onAddSmb = { addingSmb = true },
                                )
                            }
                        }
                    }
                }

                AnimatedVisibility(
                    visible = nowPlayingOpen && playerState.current != null,
                    enter = slideInVertically { it },
                    exit = slideOutVertically { it },
                ) {
                    NowPlayingScreen(
                        state = playerState,
                        controller = player,
                        onCollapse = { nowPlayingOpen = false },
                        onOutputDevice = platform.openOutputSwitcher,
                        onMessage = ::toast,
                        settings = appSettings,
                        details = platform.playbackDetails,
                        equalizer = platform.equalizer,
                        loadLyrics = youTube::lyrics,
                        // 共有フォルダの曲にはコメントがない
                        loadComments = { id -> if (SmbSongs.isSmb(id)) CommentPage(emptyList(), null) else youTube.comments(id) },
                        loadMoreComments = youTube::moreComments,
                    )
                }

                infoSong?.let { SongInfoDialog(it, onDismiss = { infoSong = null }) }
                addingToPlaylist?.let { songs ->
                    AddToPlaylistDialog(
                        songCount = songs.size,
                        playlists = localPlaylists,
                        onAdd = { p ->
                            val added = playlistStore.addSongs(p.id, songs)
                            addingToPlaylist = null
                            toast(
                                when {
                                    added == 0 -> "「${p.name}」にはすでに入っています"
                                    songs.size == 1 -> "「${p.name}」に追加しました"
                                    else -> "「${p.name}」に${added}曲を追加しました"
                                },
                            )
                        },
                        onCreate = { name ->
                            playlistStore.create(name, songs)
                            addingToPlaylist = null
                            toast("プレイリスト「$name」を作成しました")
                        },
                        onDismiss = { addingToPlaylist = null },
                    )
                }
                val shares = platform.networkShares
                if (shares != null && (addingSmb || editingSmb != null)) {
                    SmbServerDialog(
                        initial = editingSmb,
                        shares = shares,
                        onDismiss = { addingSmb = false; editingSmb = null },
                        onSaved = { server ->
                            val isNew = addingSmb
                            addingSmb = false
                            editingSmb = null
                            if (isNew) stack += Route.SmbFolder(server.id, server.path)
                            toast(if (isNew) "「${server.name}」を追加しました" else "保存しました")
                        },
                        onDeleted = { server ->
                            editingSmb = null
                            stack.removeAll { it is Route.SmbFolder && it.serverId == server.id }
                            toast("「${server.name}」を削除しました")
                        },
                    )
                }

                if (creatingPlaylist) {
                    PlaylistNameDialog(
                        title = "新しいプレイリスト",
                        confirmLabel = "作成",
                        onConfirm = { name ->
                            creatingPlaylist = false
                            val id = playlistStore.create(name)
                            stack += Route.LocalPlaylist(id)
                        },
                        onDismiss = { creatingPlaylist = false },
                    )
                }
                renamingPlaylist?.let { id ->
                    PlaylistNameDialog(
                        title = "名前を変更",
                        confirmLabel = "変更",
                        initial = playlistStore.get(id)?.name.orEmpty(),
                        onConfirm = { name -> playlistStore.rename(id, name); renamingPlaylist = null },
                        onDismiss = { renamingPlaylist = null },
                    )
                }
                deletingPlaylist?.let { id ->
                    val name = playlistStore.get(id)?.name.orEmpty()
                    AlertDialog(
                        onDismissRequest = { deletingPlaylist = null },
                        title = { Text("「$name」を削除しますか？") },
                        text = { Text("プレイリストを削除しても、ダウンロードした曲は消えません。") },
                        confirmButton = {
                            TextButton(onClick = {
                                deletingPlaylist = null
                                if ((stack.lastOrNull() as? Route.LocalPlaylist)?.id == id) stack.removeLastOrNull()
                                playlistStore.delete(id)
                                toast("プレイリストを削除しました")
                            }) { Text("削除") }
                        },
                        dismissButton = { TextButton(onClick = { deletingPlaylist = null }) { Text("キャンセル") } },
                    )
                }
            }
        }
    }
}

private fun <T, R> Load<T>.mapReady(transform: (T) -> R): Load<R> = when (this) {
    Load.Loading -> Load.Loading
    is Load.Failed -> this
    is Load.Ready -> Load.Ready(transform(value))
}

/** 下部メニュー。標準の NavigationBar より低く、文字も小さくしている。 */
@Composable
private fun BottomBar(selected: Tab, onSelect: (Tab) -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(Modifier.fillMaxWidth().navigationBarsPadding().height(56.dp)) {
            Tab.entries.forEach { t ->
                val active = t == selected
                val color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                Column(
                    Modifier.weight(1f).fillMaxHeight().clickable { onSelect(t) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                ) {
                    Icon(t.icon, contentDescription = null, tint = color, modifier = Modifier.size(22.dp))
                    Text(t.label, color = color, fontSize = 10.sp, lineHeight = 12.sp)
                }
            }
        }
    }
}

/** ホーム右上のアカウントボタンと、そのメニュー。 */
@Composable
private fun AccountMenu(
    account: com.ktune.shared.model.AccountInfo?,
    otherAccounts: List<SavedAccount>,
    onSwitch: (String) -> Unit,
    onAddAccount: () -> Unit,
    onManage: () -> Unit,
    onSettings: () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        AccountButton(account, onClick = { open = true })
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            // ほかのアカウントへの切り替え
            otherAccounts.forEach { other ->
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(other.info?.name ?: "アカウント", maxLines = 1)
                            other.info?.email?.let {
                                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            }
                        }
                    },
                    leadingIcon = { AccountAvatar(other.info, 28.dp) },
                    onClick = { open = false; onSwitch(other.id) },
                )
            }
            if (otherAccounts.isNotEmpty()) HorizontalDivider()
            DropdownMenuItem(
                text = { Text("アカウントを追加") },
                leadingIcon = { Icon(Icons.Default.PersonAdd, null) },
                onClick = { open = false; onAddAccount() },
            )
            DropdownMenuItem(
                text = { Text("アカウントの管理") },
                leadingIcon = { Icon(Icons.Default.ManageAccounts, null) },
                onClick = { open = false; onManage() },
            )
            DropdownMenuItem(
                text = { Text("設定") },
                leadingIcon = { Icon(Icons.Default.Settings, null) },
                onClick = { open = false; onSettings() },
            )
        }
    }
}
