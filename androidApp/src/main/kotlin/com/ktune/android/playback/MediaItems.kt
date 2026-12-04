package com.ktune.android.playback

import android.os.Bundle
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.ktune.android.smb.SmbDataSource
import com.ktune.shared.model.Song
import com.ktune.shared.network.SmbSongs
import com.ktune.shared.youtube.thumbnailUrl as sizedThumbnailUrl

private const val EXTRA_DURATION = "ktune.duration"

fun Song.toMediaItem(): MediaItem =
    MediaItem.Builder()
        .setMediaId(videoId)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setArtist(artists)
                .setAlbumTitle(album)
                .setArtworkUri(sizedThumbnailUrl(thumbnailUrl, 544)?.toUri())
                .setExtras(Bundle().apply { putString(EXTRA_DURATION, durationText) })
                .build(),
        )
        .build()
        .withPlaybackUri()

fun MediaItem.toSong(): Song =
    Song(
        videoId = mediaId,
        title = mediaMetadata.title?.toString().orEmpty(),
        artists = mediaMetadata.artist?.toString().orEmpty(),
        album = mediaMetadata.albumTitle?.toString(),
        durationText = mediaMetadata.extras?.getString(EXTRA_DURATION),
        thumbnailUrl = mediaMetadata.artworkUri?.toString(),
    )

fun MediaItem.withPlaybackUri(): MediaItem =
    buildUpon().setUri(if (SmbSongs.isSmb(mediaId)) SmbDataSource.uriOf(mediaId) else songUri(mediaId, toSong())).build()

/**
 * 曲を読み込むときのURI。YouTubeDataSource が曲IDから実際の音声URLを解決する。
 * 曲名などは、アドオンや音源版・MV版を探すのに使うので、クエリに入れておく。
 * （ダウンロードのキャッシュは曲IDだけで見分けるので、クエリが違っても同じ曲になる）
 */
fun songUri(videoId: String, song: Song? = null): android.net.Uri {
    val builder = android.net.Uri.Builder().scheme("ktune").authority("song").appendPath(videoId)
    if (song != null && song.title.isNotBlank()) {
        builder.appendQueryParameter("t", song.title).appendQueryParameter("a", song.artists)
        song.album?.let { builder.appendQueryParameter("al", it) }
        song.durationText?.let { builder.appendQueryParameter("d", it) }
    }
    return builder.build()
}

/** [songUri] に入れた曲の情報を読む。なければ null。 */
fun songFromUri(uri: android.net.Uri): Song? {
    val videoId = uri.lastPathSegment ?: return null
    val title = uri.getQueryParameter("t")?.takeIf { it.isNotBlank() } ?: return null
    return Song(
        videoId = videoId,
        title = title,
        artists = uri.getQueryParameter("a").orEmpty(),
        album = uri.getQueryParameter("al"),
        durationText = uri.getQueryParameter("d"),
    )
}
