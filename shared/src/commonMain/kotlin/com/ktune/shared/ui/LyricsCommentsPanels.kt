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
import androidx.compose.foundation.lazy.LazyListState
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
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ktune.shared.i18n.tr
import com.ktune.shared.lyrics.Lyrics
import com.ktune.shared.model.Comment
import com.ktune.shared.model.CommentPage
import com.ktune.shared.model.Song
import com.ktune.shared.util.runCatchingCancellable
import kotlinx.coroutines.flow.filterNotNull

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
    val (state, retry) = rememberLoad(song.videoId) { load(song) }
    when (state) {
        Load.Loading -> CircularProgressIndicator()
        is Load.Failed -> CenterMessage(tr("歌詞を読み込めませんでした", "Couldn't load lyrics", "تعذّر تحميل الكلمات", "Ne eblis ŝargi la kantotekston"), retry)
        is Load.Ready -> {
            val lyrics = state.value
            if (lyrics == null || lyrics.isBlank) {
                CenterMessage(tr("この曲の歌詞は見つかりませんでした", "No lyrics found for this song", "لم يُعثر على كلمات لهذه الأغنية", "Neniu kantoteksto troviĝis por ĉi tiu kanto"))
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
            val uriHandler = LocalUriHandler.current
            val url = lyrics.sourceUrl
            Text(
                tr("歌詞の提供: ${lyrics.source}", "Lyrics provided by ${lyrics.source}", "الكلمات مقدَّمة من ${lyrics.source}", "Kantoteksto de ${lyrics.source}") + if (!lyrics.synced) tr("（再生位置には合わせられません）", " (can't follow playback)", " (لا تتبع التشغيل)", " (ne povas sekvi la ludadon)") else "",
                style = MaterialTheme.typography.labelSmall.let {
                    if (url != null) it.copy(textDecoration = TextDecoration.Underline) else it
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
    val listState = remember(videoId) { LazyListState() }

    LaunchedEffect(videoId, attempt) {
        loading = true
        error = null
        try {
            runCatchingCancellable { load(videoId) }
                .onSuccess { page ->
                    comments.clear()
                    // 同じコメントが2回届くことがある（一覧のキーが重なると落ちる）
                    comments += page.comments.distinctBy { it.id }
                    continuation = page.continuation
                    countText = page.countText
                }
                .onFailure { error = it.message ?: tr("読み込めませんでした", "Couldn't load", "تعذّر التحميل", "Ne eblis ŝargi") }
        } finally {
            loading = false
        }
    }

    // 最後の方まで見たら続きを読み込む
    val nearEnd by remember(listState) {
        derivedStateOf {
            val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            last >= listState.layoutInfo.totalItemsCount - 3
        }
    }
    // 読み込みは1つの処理で順に行う。読み終わってもまだ末尾にいれば、続けて次を読む
    // （「末尾に来た瞬間」だけで読むと、続きが短くて末尾から動かないときに止まってしまう）
    LaunchedEffect(videoId) {
        snapshotFlow { continuation.takeIf { nearEnd && comments.isNotEmpty() && !loading } }
            .filterNotNull()
            .collect { token ->
                loading = true
                try {
                    runCatchingCancellable { loadMore(token) }
                        .onSuccess { page ->
                            val known = comments.mapTo(HashSet()) { it.id }
                            comments += page.comments.filter { it.id !in known }.distinctBy { it.id }
                            continuation = page.continuation?.takeIf { it != token && page.comments.isNotEmpty() }
                        }
                        .onFailure { continuation = null }
                } finally {
                    // 取り消されたときも、読み込み中のまま残さない（残ると以後の続きを読めなくなる）
                    loading = false
                }
            }
    }

    when {
        comments.isEmpty() && loading -> CircularProgressIndicator()
        comments.isEmpty() && error != null -> CenterMessage(tr("コメントを読み込めませんでした", "Couldn't load comments", "تعذّر تحميل التعليقات", "Ne eblis ŝargi komentojn")) { attempt++ }
        comments.isEmpty() -> CenterMessage(tr("コメントはありません（オフになっているか、まだ投稿がありません）", "No comments (they're turned off, or nobody has commented yet)", "لا توجد تعليقات (معطّلة، أو لم يعلّق أحد بعد)", "Neniuj komentoj (ili estas malŝaltitaj, aŭ neniu ankoraŭ komentis)"))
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
                    Text(tr("固定されたコメント", "Pinned comment", "تعليق مثبّت", "Fiksita komento"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                        Text(tr("返信 $it 件", "$it replies", "الردود: $it", "$it respondoj"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
        if (onRetry != null) TextButton(onClick = onRetry) { Text(tr("再読み込み", "Reload", "إعادة التحميل", "Reŝargi")) }
    }
}
