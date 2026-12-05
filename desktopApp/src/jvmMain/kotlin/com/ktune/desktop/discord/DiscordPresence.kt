package com.ktune.desktop.discord

import com.ktune.shared.AppInfo
import com.ktune.shared.network.SmbSongs
import com.ktune.shared.player.PlayerState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import kotlin.math.abs

/**
 * Discord のプロフィールに「〇〇を聴いています」と出す（Rich Presence）。
 * 再生中だけ出し、一時停止・停止したら消す。Discord が起動していなければ、起動するまで待って出す。
 */
class DiscordPresence(
    applicationId: String,
    state: Flow<PlayerState>,
    enabled: Flow<Boolean>,
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    private val discordThread = Dispatchers.IO.limitedParallelism(1)
    private val scope = CoroutineScope(SupervisorJob() + discordThread)
    private val ipc = DiscordIpc(applicationId)

    init {
        @OptIn(FlowPreview::class)
        scope.launch {
            combine(state, enabled) { s, on -> if (on) NowPlaying.of(s) else null }
                .distinctUntilChanged { old, new -> if (old == null) new == null else old.sameAs(new) }
                // Discord は短い間に何度も変えると受け付けないので、落ち着いてから送る
                .debounce(DEBOUNCE_MS)
                .collectLatest { playing ->
                    val activity = playing?.toActivity()
                    while (true) {
                        val sent = ipc.setActivity(activity)
                        if (activity == null) break
                        // Discord を閉じて開き直したときにも出るよう、ときどき送り直す
                        delay(if (sent) RESEND_MS else RETRY_MS)
                    }
                }
        }
    }

    /** 表示を消して終わる。 */
    fun close() {
        scope.cancel()
        runBlocking {
            withContext(discordThread) {
                ipc.setActivity(null)
                ipc.close()
            }
        }
    }

    private companion object {
        const val DEBOUNCE_MS = 1_000L
        const val RETRY_MS = 15_000L
        const val RESEND_MS = 60_000L
    }
}

/** Discord に出す、再生中の曲。 */
internal data class NowPlaying(
    val videoId: String,
    val title: String,
    val artists: String,
    val thumbnailUrl: String?,
    /** 曲の頭の時刻（今の時刻 − 再生位置）。 */
    val startedAtMs: Long,
    val durationMs: Long,
) {
    /** 同じ表示になるか。再生位置は少しずつずれるので、シークしたときだけ違うとみなす。 */
    fun sameAs(other: NowPlaying?): Boolean =
        other != null && videoId == other.videoId && title == other.title && durationMs == other.durationMs &&
            abs(startedAtMs - other.startedAtMs) < SEEK_TOLERANCE_MS

    fun toActivity(): JsonObject = buildJsonObject {
        put("type", ACTIVITY_LISTENING)
        // メンバー一覧に、アプリ名ではなく曲名を出す
        put("status_display_type", STATUS_DISPLAY_DETAILS)
        put("details", fit(title))
        put("state", fit(artists))
        putJsonObject("timestamps") {
            put("start", startedAtMs)
            if (durationMs > 0) put("end", startedAtMs + durationMs)
        }
        val isSmb = SmbSongs.isSmb(videoId)
        val image = thumbnailUrl?.takeIf { !isSmb && it.startsWith("https://") && it.length <= MAX_URL }
        putJsonObject("assets") {
            if (image != null) put("large_image", image)
            put("large_text", fit(title))
        }
        // ボタンは2つまで
        putJsonArray("buttons") {
            if (!isSmb) {
                addJsonObject {
                    put("label", "YouTube Music で聴く")
                    put("url", "https://music.youtube.com/watch?v=$videoId")
                }
            }
            addJsonObject {
                put("label", "K-tune2 (GitHub)")
                put("url", AppInfo.SOURCE_URL)
            }
        }
    }

    companion object {
        const val ACTIVITY_LISTENING = 2
        const val STATUS_DISPLAY_DETAILS = 2
        const val SEEK_TOLERANCE_MS = 3_000L
        const val MAX_TEXT = 128
        const val MAX_URL = 256

        fun of(state: PlayerState, nowMs: Long = System.currentTimeMillis()): NowPlaying? {
            val song = state.current ?: return null
            if (!state.isPlaying) return null
            return NowPlaying(
                videoId = song.videoId,
                title = song.title,
                artists = song.artists,
                thumbnailUrl = song.thumbnailUrl,
                startedAtMs = nowMs - state.positionMs,
                durationMs = state.durationMs,
            )
        }

        /** Discord の文字数の決まり（2〜128文字）に合わせる。 */
        fun fit(text: String): String {
            val trimmed = text.trim()
            return when {
                trimmed.length > MAX_TEXT -> trimmed.take(MAX_TEXT - 1) + "…"
                trimmed.length < 2 -> trimmed.padEnd(2, '⠀')
                else -> trimmed
            }
        }
    }
}
