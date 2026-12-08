package com.ktune.shared.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.ktune.shared.download.DownloadStatus
import com.ktune.shared.i18n.tr
import com.ktune.shared.model.AccountInfo
import com.ktune.shared.model.CollectionKind
import com.ktune.shared.model.MusicItem
import com.ktune.shared.model.Song
import com.ktune.shared.youtube.thumbnailUrl

@Composable
fun Artwork(
    url: String?,
    size: Dp,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(8.dp),
) {
    Box(
        modifier = modifier.size(size).clip(shape).background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Default.MusicNote, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        if (url != null) {
            // 表示サイズに合った解像度の画像を読み込む
            val px = with(LocalDensity.current) { size.roundToPx() }
            AsyncImage(
                model = remember(url, px) { thumbnailUrl(url, px) },
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
fun SongRow(
    song: Song,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isCurrent: Boolean = false,
    showMenu: Boolean = true,
    leading: (@Composable () -> Unit)? = null,
    onRemoveFromPlaylist: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading?.invoke()
        Artwork(song.thumbnailUrl, 48.dp, shape = RoundedCornerShape(6.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                song.title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (LocalDownloadStates.current?.get(song.videoId)?.status == DownloadStatus.Completed) {
                    Icon(
                        Icons.Default.DownloadDone,
                        contentDescription = tr("ダウンロード済み", "Downloaded", "منزّلة", "Elŝutita"),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp).padding(end = 2.dp),
                    )
                }
                Text(
                    listOfNotNull(song.artists.ifBlank { null }, song.album).joinToString(" • "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        song.durationText?.let {
            Spacer(Modifier.width(8.dp))
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (showMenu) SongMenuButton(song, onRemoveFromPlaylist) else Spacer(Modifier.width(12.dp))
    }
}

@Composable
fun ItemCard(item: MusicItem, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val isArtist = (item as? MusicItem.CollectionItem)?.kind == CollectionKind.Artist
    val song = (item as? MusicItem.SongItem)?.song
    // 曲は長押しか右下のボタンで、次に再生・キューに追加などのメニューを開く
    val menuOpen = remember { mutableStateOf(false) }
    val click = if (song != null) Modifier.combinedClickable(onLongClick = { menuOpen.value = true }, onClick = onClick)
    else Modifier.clickable(onClick = onClick)
    Column(modifier = modifier.width(140.dp).then(click).padding(4.dp)) {
        Artwork(
            item.thumbnailUrl,
            132.dp,
            shape = if (isArtist) RoundedCornerShape(66.dp) else RoundedCornerShape(10.dp),
        )
        Spacer(Modifier.size(6.dp))
        Row {
            Column(Modifier.weight(1f)) {
                Text(
                    item.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    item.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (song != null) {
                Box(Modifier.offset(x = 8.dp, y = (-8).dp)) { SongMenuButton(song, menuState = menuOpen) }
            }
        }
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        modifier = modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

@Composable
fun Loading(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
}

@Composable
fun ErrorMessage(message: String, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.size(12.dp))
        Button(onClick = onRetry) { Text(tr("再読み込み", "Reload", "إعادة التحميل", "Reŝargi")) }
    }
}

/**
 * アカウントのアイコン。写真があれば写真、なければ名前の頭文字、ログインしていなければ人型のアイコン。
 */
@Composable
fun AccountAvatar(account: AccountInfo?, size: Dp, modifier: Modifier = Modifier) {
    if (account == null) {
        Icon(
            Icons.Default.AccountCircle,
            contentDescription = tr("アカウント", "Account", "الحساب", "Konto"),
            modifier = modifier.size(size),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    Box(
        modifier.size(size).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            account.name.trim().take(1).uppercase(),
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            fontWeight = FontWeight.Bold,
            fontSize = (size.value * 0.45f).sp,
        )
        if (account.photoUrl != null) {
            val px = with(LocalDensity.current) { size.roundToPx() }
            AsyncImage(
                model = remember(account.photoUrl, px) { thumbnailUrl(account.photoUrl, px) },
                contentDescription = tr("アカウント", "Account", "الحساب", "Konto"),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
