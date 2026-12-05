package com.ktune.shared.model

/** 曲名・アーティスト名・長さの文字の扱い。歌詞や同じ曲の別の版を探すときに使う。 */
object SongText {
    private val decoration =
        Regex("""\s*[(\[【][^)\]】]*(official|video|mv|lyric|audio|music video|公式)[^)\]】]*[)\]】]""", RegexOption.IGNORE_CASE)
    private val videoSuffix = Regex("""\s+(official\s+)?(music\s+)?video$""", RegexOption.IGNORE_CASE)
    private val artistSeparators = arrayOf(",", "、", "&", " x ", " X ", " feat.", " ft.", " with ")

    /** 「(Official Video)」などの飾りを曲名から外す。 */
    fun cleanTitle(title: String): String =
        title.replace(decoration, "").replace(videoSuffix, "").trim().ifBlank { title }

    /** アーティスト名のうち、最初の1人。 */
    fun mainArtist(artists: String): String = artists.split(*artistSeparators).first().trim()

    /** 「4:56」「1:02:03」を秒にする。読めなければ null。 */
    fun parseDurationSec(text: String?): Int? {
        val parts = text?.split(":")?.map { it.trim().toIntOrNull() ?: return null } ?: return null
        return parts.fold(0) { acc, n -> acc * 60 + n }.takeIf { it > 0 }
    }

    /** 秒を「4:56」の形にする。 */
    fun formatDuration(seconds: Long): String = "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
}
