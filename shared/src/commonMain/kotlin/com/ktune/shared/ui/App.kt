package com.ktune.shared.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import com.ktune.shared.model.MusicItem
import com.ktune.shared.model.Song
import com.ktune.shared.player.PlayerController
import com.ktune.shared.youtube.YouTubeMusic
import kotlinx.coroutines.launch

private sealed interface Tab {
    data object Home : Tab
    data object Library : Tab
}

private data class CollectionRoute(val browseId: String, val title: String)

val KtuneDarkColors: ColorScheme = darkColorScheme(
    primary = Color(0xFFFF5C7A),
    onPrimary = Color(0xFF1A0008),
    primaryContainer = Color(0xFF5C1426),
    secondaryContainer = Color(0xFF3A2A2E),
    background = Color(0xFF0E0E10),
    surface = Color(0xFF0E0E10),
    surfaceVariant = Color(0xFF26262B),
    surfaceContainer = Color(0xFF18181B),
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
    onLoginClick: () -> Unit,
    onLogout: () -> Unit,
    colorScheme: ColorScheme = KtuneDarkColors,
) {
    MaterialTheme(colorScheme = colorScheme) {
        val session by youTube.session.collectAsState()
        val playerState by player.state.collectAsState()
        val scope = rememberCoroutineScope()

        var tab by remember { mutableStateOf<Tab>(Tab.Home) }
        val stack = remember { mutableStateListOf<CollectionRoute>() }
        var nowPlayingOpen by remember { mutableStateOf(false) }

        val (home, retryHome) = rememberLoad(session) { youTube.home() }
        val (library, retryLibrary) = rememberLoad(session) { if (session != null) youTube.libraryPlaylists() else emptyList() }
        val (account, _) = rememberLoad(session) { youTube.account() }

        fun playSongWithRadio(song: Song) {
            player.playQueue(listOf(song), 0)
            scope.launch {
                runCatching { youTube.radio(song.videoId) }.onSuccess { radio ->
                    player.addToQueue(radio.filterNot { it.videoId == song.videoId })
                }
            }
        }

        fun openItem(item: MusicItem) {
            when (item) {
                is MusicItem.SongItem -> playSongWithRadio(item.song)
                is MusicItem.CollectionItem -> stack += CollectionRoute(item.browseId, item.title)
            }
        }

        PlatformBackHandler(enabled = nowPlayingOpen || stack.isNotEmpty()) {
            if (nowPlayingOpen) nowPlayingOpen = false else stack.removeLastOrNull()
        }

        Box(Modifier.fillMaxSize()) {
            Scaffold(
                topBar = {
                    stack.lastOrNull()?.let { route ->
                        TopAppBar(
                            title = { Text(route.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            navigationIcon = {
                                IconButton(onClick = { stack.removeLastOrNull() }) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "戻る")
                                }
                            },
                        )
                    }
                },
                bottomBar = {
                    Column {
                        playerState.error?.let { ErrorBanner(it, onDismiss = player::clearError) }
                        MiniPlayer(playerState, player, onExpand = { nowPlayingOpen = true })
                        NavigationBar {
                            NavigationBarItem(
                                selected = tab == Tab.Home,
                                onClick = { tab = Tab.Home; stack.clear() },
                                icon = { Icon(Icons.Default.Home, contentDescription = null) },
                                label = { Text("ホーム") },
                            )
                            NavigationBarItem(
                                selected = tab == Tab.Library,
                                onClick = { tab = Tab.Library; stack.clear() },
                                icon = { Icon(Icons.Default.LibraryMusic, contentDescription = null) },
                                label = { Text("ライブラリ") },
                            )
                        }
                    }
                },
            ) { padding ->
                val content = Modifier.padding(top = padding.calculateTopPadding())
                val listPadding = PaddingValues(bottom = padding.calculateBottomPadding())
                Box(content) {
                    val route = stack.lastOrNull()
                    when {
                        route != null -> {
                            val (page, retryPage) = rememberLoad(route, session) { youTube.collection(route.browseId) }
                            CollectionScreen(
                                load = page,
                                onRetry = retryPage,
                                loadMore = youTube::collectionMore,
                                currentVideoId = playerState.current?.videoId,
                                onPlay = { songs, index, shuffle -> player.playQueue(songs, index, shuffle) },
                                contentPadding = listPadding,
                            )
                        }
                        tab == Tab.Home -> HomeScreen(
                            load = home,
                            onRetry = retryHome,
                            onItemClick = { item, _ -> openItem(item) },
                            contentPadding = listPadding,
                        )
                        else -> LibraryScreen(
                            isLoggedIn = session != null,
                            account = (account as? Load.Ready)?.value,
                            load = library,
                            onRetry = retryLibrary,
                            onLogin = onLoginClick,
                            onLogout = onLogout,
                            onOpen = { openItem(it) },
                            contentPadding = listPadding,
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = nowPlayingOpen && playerState.current != null,
                enter = slideInVertically { it },
                exit = slideOutVertically { it },
            ) {
                NowPlayingScreen(playerState, player, onCollapse = { nowPlayingOpen = false })
            }
        }
    }
}
