package com.ktune.shared.ui

import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ktune.shared.lyrics.Lyrics
import com.ktune.shared.model.Comment
import com.ktune.shared.model.CommentPage
import com.ktune.shared.model.Song
import kotlinx.coroutines.launch

/** 歌詞の読み込み状態。 */
private sealed interface LyricsState {
    data object Loading : LyricsState
    data class Ready(val lyrics: Lyrics?) : LyricsState
    data class Failed(val message: String) : LyricsState
}

/**
 * 「歌詞」：同期歌詞なら再生中の行を強調して自動でスクロールし、行を押すとそこへ移動する。
 */
@Composable
internal fun LyricsPanel(
    song: Song,
    positionMs: Long,
    onSeek: (Long) -> Unit,
    load: suspend (Song) -> Lyrics?,
) {
    var state by remember(song.videoId) { mutableStateOf<LyricsState>(LyricsState.Loading) }
    var attempt by remember(song.videoId) { mutableStateOf(0) }
    LaunchedEffect(song.videoId, attempt) {
        state = LyricsState.Loading
        state = runCatching { LyricsState.Ready(load(song)) }
            .getOrElse { LyricsState.Failed(it.message ?: "読み込めませんでした") }
    }

    when (val s = state) {
        LyricsState.Loading -> CircularProgressIndicator()
        is LyricsState.Failed -> CenterMessage("歌詞を読み込めませんでした") { attempt++ }
        is LyricsState.Ready -> {
            val lyrics = s.lyrics
            if (lyrics == null || lyrics.lines.all { it.text.isBlank() }) {
                CenterMessage("この曲の歌詞は見つかりませんでした")
            } else {
                LyricsList(lyrics, positionMs, onSeek)
            }
        }
    }
}

@Composable
private fun LyricsList(lyrics: Lyrics, positionMs: Long, onSeek: (Long) -> Unit) {
    val listState = rememberLazyListState()
    // 再生位置は0.5秒ごとにしか届かないので、少し先回りして行を進める
    val current = if (lyrics.synced) {
        lyrics.lines.indexOfLast { (it.timeMs ?: Long.MAX_VALUE) <= positionMs + 300 }
    } else -1

    if (lyrics.synced) {
        LaunchedEffect(current) {
            if (current >= 0 && !listState.isScrollInProgress) {
                // 再生中の行が上から3分の1くらいに来るようにする
                val offset = -(listState.layoutInfo.viewportSize.height / 3)
                listState.animateScrollToItem(current, offset)
            }
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(if (lyrics.synced) 14.dp else 4.dp),
    ) {
        itemsIndexed(lyrics.lines) { index, line ->
            if (!lyrics.synced) {
                Text(
                    line.text,
                    style = MaterialTheme.typography.bodyLarge,
                    lineHeight = 26.sp,
                    modifier = Modifier.fillMaxWidth(),
                )
                return@itemsIndexed
            }
            val color by animateColorAsState(
                when {
                    index == current -> MaterialTheme.colorScheme.onSurface
                    index < current -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
            Text(
                line.text.ifBlank { "♪" },
                color = color,
                fontSize = if (index == current) 22.sp else 20.sp,
                lineHeight = 28.sp,
                fontWeight = if (index == current) FontWeight.Bold else FontWeight.SemiBold,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { line.timeMs?.let(onSeek) }
                    .padding(vertical = 2.dp),
            )
        }
        item {
            Spacer(Modifier.height(16.dp))
            val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
            val url = lyrics.sourceUrl
            Text(
                "歌詞の提供: ${lyrics.source}" + if (!lyrics.synced) "（再生位置には合わせられません）" else "",
                style = MaterialTheme.typography.labelSmall.let {
                    if (url != null) it.copy(textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline) else it
                },
                color = if (url != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = if (url != null) Modifier.clickable { runCatching { uriHandler.openUri(url) } } else Modifier,
            )
        }
    }
}

/**
 * 「コメント」：YouTube の動画のコメント。下までスクロールすると続きを読み込む。
 */
@Composable
internal fun CommentsPanel(
    videoId: String,
    load: suspend (String) -> CommentPage,
    loadMore: suspend (String) -> CommentPage,
) {
    val comments = remember(videoId) { mutableStateListOf<Comment>() }
    var continuation by remember(videoId) { mutableStateOf<String?>(null) }
    var countText by remember(videoId) { mutableStateOf<String?>(null) }
    var loading by remember(videoId) { mutableStateOf(true) }
    var error by remember(videoId) { mutableStateOf<String?>(null) }
    var attempt by remember(videoId) { mutableStateOf(0) }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    LaunchedEffect(videoId, attempt) {
        loading = true
        error = null
        runCatching { load(videoId) }
            .onSuccess { page ->
                comments.clear()
                comments += page.comments
                continuation = page.continuation
                countText = page.countText
            }
            .onFailure { error = it.message ?: "読み込めませんでした" }
        loading = false
    }

    fun loadNext() {
        val token = continuation ?: return
        if (loading) return
        loading = true
        scope.launch {
            runCatching { loadMore(token) }
                .onSuccess { page ->
                    val known = comments.map { it.id }.toSet()
                    comments += page.comments.filter { it.id !in known }
                    continuation = page.continuation?.takeIf { it != token && page.comments.isNotEmpty() }
                }
                .onFailure { continuation = null }
            loading = false
        }
    }

    // 最後の方まで見たら続きを読み込む
    val nearEnd by remember {
        derivedStateOf {
            val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            last >= listState.layoutInfo.totalItemsCount - 3
        }
    }
    LaunchedEffect(listState, videoId) {
        snapshotFlow { nearEnd }.collect { if (it && comments.isNotEmpty()) loadNext() }
    }

    when {
        comments.isEmpty() && loading -> CircularProgressIndicator()
        comments.isEmpty() && error != null -> CenterMessage("コメントを読み込めませんでした") { attempt++ }
        comments.isEmpty() -> CenterMessage("コメントはありません（オフになっているか、まだ投稿がありません）")
        else -> LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(vertical = 8.dp),
        ) {
            countText?.let { text ->
                item {
                    Text(
                        text,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                }
            }
            items(comments, key = { it.id }) { CommentRow(it) }
            if (continuation != null) {
                item {
                    Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                    }
                }
            }
        }
    }
}

@Composable
private fun CommentRow(comment: Comment) {
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        Artwork(comment.authorPhotoUrl, 36.dp, shape = CircleShape)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            if (comment.isPinned) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.PushPin, null, Modifier.size(12.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(4.dp))
                    Text("固定されたコメント", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Text(
                listOf(comment.author, comment.publishedTime).filter { it.isNotBlank() }.joinToString(" ・ "),
                style = MaterialTheme.typography.labelMedium,
                color = if (comment.isCreator) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(2.dp))
            Text(comment.text, style = MaterialTheme.typography.bodyMedium)
            if (comment.likeCount != null || comment.replyCount != null) {
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    comment.likeCount?.let {
                        Icon(Icons.Outlined.ThumbUp, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(4.dp))
                        Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(16.dp))
                    }
                    comment.replyCount?.let {
                        Text("返信 $it 件", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun CenterMessage(text: String, onRetry: (() -> Unit)? = null) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        if (onRetry != null) TextButton(onClick = onRetry) { Text("再読み込み") }
    }
}
