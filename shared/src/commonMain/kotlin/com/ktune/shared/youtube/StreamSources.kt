package com.ktune.shared.youtube

import com.ktune.shared.AppInfo
import com.ktune.shared.i18n.tr
import com.ktune.shared.model.ResolvedStream
import com.ktune.shared.model.Song
import com.ktune.shared.model.SongText
import com.ktune.shared.settings.Settings
import com.ktune.shared.settings.SongAddon
import com.ktune.shared.settings.SourceIds
import com.ktune.shared.settings.songSourceOrder
import com.ktune.shared.util.doubleOrNull
import com.ktune.shared.util.longOrNull
import com.ktune.shared.util.stringOrNull
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.encodeURLParameter
import io.ktor.http.isSuccess
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** 曲の音声の取得元。 */
sealed interface StreamSource {
    val id: String
    val label: String

    /** 設定が変わったら取り直すための目印。 */
    val signature: String get() = id

    data object YouTubeMusic : StreamSource {
        override val id = SourceIds.YT_MUSIC
        override val label: String get() = tr("YouTube Music（音源）", "YouTube Music (audio)", "YouTube Music (صوت)", "YouTube Music (sono)")
    }

    data object YouTube : StreamSource {
        override val id = SourceIds.YOUTUBE
        override val label: String get() = tr("YouTube（MV）", "YouTube (MV)", "YouTube (فيديو موسيقي)", "YouTube (muzikfilmeto)")
    }

    data class Addon(val addon: SongAddon) : StreamSource {
        override val id = SourceIds.addon(addon.id)
        override val label: String get() = tr("アドオン: ${addon.name}", "Add-on: ${addon.name}", "إضافة: ${addon.name}", "Aldonaĵo: ${addon.name}")
        override val signature get() = "$id=${addon.url}"
    }
}

/** 設定から、有効な取得元を順番に並べる。 */
fun Settings.streamSources(): List<StreamSource> = songSourceOrder.filter { it.enabled }.mapNotNull { entry ->
    when (entry.id) {
        SourceIds.YT_MUSIC -> StreamSource.YouTubeMusic
        SourceIds.YOUTUBE -> StreamSource.YouTube
        else -> SourceIds.addonIdOf(entry.id)?.let { aid -> songAddons.firstOrNull { it.id == aid } }?.let { StreamSource.Addon(it) }
    }
}

/** アドオンの呼び出し。仕組みは SongAddonSpec を参照。 */
internal class SongAddonClient(private val http: HttpClient) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun resolve(source: StreamSource.Addon, song: Song): ResolvedStream? {
        val url = buildUrl(source.addon.url, song)
        return http.prepareGet(url) { header("User-Agent", AppInfo.USER_AGENT) }.execute { response ->
            if (!response.status.isSuccess()) return@execute null
            val type = response.contentType()
            if (type != null && type.contentType == "audio") {
                // 音声そのものが返ってきた。本文は読まずに、この URL を再生に使う
                return@execute ResolvedStream(
                    videoId = song.videoId,
                    url = url,
                    headers = emptyMap(),
                    contentLength = response.headers[HttpHeaders.ContentLength]?.toLongOrNull(),
                    mimeType = type.toString(),
                    chunkSize = CHUNK,
                    expiresAtEpochMs = null,
                )
            }
            val body = json.parseToJsonElement(response.bodyAsText()) as? JsonObject ?: return@execute null
            val streamUrl = body.stringOrNull("url") ?: return@execute null
            ResolvedStream(
                videoId = song.videoId,
                url = streamUrl,
                headers = (body["headers"] as? JsonObject)?.mapNotNull { (k, v) -> (v as? JsonPrimitive)?.contentOrNull?.let { k to it } }?.toMap().orEmpty(),
                contentLength = body.longOrNull("contentLength"),
                mimeType = body.stringOrNull("mimeType"),
                chunkSize = CHUNK,
                expiresAtEpochMs = body.longOrNull("expiresAt"),
                loudnessDb = body.doubleOrNull("loudnessDb"),
            )
        }
    }

    companion object {
        private const val CHUNK = 1024L * 1024

        /** URL の {videoId} などを曲の情報に置き換える。どれもなければ、後ろに付ける。 */
        fun buildUrl(template: String, song: Song): String {
            val values = mapOf(
                "videoId" to song.videoId,
                "title" to SongText.cleanTitle(song.title),
                "artist" to song.artists,
                "album" to song.album.orEmpty(),
                "duration" to (SongText.parseDurationSec(song.durationText)?.toString() ?: ""),
            )
            val trimmed = template.trim()
            if (values.keys.any { "{$it}" in trimmed }) {
                return values.entries.fold(trimmed) { acc, (k, v) -> acc.replace("{$k}", v.encodeURLParameter()) }
            }
            val query = values.entries.filter { it.value.isNotEmpty() }.joinToString("&") { (k, v) -> "$k=${v.encodeURLParameter()}" }
            return trimmed + (if ('?' in trimmed) "&" else "?") + query
        }
    }
}
