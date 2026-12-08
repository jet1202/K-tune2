package com.ktune.shared.settings

import com.ktune.shared.i18n.tr
import kotlinx.serialization.Serializable

/** 取得元の並び順の1項目。上にあるものから順に試す。 */
@Serializable
data class SourceEntry(val id: String, val enabled: Boolean = true)

/**
 * 曲の音声を返すアドオン（ユーザーが URL を登録する外部のサーバー）。
 * 呼び出し方は [SongAddonSpec] を参照。
 */
@Serializable
data class SongAddon(val id: String, val name: String, val url: String)

/** 取得元の ID と、画面に出す名前。 */
object SourceIds {
    const val LRCLIB = "lrclib"
    const val YT_MUSIC = "ytmusic"
    const val YOUTUBE = "youtube"
    const val KUGOU = "kugou"
    const val LRC_RED = "lrcred"
    private const val ADDON_PREFIX = "addon:"

    fun addon(addonId: String) = ADDON_PREFIX + addonId
    fun addonIdOf(id: String): String? = id.takeIf { it.startsWith(ADDON_PREFIX) }?.removePrefix(ADDON_PREFIX)

    val lyricsBuiltins = listOf(LRCLIB, YT_MUSIC, LRC_RED, KUGOU)
    val songBuiltins = listOf(YT_MUSIC, YOUTUBE)

    fun lyricsLabel(id: String): String = when (id) {
        LRCLIB -> "LRCLIB"
        YT_MUSIC -> "YouTube Music"
        KUGOU -> "KuGou"
        LRC_RED -> "lrc.red"
        else -> id
    }

    fun lyricsDescription(id: String): String = when (id) {
        LRCLIB -> tr("lrclib.net。再生位置に合わせて流れる同期歌詞が多い", "lrclib.net. Mostly synced lyrics that follow playback")
        YT_MUSIC -> tr("YouTube Music の歌詞タブ。同期はしない", "The YouTube Music lyrics tab. Not synced")
        KUGOU -> tr("酷狗音乐（中国の音楽サービス）。アジアの曲の同期歌詞が多い", "酷狗音乐 (a Chinese music service). Many synced lyrics for Asian songs")
        LRC_RED -> tr("lrc.red。単語ごとに時刻の付いた、正確な同期歌詞が多い", "lrc.red. Many precise synced lyrics with word-level timing")
        else -> ""
    }
}

/** アドオンの呼び出し方（設定画面の説明にも使う）。 */
object SongAddonSpec {
    val HELP: String get() = tr("URL の中の {videoId} {title} {artist} {album} {duration}（秒）が曲の情報に置き換わります。", "{videoId} {title} {artist} {album} {duration} (seconds) in the URL are replaced with the song's details. ") +
        tr("どれも書かなければ、URL の後ろに ?videoId=…&title=… の形で付けます。\n", "If none are present, they are appended as ?videoId=…&title=….\n") +
        tr("サーバーは、音声ファイルそのもの（Content-Type: audio/…）か、", "The server returns either the audio file itself (Content-Type: audio/…) or ") +
        tr("JSON {\"url\": \"音声のURL\", \"mimeType\": \"audio/webm\", \"headers\": {…}, \"loudnessDb\": -3.5} を返します（url 以外は省略可）。", "JSON {\"url\": \"audio URL\", \"mimeType\": \"audio/webm\", \"headers\": {…}, \"loudnessDb\": -3.5} (everything except url is optional). ") +
        tr("見つからないときは 404 を返すと、次の取得元を試します。", "Return 404 when not found, and the next source will be tried.")
}

/** 保存された並び順に、新しく増えた取得元を足し、消えたものを除く。 */
fun normalizeSources(saved: List<SourceEntry>, known: List<String>): List<SourceEntry> {
    val kept = saved.filter { it.id in known }.distinctBy { it.id }
    return kept + known.filter { id -> kept.none { it.id == id } }.map { SourceEntry(it) }
}

val Settings.lyricsSourceOrder: List<SourceEntry>
    get() = normalizeSources(lyricsSources, SourceIds.lyricsBuiltins)

val Settings.songSourceOrder: List<SourceEntry>
    get() = normalizeSources(songSources, SourceIds.songBuiltins + songAddons.map { SourceIds.addon(it.id) })

fun Settings.songSourceLabel(id: String): String = when (id) {
    SourceIds.YT_MUSIC -> tr("YouTube Music（音源）", "YouTube Music (audio)")
    SourceIds.YOUTUBE -> tr("YouTube（MV）", "YouTube (MV)")
    else -> SourceIds.addonIdOf(id)?.let { aid -> songAddons.firstOrNull { it.id == aid }?.name?.let { tr("アドオン: $it", "Add-on: $it") } } ?: id
}

fun songSourceDescription(id: String): String = when (id) {
    SourceIds.YT_MUSIC -> tr("公式の音源（曲）。MV の曲は、同じ曲の音源版を探して再生", "Official audio. For MVs, finds and plays the audio version of the same song")
    SourceIds.YOUTUBE -> tr("ミュージックビデオの音声。音源版の曲は、同じ曲の MV を探して再生", "Music video audio. For audio tracks, finds and plays the MV of the same song")
    else -> tr("ユーザーが登録した URL から取得", "Fetched from a URL you registered")
}
