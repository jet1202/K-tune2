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
)

/** LRC 形式（[mm:ss.xx]歌詞）を読み取る。 */
object LrcParser {
    private val timeTag = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")
    /** 単語ごとの時刻（拡張 LRC の <mm:ss.xx>）。行の中から取り除く。 */
    private val wordTag = Regex("""<\d{1,3}:\d{1,2}(?:[.:]\d{1,3})?>""")

    fun parse(lrc: String): List<LyricLine> {
        val lines = mutableListOf<LyricLine>()
        lrc.lineSequence().forEach { raw ->
            val tags = timeTag.findAll(raw).toList()
            if (tags.isEmpty()) return@forEach
            val text = raw.substring(tags.last().range.last + 1).replace(wordTag, "").replace(Regex("""\s+"""), " ").trim()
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

/**
 * LRCLIB（https://lrclib.net、誰でも使える無料の歌詞データベース）から歌詞を探す。
 * 曲名・アーティスト名・長さだけを送る。
 */
class LrcLib(private val http: HttpClient) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun find(song: Song): Lyrics? {
        val title = cleanTitle(song.title)
        val artist = song.artists.split(",", "、", "&", " x ", " feat.", " ft.").first().trim()
        val durationSec = parseDurationSec(song.durationText)

        // まず曲名・アーティスト・長さがぴったり合うものを探し、なければ検索する
        val exact = runCatching {
            request("https://lrclib.net/api/get") {
                parameter("track_name", title)
                parameter("artist_name", artist)
                song.album?.let { parameter("album_name", it) }
                durationSec?.let { parameter("duration", it) }
            } as? JsonObject
        }.getOrNull()
        val exactLyrics = exact?.toLyrics(durationSec)
        exactLyrics?.let { if (it.synced) return it }

        val results = runCatching {
            request("https://lrclib.net/api/search") {
                parameter("track_name", title)
                parameter("artist_name", artist)
            } as? JsonArray
        }.getOrNull().orEmpty().filterIsInstance<JsonObject>()

        // 長さが近いものを優先し、同期歌詞があるものを選ぶ
        val candidates = results
            .filter { r -> durationSec == null || r.num("duration")?.let { abs(it - durationSec) <= 5 } ?: true }
            .sortedBy { r -> durationSec?.let { d -> r.num("duration")?.let { abs(it - d) } } ?: 0.0 }
        candidates.firstNotNullOfOrNull { it.toLyrics(durationSec)?.takeIf { l -> l.synced } }?.let { return it }
        return exactLyrics ?: candidates.firstNotNullOfOrNull { it.toLyrics(durationSec) }
    }

    private suspend fun request(url: String, params: io.ktor.client.request.HttpRequestBuilder.() -> Unit): JsonElement? {
        val response = http.get(url) {
            header("User-Agent", "K-tune2 (https://github.com/jet1202/K-tune2)")
            params()
        }
        if (!response.status.isSuccess()) return null
        return json.parseToJsonElement(response.bodyAsText())
    }

    private fun JsonObject.toLyrics(durationSec: Int?): Lyrics? {
        if ((this["instrumental"] as? JsonPrimitive)?.contentOrNull == "true") return null
        val details = buildList {
            add("取得元" to "LRCLIB（lrclib.net）")
            val entry = listOfNotNull(str("trackName"), str("artistName")).joinToString(" / ")
            if (entry.isNotBlank()) add("LRCLIB の登録" to entry)
            str("albumName")?.let { add("登録のアルバム" to it) }
            num("duration")?.let { d ->
                val sec = d.toInt()
                val diff = durationSec?.let { " （曲との差 ${abs(sec - it)}秒）" }.orEmpty()
                add("登録の長さ" to "${sec / 60}:${(sec % 60).toString().padStart(2, '0')}$diff")
            }
            num("id")?.let { add("LRCLIB の ID" to it.toLong().toString()) }
        }
        str("syncedLyrics")?.let { lrc ->
            val lines = LrcParser.parse(lrc)
            if (lines.isNotEmpty()) return Lyrics(lines, synced = true, source = "LRCLIB", details = details)
        }
        str("plainLyrics")?.let { plain ->
            return Lyrics(plain.lines().map { LyricLine(null, it.trim()) }, synced = false, source = "LRCLIB", details = details)
        }
        return null
    }

    private fun JsonObject.str(key: String) = (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
    private fun JsonObject.num(key: String) = (this[key] as? JsonPrimitive)?.doubleOrNull

    companion object {
        /** 「(Official Video)」などの飾りを曲名から外す。 */
        fun cleanTitle(title: String): String =
            title.replace(Regex("""\s*[(\[【][^)\]】]*(official|video|mv|lyric|audio|music video|公式)[^)\]】]*[)\]】]""", RegexOption.IGNORE_CASE), "")
                .replace(Regex("""\s+(official\s+)?(music\s+)?video$""", RegexOption.IGNORE_CASE), "")
                .trim()
                .ifBlank { title }

        fun parseDurationSec(text: String?): Int? {
            val parts = text?.split(":")?.map { it.trim().toIntOrNull() ?: return null } ?: return null
            return parts.fold(0) { acc, n -> acc * 60 + n }.takeIf { it > 0 }
        }
    }
}
