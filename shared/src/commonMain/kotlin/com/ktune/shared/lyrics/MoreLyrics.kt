package com.ktune.shared.lyrics

import com.ktune.shared.model.Song
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.math.abs

/** 歌詞サービスの検索結果の1曲。 */
data class LyricsCandidate(val id: String, val title: String, val artist: String, val durationSec: Int?)

/** 検索結果から、再生中の曲と同じ曲を選ぶための共通の処理。 */
object LyricsMatch {
    private const val MAX_DURATION_DIFF_SEC = 6

    fun norm(s: String): String =
        s.lowercase().replace(Regex("""[\s\p{Punct}・、。「」『』（）()\[\]【】〜~]"""), "")

    /** 曲のアーティスト名のうち、最初の1人。 */
    fun mainArtist(artists: String): String =
        artists.split(",", "、", "&", " x ", " X ", " feat.", " ft.", " with ").first().trim()

    /**
     * いちばん合う候補。長さが分かっていれば近いもの（差が [MAX_DURATION_DIFF_SEC] 秒以内）だけを使い、
     * 曲名かアーティスト名のどちらかは合っていること。
     */
    fun pick(song: Song, candidates: List<LyricsCandidate>): LyricsCandidate? {
        val title = norm(LrcLib.cleanTitle(song.title))
        val artist = norm(mainArtist(song.artists))
        val duration = LrcLib.parseDurationSec(song.durationText)
        return candidates
            .filter { c -> duration == null || c.durationSec == null || abs(c.durationSec - duration) <= MAX_DURATION_DIFF_SEC }
            .map { c ->
                val t = norm(c.title)
                val a = norm(c.artist)
                val titleMatch = t.isNotEmpty() && title.isNotEmpty() && (t == title || t.startsWith(title) || title.startsWith(t))
                val artistMatch = a.isNotEmpty() && artist.isNotEmpty() && (a.contains(artist) || artist.contains(a))
                val score = (if (titleMatch) 2 else 0) + (if (artistMatch) 2 else 0) +
                    (if (t == title) 1 else 0) - (duration?.let { d -> c.durationSec?.let { abs(it - d) } } ?: 0) * 0.1
                Triple(c, titleMatch || artistMatch, score)
            }
            .filter { it.second }
            .maxByOrNull { it.third }
            ?.first
    }

    /** 歌詞の頭に入っている、曲名や作詞・作曲などのクレジットの行を除く。 */
    fun dropCredits(lines: List<LyricLine>): List<LyricLine> {
        val credit = Regex("""^\s*(作词|作詞|作曲|编曲|編曲|词|詞|曲|制作人|制作|演唱|歌手|原唱|监制|混音|和声|吉他|贝斯|鼓|录音|母带|出品|发行|OP|SP|Lyrics|Lyricist|Composer|Arranger|Producer|Written by|Composed by)\s*[:：]""", RegexOption.IGNORE_CASE)
        val firstLyric = lines.indexOfFirst { l -> l.text.isNotBlank() && !credit.containsMatchIn(l.text) && !isTitleLine(l, lines) }
        if (firstLyric <= 0) return lines.filterNot { credit.containsMatchIn(it.text) }
        // 頭のほうのクレジットだけを除き、途中の行は残す
        return lines.drop(firstLyric).filterNot { credit.containsMatchIn(it.text) }
    }

    /** 「曲名 - アーティスト」の形の、0秒の行（KuGou の歌詞の1行目）。 */
    private fun isTitleLine(line: LyricLine, all: List<LyricLine>): Boolean =
        line === all.firstOrNull() && (line.timeMs ?: 0) == 0L && line.text.contains(" - ")

    fun durationText(sec: Int, songSec: Int?): String {
        val diff = songSec?.let { " （曲との差 ${abs(sec - it)}秒）" }.orEmpty()
        return "${sec / 60}:${(sec % 60).toString().padStart(2, '0')}$diff"
    }
}

private val lyricsJson = Json { ignoreUnknownKeys = true; isLenient = true }

private fun JsonElement?.obj() = this as? JsonObject
private fun JsonElement?.arr() = this as? JsonArray
private fun JsonObject.str(key: String) = (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
private fun JsonObject.num(key: String) = (this[key] as? JsonPrimitive)?.doubleOrNull

private const val BROWSER_UA = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36"

/**
 * KuGou（酷狗音乐）の歌詞。曲名とアーティスト名で曲を探し、その曲の同期歌詞（LRC）を取る。
 */
class KuGouLyrics(private val http: HttpClient) {

    suspend fun find(song: Song): Lyrics? {
        val title = LrcLib.cleanTitle(song.title)
        val artist = LyricsMatch.mainArtist(song.artists)
        val songSec = LrcLib.parseDurationSec(song.durationText)
        val search = getJson("https://mobileservice.kugou.com/api/v3/search/song") {
            parameter("version", 9108)
            parameter("plat", 0)
            parameter("pagesize", 10)
            parameter("showtype", 0)
            parameter("keyword", "$artist $title")
        } ?: return null
        val match = LyricsMatch.pick(song, parseSongs(search)) ?: return null
        val durationMs = (match.durationSec ?: songSec)?.let { it * 1000L }
        val lyricsSearch = getJson("https://lyrics.kugou.com/search") {
            parameter("ver", 1)
            parameter("man", "yes")
            parameter("client", "pc")
            parameter("keyword", "${match.artist} - ${match.title}")
            durationMs?.let { parameter("duration", it) }
            parameter("hash", match.id)
        }.obj() ?: return null
        val candidate = lyricsSearch["candidates"].arr()?.firstOrNull().obj() ?: return null
        val id = candidate.str("id") ?: return null
        val accessKey = candidate.str("accesskey") ?: return null
        val download = getJson("https://lyrics.kugou.com/download") {
            parameter("fmt", "lrc")
            parameter("id", id)
            parameter("accesskey", accessKey)
            parameter("ver", 1)
            parameter("client", "pc")
            parameter("charset", "utf8")
        }.obj() ?: return null
        val lrc = decodeContent(download.str("content") ?: return null) ?: return null
        val lines = LyricsMatch.dropCredits(LrcParser.parse(lrc))
        if (lines.none { it.text.isNotBlank() }) return null
        return Lyrics(
            lines = lines,
            synced = true,
            source = "KuGou",
            details = buildList {
                add("取得元" to "KuGou（酷狗音乐）")
                add("KuGou の登録" to "${match.title} / ${match.artist}")
                match.durationSec?.let { add("登録の長さ" to LyricsMatch.durationText(it, songSec)) }
            },
        )
    }

    private suspend fun getJson(url: String, params: io.ktor.client.request.HttpRequestBuilder.() -> Unit): JsonElement? {
        val response = http.get(url) {
            header("User-Agent", BROWSER_UA)
            params()
        }
        if (!response.status.isSuccess()) return null
        return lyricsJson.parseToJsonElement(response.bodyAsText().trimStart('﻿'))
    }

    companion object {
        fun parseSongs(search: JsonElement): List<LyricsCandidate> =
            search.obj()?.get("data").obj()?.get("info").arr().orEmpty().mapNotNull { e ->
                val o = e.obj() ?: return@mapNotNull null
                LyricsCandidate(
                    id = o.str("hash") ?: return@mapNotNull null,
                    title = o.str("songname").orEmpty(),
                    artist = o.str("singername").orEmpty(),
                    durationSec = o.num("duration")?.toInt(),
                )
            }

        @OptIn(ExperimentalEncodingApi::class)
        fun decodeContent(base64: String): String? =
            runCatching { Base64.decode(base64).decodeToString().trimStart('﻿') }.getOrNull()
    }
}

/**
 * lrc.red（https://lrc.red、無料の歌詞データベース）の歌詞。曲名とアーティスト名で探し、同期歌詞（LRC）を取る。
 * 利用条件：User-Agent にアプリ名と連絡先を入れること、歌詞を表示する所で lrc.red へのリンクを出すこと。
 */
class LrcRedLyrics(private val http: HttpClient) {

    suspend fun find(song: Song): Lyrics? {
        val title = LrcLib.cleanTitle(song.title)
        val artist = LyricsMatch.mainArtist(song.artists)
        val songSec = LrcLib.parseDurationSec(song.durationText)
        // 曲名とアーティスト名で探し、見つからなければ曲名だけで探す
        val match = listOf("$title $artist", title).firstNotNullOfOrNull { q ->
            val search = getText("https://lrc.red/search.json") { parameter("q", q) } ?: return@firstNotNullOfOrNull null
            LyricsMatch.pick(song, parseSongs(lyricsJson.parseToJsonElement(search)))
        } ?: return null
        val lrc = getText("https://lrc.red/s/${match.id}.lrc") ?: return null
        val lines = LyricsMatch.dropCredits(LrcParser.parse(lrc))
        if (lines.none { it.text.isNotBlank() }) return null
        val page = "https://lrc.red/s/${match.id}"
        return Lyrics(
            lines = lines,
            synced = true,
            source = "lrc.red",
            sourceUrl = page,
            details = buildList {
                add("取得元" to "lrc.red（$page）")
                add("lrc.red の登録" to "${match.title} / ${match.artist}")
                match.durationSec?.let { add("登録の長さ" to LyricsMatch.durationText(it, songSec)) }
            },
        )
    }

    private suspend fun getText(url: String, params: io.ktor.client.request.HttpRequestBuilder.() -> Unit = {}): String? {
        val response = http.get(url) {
            header("User-Agent", USER_AGENT)
            params()
        }
        if (!response.status.isSuccess()) return null
        return response.bodyAsText()
    }

    companion object {
        /** lrc.red の利用条件で求められている、アプリ名・リンク・連絡先。 */
        const val CONTACT_EMAIL = "104339108+jet1202@users.noreply.github.com"
        val USER_AGENT = "K-tune2 (https://github.com/jet1202/K-tune2" + (if (CONTACT_EMAIL.isNotEmpty()) "; $CONTACT_EMAIL" else "") + ")"

        fun parseSongs(search: JsonElement): List<LyricsCandidate> =
            search.obj()?.get("hits").arr().orEmpty().mapNotNull { e ->
                val o = e.obj() ?: return@mapNotNull null
                LyricsCandidate(
                    id = o.str("isrc") ?: return@mapNotNull null,
                    title = o.str("title").orEmpty(),
                    artist = o.str("artist").orEmpty(),
                    durationSec = o.num("duration")?.let { kotlin.math.round(it).toInt() },
                )
            }
    }
}
