package com.ktune.shared.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ktune.shared.model.CollectionKind
import com.ktune.shared.model.HomeSection
import com.ktune.shared.model.MusicItem
import com.ktune.shared.youtube.YouTubeMusic
import kotlinx.coroutines.delay

/** YouTube Music 内の曲・アルバム・プレイリスト・アーティストを検索する画面。 */
@Composable
fun SearchScreen(
    youTube: YouTubeMusic,
    currentVideoId: String?,
    onPlaySong: (MusicItem.SongItem, sectionSongs: List<MusicItem.SongItem>) -> Unit,
    onOpen: (MusicItem.CollectionItem) -> Unit,
    contentPadding: PaddingValues,
) {
    var input by rememberSaveable { mutableStateOf("") }
    var submitted by rememberSaveable { mutableStateOf("") }
    var suggestions by remember { mutableStateOf<List<String>>(emptyList()) }
    val focus = LocalFocusManager.current

    // 入力中は候補を出す（入力が止まってから0.3秒後に取得）
    LaunchedEffect(input) {
        if (input == submitted) return@LaunchedEffect
        delay(300)
        suggestions = runCatching { youTube.searchSuggestions(input) }.getOrDefault(emptyList())
    }

    fun submit(query: String) {
        if (query.isBlank()) return
        input = query
        submitted = query
        suggestions = emptyList()
        focus.clearFocus()
    }

    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = input,
            onValueChange = { input = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            placeholder = { Text("曲、アーティスト、アルバムを検索") },
            leadingIcon = { Icon(Icons.Default.Search, null) },
            trailingIcon = {
                if (input.isNotEmpty()) {
                    IconButton(onClick = { input = ""; submitted = ""; suggestions = emptyList() }) {
                        Icon(Icons.Default.Clear, contentDescription = "消去")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(28.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { submit(input) }),
        )

        if (input != submitted && suggestions.isNotEmpty()) {
            LazyColumn(contentPadding = contentPadding) {
                items(suggestions) { s ->
                    Row(
                        Modifier.fillMaxWidth().clickable { submit(s) }.padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Default.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(16.dp))
                        Text(s, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            return@Column
        }

        if (submitted.isBlank()) return@Column
        val (results, retry) = rememberLoad(submitted) { youTube.search(submitted) }
        when (val r = results) {
            Load.Loading -> Loading()
            is Load.Failed -> ErrorMessage(r.message, retry)
            is Load.Ready -> SearchResults(r.value, currentVideoId, onPlaySong, onOpen, contentPadding)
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
) {
    if (sections.isEmpty()) {
        Text("見つかりませんでした", modifier = Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    LazyColumn(contentPadding = contentPadding, modifier = Modifier.fillMaxSize()) {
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
                    is MusicItem.CollectionItem -> Row(
                        Modifier.fillMaxWidth().clickable { onOpen(item) }.padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Artwork(
                            item.thumbnailUrl,
                            48.dp,
                            shape = if (item.kind == CollectionKind.Artist) CircleShape else RoundedCornerShape(6.dp),
                        )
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
                    }
                }
            }
            item { Spacer(Modifier.height(8.dp)) }
        }
    }
}
