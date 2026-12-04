package com.ktune.android.playback

import android.app.PendingIntent
import android.content.Intent
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.ktune.android.KtuneApplication
import com.ktune.android.MainActivity
import com.ktune.shared.player.EndAction
import com.ktune.shared.settings.AppSettings
import com.ktune.shared.youtube.YouTubeMusic
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** バックグラウンド再生と通知・ロック画面の操作を担当するサービス。 */
@UnstableApi
class MusicService : MediaSessionService() {
    private var session: MediaSession? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate() {
        super.onCreate()
        val youTube = (application as KtuneApplication).youTube
        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(YouTubeDataSource.Factory(youTube)))
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                /* handleAudioFocus = */ true,
            )
            .setLoadControl(
                // 再生開始に必要な読み込み量を、標準の2.5秒分から1秒分に減らす
                DefaultLoadControl.Builder()
                    .setBufferDurationsMs(
                        /* minBufferMs = */ 30_000,
                        /* maxBufferMs = */ 120_000,
                        /* bufferForPlaybackMs = */ 1_000,
                        /* bufferForPlaybackAfterRebufferMs = */ 2_000,
                    )
                    .build(),
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        player.addListener(NextTrackPreloader(player, youTube))
        player.addListener(Autoplay(player, youTube, (application as KtuneApplication).settings, scope))

        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        session = MediaSession.Builder(this, player)
            .setSessionActivity(openApp)
            .setCallback(Callback)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        // 再生していなければ、アプリを閉じたときにサービスも止める
        val player = session?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        session?.run {
            player.release()
            release()
        }
        session = null
        scope.cancel()
        super.onDestroy()
    }

    /** コントローラーから届いたMediaItemはURIが取り除かれているので、曲IDから付け直す。 */
    private object Callback : MediaSession.Callback {
        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> =
            Futures.immediateFuture(mediaItems.map { it.withPlaybackUri() }.toMutableList())
    }
}

/** 曲が切り替わったら、次の曲の再生URLを先に取得しておく。曲送りがすぐ終わる。 */
private class NextTrackPreloader(
    private val player: Player,
    private val youTube: YouTubeMusic,
) : Player.Listener {
    override fun onEvents(player: Player, events: Player.Events) {
        if (events.containsAny(Player.EVENT_MEDIA_ITEM_TRANSITION, Player.EVENT_TIMELINE_CHANGED, Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED)) {
            preloadNext()
        }
    }

    private fun preloadNext() {
        val next = player.nextMediaItemIndex
        if (next != C.INDEX_UNSET) youTube.preload(player.getMediaItemAt(next).mediaId)
    }
}

/**
 * 「似た曲を続けて再生」：キューの最後の曲になったら、その曲のラジオから似た曲をキューに足す。
 * 画面を閉じていても続くよう、サービス側で行う。
 */
private class Autoplay(
    private val player: Player,
    private val youTube: YouTubeMusic,
    private val settings: AppSettings,
    private val scope: CoroutineScope,
) : Player.Listener {
    private var requestedFor: String? = null

    // キューの最後の曲に移ったとき、または最後の曲を再生し終えたときだけ足す。
    // （キューを全削除した直後などに、勝手に曲が増えないようにするため）
    override fun onEvents(player: Player, events: Player.Events) {
        val ended = events.contains(Player.EVENT_PLAYBACK_STATE_CHANGED) && player.playbackState == Player.STATE_ENDED
        if (ended) requestedFor = null
        if (ended || events.contains(Player.EVENT_MEDIA_ITEM_TRANSITION)) maybeExtend()
    }

    private fun maybeExtend() {
        if (settings.endAction.value != EndAction.Autoplay || player.repeatMode != Player.REPEAT_MODE_OFF) return
        val count = player.mediaItemCount
        if (count == 0 || player.currentMediaItemIndex != count - 1) return
        val seed = player.currentMediaItem?.mediaId ?: return
        if (requestedFor == seed) return
        requestedFor = seed
        scope.launch {
            val radio = runCatching { youTube.radio(seed) }.getOrNull() ?: run { requestedFor = null; return@launch }
            val queued = (0 until player.mediaItemCount).mapTo(HashSet()) { player.getMediaItemAt(it).mediaId }
            val songs = radio.filterNot { it.videoId in queued }
            if (songs.isNotEmpty()) {
                val wasEnded = player.playbackState == Player.STATE_ENDED
                player.addMediaItems(songs.map { it.toMediaItem() })
                if (wasEnded) {
                    player.seekTo(player.currentMediaItemIndex + 1, 0L)
                    player.play()
                }
            }
        }
    }
}
