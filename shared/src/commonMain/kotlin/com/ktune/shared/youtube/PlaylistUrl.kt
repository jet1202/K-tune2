package com.ktune.shared.youtube

/**
 * 共有された YouTube / YouTube Music のプレイリスト・ミックスリストの URL。
 * [videoId] は、ミックスリストの URL に付いている元の曲（あれば）。
 */
data class PlaylistRef(val playlistId: String, val videoId: String? = null) {
    /**
     * ミックスリスト（曲から自動で作られるリスト）か。ふつうのプレイリストのようには開けないので、再生キューとして取る。
     * RDCLAK… は YouTube Music の公式プレイリストで、ふつうのプレイリストとして開ける。
     */
    val isMix: Boolean get() = playlistId.startsWith("RD") && !playlistId.startsWith("RDCLAK")
}

/** ミックスリストから取り込む曲の上限（ミックスリストは続きが尽きないことがある）。 */
const val MAX_MIX_SONGS = 100

object PlaylistUrl {
    private val idPattern = Regex("^[A-Za-z0-9_-]{10,}$")
    private val hosts = setOf("youtube.com", "www.youtube.com", "m.youtube.com", "music.youtube.com", "youtu.be", "www.youtu.be")

    /**
     * URL（または ID だけ）から、プレイリストを読み取る。プレイリストの URL でなければ null。
     * 例：music.youtube.com/playlist?list=PL…、youtube.com/watch?v=…&list=RD…、youtu.be/…?list=…、PL…
     */
    fun parse(text: String): PlaylistRef? {
        val input = text.trim()
        if (input.isEmpty()) return null
        // ID だけを貼った場合（browseId の VL も外す）
        if (' ' !in input && '/' !in input && '?' !in input && '=' !in input) {
            val id = input.removePrefix("VL")
            return if (idPattern.matches(id)) PlaylistRef(id) else null
        }
        val withoutScheme = input.substringAfter("://", input)
        val host = withoutScheme.substringBefore('/').substringBefore('?').substringBefore('#').lowercase()
        if (host !in hosts) return null
        val path = withoutScheme.drop(host.length).substringBefore('?').substringBefore('#')
        val params = withoutScheme.substringAfter('?', "").substringBefore('#').split('&')
            .mapNotNull { p -> p.split('=', limit = 2).takeIf { it.size == 2 }?.let { it[0] to it[1] } }
            .toMap()
        val list = params["list"]?.takeIf { idPattern.matches(it) } ?: return null
        val video = params["v"] ?: if (host.endsWith("youtu.be")) path.trim('/').takeIf { it.isNotEmpty() } else null
        return PlaylistRef(list, video?.takeIf { idPattern.matches(it) })
    }
}
