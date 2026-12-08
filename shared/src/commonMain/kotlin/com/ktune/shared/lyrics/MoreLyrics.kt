package com.ktune.shared.lyrics

import com.ktune.shared.AppInfo
import com.ktune.shared.i18n.tr
import com.ktune.shared.model.Song
import com.ktune.shared.model.SongMatch
import com.ktune.shared.model.SongText
import com.ktune.shared.util.doubleOrNull
import com.ktune.shared.util.stringOrNull
import io.ktor.client.HttpClient
import io.ktor.client.request.parameter
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.math.abs
import kotlin.math.round

/** 歌詞サービスの検索結果の1曲。 */
data class LyricsCandidate(val id: String, val title: String, val artist: String, val durationSec: Int?)

/** 検索結果から、再生中の曲と同じ曲を選ぶための共通の処理。 */
object LyricsMatch {
    private const val MAX_DURATION_DIFF_SEC = 6
    private val ignoredChars = Regex("""[\s\p{Punct}・、。「」『』（）()\[\]【】〜~]""")
    private val credit = Regex(
        """^\s*(作词|作詞|作曲|编曲|編曲|词|詞|曲|制作人|制作|演唱|歌手|原唱|监制|混音|和声|吉他|贝斯|鼓|录音|母带|出品|发行|OP|SP|Lyrics|Lyricist|Composer|Arranger|Producer|Written by|Composed by)\s*[:：]""",
        RegexOption.IGNORE_CASE,
    )

    fun norm(s: String): String = s.lowercase().replace(ignoredChars, "")

    /**
     * いちばん合う候補。長さが分かっていれば近いもの（差が [MAX_DURATION_DIFF_SEC] 秒以内）だけを使い、
     * 曲名かアーティスト名のどちらかは合っていること。元の曲名にないバージョン表記（インスト・ライブなど）が付いたものは使わない。
     */
    fun pick(song: Song, candidates: List<LyricsCandidate>): LyricsCandidate? {
        val title = norm(SongText.cleanTitle(song.title))
        val artist = norm(SongText.mainArtist(song.artists))
        val duration = SongText.parseDurationSec(song.durationText)
        return candidates
            .filterNot { c -> SongMatch.hasExtraVersion(song.title, c.title) }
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
        val firstLyric = lines.indexOfFirst { l -> l.text.isNotBlank() && !credit.containsMatchIn(l.text) && !isTitleLine(l, lines) }
        if (firstLyric <= 0) return lines.filterNot { credit.containsMatchIn(it.text) }
        // 頭のほうのクレジットだけを除き、途中の行は残す
        return lines.drop(firstLyric).filterNot { credit.containsMatchIn(it.text) }
    }

    /** 「曲名 - アーティスト」の形の、0秒の行（KuGou の歌詞の1行目）。 */
    private fun isTitleLine(line: LyricLine, all: List<LyricLine>): Boolean =
        line === all.firstOrNull() && (line.timeMs ?: 0) == 0L && line.text.contains(" - ")

    /** 歌詞サービスに登録された長さ。曲の長さが分かれば、その差も添える。 */
    fun durationText(sec: Int, songSec: Int?): String {
        val diff = songSec?.let { tr(" （曲との差 ${abs(sec - it)}秒）", " (${abs(sec - it)}s off from the song)", " (فرق ${abs(sec - it)} ث عن الأغنية)", " (${abs(sec - it)} s for de la kanto)") }.orEmpty()
        return SongText.formatDuration(sec.toLong()) + diff
    }

    /** 同期歌詞（LRC）から、クレジットを除いた歌詞を作る。中身がなければ null。 */
    internal fun syncedLyrics(lrc: String, source: String, sourceUrl: String? = null, details: List<Pair<String, String>>): Lyrics? {
        val lines = dropCredits(LrcParser.parse(lrc))
        if (lines.none { it.text.isNotBlank() }) return null
        return Lyrics(lines = lines, synced = true, source = source, details = details, sourceUrl = sourceUrl)
    }
}

private fun JsonElement?.obj() = this as? JsonObject
private fun JsonElement?.arr() = this as? JsonArray

private const val BROWSER_UA = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36"

/**
 * KuGou（酷狗音乐）の歌詞。曲名とアーティスト名で曲を探し、その曲の同期歌詞（LRC）を取る。
 */
class KuGouLyrics(private val http: HttpClient) {

    suspend fun find(song: Song): Lyrics? {
        val title = SongText.cleanTitle(song.title)
        val artist = SongText.mainArtist(song.artists)
        val songSec = SongText.parseDurationSec(song.durationText)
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
        val id = candidate.stringOrNull("id") ?: return null
        val accessKey = candidate.stringOrNull("accesskey") ?: return null
        val download = getJson("https://lyrics.kugou.com/download") {
            parameter("fmt", "lrc")
            parameter("id", id)
            parameter("accesskey", accessKey)
            parameter("ver", 1)
            parameter("client", "pc")
            parameter("charset", "utf8")
        }.obj() ?: return null
        val lrc = decodeContent(download.stringOrNull("content") ?: return null) ?: return null
        return LyricsMatch.syncedLyrics(
            lrc,
            source = "KuGou",
            details = buildList {
                add(tr("取得元", "Source", "المصدر", "Fonto") to tr("KuGou（酷狗音乐）", "KuGou (酷狗音乐)", "KuGou (酷狗音乐)", "KuGou (酷狗音乐)"))
                add(tr("KuGou の登録", "KuGou entry", "إدخال KuGou", "Ero en KuGou") to "${match.title} / ${match.artist}")
                match.durationSec?.let { add(tr("登録の長さ", "Listed length", "المدة المسجّلة", "Registrita daŭro") to LyricsMatch.durationText(it, songSec)) }
            },
        )
    }

    private suspend fun getJson(url: String, params: io.ktor.client.request.HttpRequestBuilder.() -> Unit): JsonElement? =
        http.getTextOrNull(url, BROWSER_UA, params)?.let(lyricsJson::parseToJsonElement)

    companion object {
        fun parseSongs(search: JsonElement): List<LyricsCandidate> =
            search.obj()?.get("data").obj()?.get("info").arr().orEmpty().mapNotNull { e ->
                val o = e.obj() ?: return@mapNotNull null
                LyricsCandidate(
                    id = o.stringOrNull("hash") ?: return@mapNotNull null,
                    title = o.stringOrNull("songname").orEmpty(),
                    artist = o.stringOrNull("singername").orEmpty(),
                    durationSec = o.doubleOrNull("duration")?.toInt(),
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
        val title = SongText.cleanTitle(song.title)
        val artist = SongText.mainArtist(song.artists)
        val songSec = SongText.parseDurationSec(song.durationText)
        // 曲名とアーティスト名で探し、見つからなければ曲名だけで探す
        val match = listOf("$title $artist", title).firstNotNullOfOrNull { q ->
            val search = getText("https://lrc.red/search.json") { parameter("q", q) } ?: return@firstNotNullOfOrNull null
            LyricsMatch.pick(song, parseSongs(lyricsJson.parseToJsonElement(search)))
        } ?: return null
        val lrc = getText("https://lrc.red/s/${match.id}.lrc") ?: return null
        val page = "https://lrc.red/s/${match.id}"
        return LyricsMatch.syncedLyrics(
            lrc,
            source = "lrc.red",
            sourceUrl = page,
            details = buildList {
                add(tr("取得元", "Source", "المصدر", "Fonto") to tr("lrc.red（$page）", "lrc.red ($page)", "lrc.red ($page)", "lrc.red ($page)"))
                add(tr("lrc.red の登録", "lrc.red entry", "إدخال lrc.red", "Ero en lrc.red") to "${match.title} / ${match.artist}")
                match.durationSec?.let { add(tr("登録の長さ", "Listed length", "المدة المسجّلة", "Registrita daŭro") to LyricsMatch.durationText(it, songSec)) }
            },
        )
    }

    private suspend fun getText(url: String, params: io.ktor.client.request.HttpRequestBuilder.() -> Unit = {}): String? =
        http.getTextOrNull(url, AppInfo.USER_AGENT_WITH_CONTACT, params)

    companion object {
        fun parseSongs(search: JsonElement): List<LyricsCandidate> =
            search.obj()?.get("hits").arr().orEmpty().mapNotNull { e ->
                val o = e.obj() ?: return@mapNotNull null
                LyricsCandidate(
                    id = o.stringOrNull("isrc") ?: return@mapNotNull null,
                    title = o.stringOrNull("title").orEmpty(),
                    artist = o.stringOrNull("artist").orEmpty(),
                    durationSec = o.doubleOrNull("duration")?.let { round(it).toInt() },
                )
            }
    }
}
