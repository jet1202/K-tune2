package com.ktune.shared.ui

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
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.clickable
import androidx.compose.ui.unit.dp
import com.ktune.shared.model.AccountInfo
import com.ktune.shared.model.CollectionPage
import com.ktune.shared.model.HomeSection
import com.ktune.shared.model.MusicItem
import com.ktune.shared.model.Song
import kotlinx.coroutines.launch

/** 読み込み状態。 */
sealed interface Load<out T> {
    data object Loading : Load<Nothing>
    data class Ready<T>(val value: T) : Load<T>
    data class Failed(val message: String) : Load<Nothing>
}

/** [key] が変わるか [retry] を呼ぶと読み込み直す。 */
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
    onItemClick: (MusicItem, List<MusicItem>) -> Unit,
    contentPadding: PaddingValues,
) {
    when (load) {
        Load.Loading -> Loading()
        is Load.Failed -> ErrorMessage(load.message, onRetry)
        is Load.Ready -> LazyColumn(contentPadding = contentPadding, modifier = Modifier.fillMaxSize()) {
            item { ScreenHeader("ホーム") }
            items(load.value) { section ->
                SectionTitle(section.title)
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(section.items) { item -> ItemCard(item, onClick = { onItemClick(item, section.items) }) }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

// ---------------- ライブラリ ----------------

@Composable
fun LibraryScreen(
    isLoggedIn: Boolean,
    account: AccountInfo?,
    load: Load<List<MusicItem.CollectionItem>>,
    onRetry: () -> Unit,
    onLogin: () -> Unit,
    onLogout: () -> Unit,
    onOpen: (MusicItem.CollectionItem) -> Unit,
    contentPadding: PaddingValues,
) {
    if (!isLoggedIn) {
        Column(
            Modifier.fillMaxSize().padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("ライブラリ", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text(
                "YouTube Music にログインすると、プレイリストや高く評価した曲を表示できます。",
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))
            Button(onClick = onLogin) { Text("ログイン") }
        }
        return
    }
    LazyColumn(contentPadding = contentPadding, modifier = Modifier.fillMaxSize()) {
        item {
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 16.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Artwork(account?.photoUrl, 40.dp, shape = CircleShape)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(account?.name ?: "ライブラリ", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    account?.email?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                IconButton(onClick = onLogout) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "ログアウト")
                }
            }
        }
        when (load) {
            Load.Loading -> item { Loading(Modifier.height(240.dp)) }
            is Load.Failed -> item { ErrorMessage(load.message, onRetry, Modifier.height(240.dp)) }
            is Load.Ready -> {
                item { SectionTitle("プレイリスト") }
                items(load.value) { playlist ->
                    ListItem(
                        headlineContent = { Text(playlist.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        supportingContent = { Text(playlist.subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        leadingContent = { Artwork(playlist.thumbnailUrl, 56.dp) },
                        modifier = Modifier.clickable { onOpen(playlist) },
                    )
                }
            }
        }
    }
}

// ---------------- プレイリスト / アルバム ----------------

@Composable
fun CollectionScreen(
    load: Load<CollectionPage>,
    onRetry: () -> Unit,
    loadMore: suspend (String) -> Pair<List<Song>, String?>,
    currentVideoId: String?,
    onPlay: (songs: List<Song>, index: Int, shuffle: Boolean) -> Unit,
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
            val scope = rememberCoroutineScope()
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
                        Text(
                            page.title,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                        )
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
                    SongRow(song, onClick = { onPlay(songs, index, false) }, isCurrent = song.videoId == currentVideoId)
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
