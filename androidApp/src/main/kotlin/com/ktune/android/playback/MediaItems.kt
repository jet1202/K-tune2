package com.ktune.android.playback

import android.os.Bundle
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.ktune.shared.model.Song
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
    buildUpon().setUri(songUri(mediaId)).build()

/** 曲を読み込むときのURI。YouTubeDataSource が曲IDから実際の音声URLを解決する。 */
fun songUri(videoId: String): android.net.Uri = "ktune://song/$videoId".toUri()
