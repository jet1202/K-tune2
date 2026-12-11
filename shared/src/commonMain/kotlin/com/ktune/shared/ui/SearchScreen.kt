package com.ktune.shared.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ktune.shared.i18n.tr
import com.ktune.shared.model.CollectionKind
import com.ktune.shared.model.HomeSection
import com.ktune.shared.model.MusicItem
import com.ktune.shared.storage.SearchHistoryStore
import com.ktune.shared.util.runCatchingCancellable
import com.ktune.shared.youtube.YouTubeMusic
import kotlinx.coroutines.delay

/**
 * 検索画面の状態。検索結果から曲・プレイリストなどを開いて戻ってきても、
 * 同じ言葉・結果・スクロール位置を出すため、画面の外で持つ。
 */
class SearchState {
    var input by mutableStateOf("")
    var submitted by mutableStateOf("")
    internal var results by mutableStateOf<Load<List<HomeSection>>>(Load.Loading)
    /** [results] がどの言葉・何回目の読み込みのものか。同じなら読み込み直さない。 */
    internal var loadedKey: Pair<String, Int>? = null
    internal var attempt by mutableIntStateOf(0)
    internal var listState = LazyListState()
}

/** YouTube Music 内の曲・アルバム・プレイリスト・アーティストを検索する画面。 */
@Composable
fun SearchScreen(
    youTube: YouTubeMusic,
    currentVideoId: String?,
    onPlaySong: (MusicItem.SongItem, sectionSongs: List<MusicItem.SongItem>) -> Unit,
    onOpen: (MusicItem.CollectionItem) -> Unit,
    contentPadding: PaddingValues,
    state: SearchState = remember { SearchState() },
    history: List<String> = emptyList(),
    onAddHistory: (String) -> Unit = {},
    onRemoveHistory: (String) -> Unit = {},
    onClearHistory: () -> Unit = {},
) {
    var suggestions by remember { mutableStateOf<List<String>>(emptyList()) }
    val focus = LocalFocusManager.current
    val input = state.input
    val submitted = state.submitted

    // 入力中は候補を出す（入力が止まってから0.3秒後に取得）
    LaunchedEffect(input) {
        if (input == state.submitted || input.isBlank()) {
            suggestions = emptyList()
            return@LaunchedEffect
        }
        delay(300)
        suggestions = runCatchingCancellable { youTube.searchSuggestions(input) }.getOrDefault(emptyList())
    }

    // 検索結果。開いて戻ってきたときは、読み込み済みの結果をそのまま出す
    LaunchedEffect(submitted, state.attempt) {
        if (submitted.isBlank()) return@LaunchedEffect
        val key = submitted to state.attempt
        if (state.loadedKey == key && state.results !is Load.Loading) return@LaunchedEffect
        if (state.loadedKey?.first != submitted) state.listState = LazyListState()
        state.loadedKey = key
        state.results = Load.Loading
        state.results = runCatchingCancellable { youTube.search(submitted) }
            .fold({ Load.Ready(it) }, { Load.Failed(it.message ?: it.toString()) })
    }

    fun submit(query: String) {
        val q = query.trim()
        if (q.isBlank()) return
        state.input = q
        if (q == state.submitted && state.results is Load.Failed) state.attempt++
        state.submitted = q
        suggestions = emptyList()
        onAddHistory(q)
        focus.clearFocus()
    }

    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = input,
            onValueChange = { state.input = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            placeholder = { Text(tr("曲、アーティスト、アルバムを検索", "Search songs, artists, albums", "ابحث عن أغانٍ وفنانين وألبومات", "Serĉi kantojn, artistojn, albumojn")) },
            leadingIcon = { Icon(Icons.Default.Search, null) },
            trailingIcon = {
                if (input.isNotEmpty()) {
                    IconButton(onClick = { state.input = ""; state.submitted = ""; suggestions = emptyList() }) {
                        Icon(Icons.Default.Clear, contentDescription = tr("消去", "Clear", "مسح", "Viŝi"))
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(28.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { submit(input) }),
        )

        // 何も入れていないときは、最近の検索を出す
        if (input.isBlank()) {
            if (history.isNotEmpty()) {
                LazyColumn(contentPadding = contentPadding, modifier = Modifier.fillMaxSize()) {
                    item {
                        Row(
                            Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                tr("最近の検索", "Recent searches", "عمليات البحث الأخيرة", "Lastaj serĉoj"),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = onClearHistory) {
                                Text(tr("すべて消去", "Clear all", "مسح الكل", "Viŝi ĉiujn"))
                            }
                        }
                    }
                    items(history, key = { it }) { q ->
                        QueryRow(q, isHistory = true, onClick = { submit(q) }, onRemove = { onRemoveHistory(q) })
                    }
                }
            }
            return@Column
        }

        // 入力中は、合う履歴（最大3件）と候補を出す
        if (input != submitted) {
            val pastMatches = SearchHistoryStore.matching(history, input).take(3)
            // 候補に同じ言葉が2回来ることがある（一覧のキーが重なると落ちる）
            val others = suggestions.distinct().filterNot { s -> pastMatches.any { it.equals(s, ignoreCase = true) } }
            if (pastMatches.isNotEmpty() || others.isNotEmpty()) {
                LazyColumn(contentPadding = contentPadding) {
                    items(pastMatches, key = { "h:$it" }) { q ->
                        QueryRow(q, isHistory = true, onClick = { submit(q) }, onRemove = { onRemoveHistory(q) })
                    }
                    items(others, key = { "s:$it" }) { s -> QueryRow(s, isHistory = false, onClick = { submit(s) }) }
                }
                return@Column
            }
        }

        if (submitted.isBlank()) return@Column
        when (val r = state.results) {
            Load.Loading -> Loading()
            is Load.Failed -> ErrorMessage(r.message, onRetry = { state.attempt++ })
            is Load.Ready -> SearchResults(r.value, currentVideoId, onPlaySong, onOpen, contentPadding, state.listState)
        }
    }
}

/** 履歴・候補の1行。履歴のときは時計の印と、消すボタンを出す。 */
@Composable
private fun QueryRow(text: String, isHistory: Boolean, onClick: () -> Unit, onRemove: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 20.dp, end = 4.dp).heightIn(min = 52.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(if (isHistory) Icons.Default.History else Icons.Default.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(16.dp))
        Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (onRemove != null) {
            IconButton(onClick = onRemove) {
                Icon(
                    Icons.Default.Close,
                    contentDescription = tr("履歴から消す", "Remove from history", "إزالة من السجل", "Forigi el historio"),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SearchResults(
    sections: List<HomeSection>,
    currentVideoId: String?,
    onPlaySong: (MusicItem.SongItem, List<MusicItem.SongItem>) -> Unit,
    onOpen: (MusicItem.CollectionItem) -> Unit,
    contentPadding: PaddingValues,
    listState: LazyListState,
) {
    if (sections.isEmpty()) {
        Text(tr("見つかりませんでした", "Not found", "لم يُعثر على شيء", "Nenio trovita"), modifier = Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    LazyColumn(state = listState, contentPadding = contentPadding, modifier = Modifier.fillMaxSize()) {
        sections.forEach { section ->
            if (section.title.isNotBlank()) item { SectionTitle(section.title) }
            val songsInSection = section.items.filterIsInstance<MusicItem.SongItem>()
            items(section.items) { item ->
                when (item) {
                    is MusicItem.SongItem -> SongRow(
                        item.song,
                        onClick = { onPlaySong(item, songsInSection) },
                        isCurrent = item.song.videoId == currentVideoId,
                    )
                    is MusicItem.CollectionItem -> TwoLineRow(
                        title = item.title,
                        subtitle = item.subtitle,
                        onClick = { onOpen(item) },
                        artwork = {
                            Artwork(
                                item.thumbnailUrl,
                                48.dp,
                                shape = if (item.kind == CollectionKind.Artist) CircleShape else RoundedCornerShape(6.dp),
                            )
                        },
                    )
                }
            }
            item { Spacer(Modifier.height(8.dp)) }
        }
    }
}
