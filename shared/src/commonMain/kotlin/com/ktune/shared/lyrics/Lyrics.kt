package com.ktune.shared.lyrics

import com.ktune.shared.AppInfo
import com.ktune.shared.i18n.tr
import com.ktune.shared.model.Song
import com.ktune.shared.model.SongMatch
import com.ktune.shared.model.SongText
import com.ktune.shared.util.doubleOrNull
import com.ktune.shared.util.runCatchingCancellable
import com.ktune.shared.util.stringOrNull
import io.ktor.client.HttpClient
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlin.math.abs

/** 歌詞の1行。[timeMs] は同期歌詞のときだけある。 */
data class LyricLine(val timeMs: Long?, val text: String)

data class Lyrics(
    val lines: List<LyricLine>,
    /** 再生位置に合わせて行を進められるか。 */
    val synced: Boolean,
    /** 歌詞の提供元（画面の下に表示する）。 */
    val source: String,
    /** どこから取ってきたか（「詳細」に表示する）。項目名と内容の組。 */
    val details: List<Pair<String, String>> = emptyList(),
    /** 提供元のページ。あれば歌詞の下の「歌詞の提供」から開ける（提供元へのリンクが必要なところ用）。 */
    val sourceUrl: String? = null,
) {
    /** 中身のある行が1つもない。 */
    val isBlank: Boolean get() = lines.all { it.text.isBlank() }
}

/** LRC 形式（[mm:ss.xx]歌詞）を読み取る。 */
object LrcParser {
    private val timeTag = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")
    /** 単語ごとの時刻（拡張 LRC の <mm:ss.xx>）。行の中から取り除く。 */
    private val wordTag = Regex("""<\d{1,3}:\d{1,2}(?:[.:]\d{1,3})?>""")
    private val spaces = Regex("""\s+""")

    fun parse(lrc: String): List<LyricLine> {
        val lines = mutableListOf<LyricLine>()
        lrc.lineSequence().forEach { raw ->
            val tags = timeTag.findAll(raw).toList()
            if (tags.isEmpty()) return@forEach
            val text = raw.substring(tags.last().range.last + 1).replace(wordTag, "").replace(spaces, " ").trim()
            tags.forEach { m ->
                val (min, sec, frac) = m.destructured
                val fracMs = when (frac.length) {
                    0 -> 0
                    1 -> frac.toInt() * 100
                    2 -> frac.toInt() * 10
                    else -> frac.take(3).toInt()
                }
                lines += LyricLine(min.toLong() * 60_000 + sec.toLong() * 1000 + fracMs, text)
            }
        }
        return lines.sortedBy { it.timeMs }
    }
}

/** 歌詞サービスへの GET。成功したときだけ本文を返す（失敗なら null）。 */
internal suspend fun HttpClient.getTextOrNull(
    url: String,
    userAgent: String,
    params: HttpRequestBuilder.() -> Unit = {},
): String? {
    val response = get(url) {
        header("User-Agent", userAgent)
        params()
    }
    if (!response.status.isSuccess()) return null
    // 先頭に BOM が付いていることがある
    return response.bodyAsText().trimStart('﻿')
}

internal val lyricsJson = Json { ignoreUnknownKeys = true; isLenient = true }

/**
 * LRCLIB（https://lrclib.net、誰でも使える無料の歌詞データベース）から歌詞を探す。
 * 曲名・アーティスト名・長さだけを送る。
 */
class LrcLib(private val http: HttpClient) {

    suspend fun find(song: Song): Lyrics? {
        val title = SongText.cleanTitle(song.title)
        val artist = SongText.mainArtist(song.artists)
        val durationSec = SongText.parseDurationSec(song.durationText)

        // まず曲名・アーティスト・長さがぴったり合うものを探し、なければ検索する
        val exact = runCatchingCancellable {
            request("https://lrclib.net/api/get") {
                parameter("track_name", title)
                parameter("artist_name", artist)
                song.album?.let { parameter("album_name", it) }
                durationSec?.let { parameter("duration", it) }
            } as? JsonObject
        }.getOrNull()
        val exactLyrics = exact?.toLyrics(durationSec)
        exactLyrics?.let { if (it.synced) return it }

        val results = runCatchingCancellable {
            request("https://lrclib.net/api/search") {
                parameter("track_name", title)
                parameter("artist_name", artist)
            } as? JsonArray
        }.getOrNull().orEmpty().filterIsInstance<JsonObject>()

        // 長さが近いものを優先し、同期歌詞があるものを選ぶ。元の曲名にないバージョン表記（ライブなど）が付いたものは使わない
        val candidates = results
            .filterNot { r -> SongMatch.hasExtraVersion(song.title, r.stringOrNull("trackName").orEmpty()) }
            .filter { r -> durationSec == null || r.doubleOrNull("duration")?.let { abs(it - durationSec) <= 5 } ?: true }
            .sortedBy { r -> durationSec?.let { d -> r.doubleOrNull("duration")?.let { abs(it - d) } } ?: 0.0 }
        candidates.firstNotNullOfOrNull { it.toLyrics(durationSec)?.takeIf { l -> l.synced } }?.let { return it }
        return exactLyrics ?: candidates.firstNotNullOfOrNull { it.toLyrics(durationSec) }
    }

    private suspend fun request(url: String, params: HttpRequestBuilder.() -> Unit) =
        http.getTextOrNull(url, AppInfo.USER_AGENT, params)?.let(lyricsJson::parseToJsonElement)

    private fun JsonObject.toLyrics(durationSec: Int?): Lyrics? {
        if (stringOrNull("instrumental") == "true") return null
        val details = buildList {
            add(tr("取得元", "Source", "المصدر", "Fonto") to tr("LRCLIB（lrclib.net）", "LRCLIB (lrclib.net)", "LRCLIB (lrclib.net)", "LRCLIB (lrclib.net)"))
            val entry = listOfNotNull(stringOrNull("trackName"), stringOrNull("artistName")).joinToString(" / ")
            if (entry.isNotBlank()) add(tr("LRCLIB の登録", "LRCLIB entry", "إدخال LRCLIB", "Ero en LRCLIB") to entry)
            stringOrNull("albumName")?.let { add(tr("登録のアルバム", "Listed album", "الألبوم المسجّل", "Registrita albumo") to it) }
            doubleOrNull("duration")?.let { add(tr("登録の長さ", "Listed length", "المدة المسجّلة", "Registrita daŭro") to LyricsMatch.durationText(it.toInt(), durationSec)) }
            doubleOrNull("id")?.let { add(tr("LRCLIB の ID", "LRCLIB ID", "معرّف LRCLIB", "ID en LRCLIB") to it.toLong().toString()) }
        }
        stringOrNull("syncedLyrics")?.let { lrc ->
            val lines = LrcParser.parse(lrc)
            if (lines.isNotEmpty()) return Lyrics(lines, synced = true, source = "LRCLIB", details = details)
        }
        stringOrNull("plainLyrics")?.let { plain ->
            return Lyrics(plain.lines().map { LyricLine(null, it.trim()) }, synced = false, source = "LRCLIB", details = details)
        }
        return null
    }
}
