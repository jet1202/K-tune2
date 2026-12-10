package com.ktune.shared.ui

import com.ktune.shared.model.Song

/**
 * 一覧（LazyColumn）の行のキーにする文字列。キーは一覧の中で重なってはいけないので、
 * 同じ [ids] が何回出てきても「id#1」「id#2」…と別のキーにする。前の行が変わらなければ、キーも変わらない。
 */
internal fun occurrenceKeys(ids: List<String>): List<String> {
    val seen = HashMap<String, Int>()
    return ids.map { id ->
        val n = (seen[id] ?: 0) + 1
        seen[id] = n
        "$id#$n"
    }
}

/** プレイリストの1行。[key] は同じ曲が何回入っていても重ならない。 */
data class PlaylistRow(val key: String, val song: Song, val setVideoId: String? = null)

/** 曲と、プレイリストの中での曲の ID（同じ並び）から行を作る。ID があればそれを、無ければ曲の ID をキーのもとにする。 */
internal fun playlistRows(songs: List<Song>, setVideoIds: List<String?> = emptyList()): List<PlaylistRow> {
    val keys = occurrenceKeys(songs.mapIndexed { i, s -> setVideoIds.getOrNull(i) ?: s.videoId })
    return songs.mapIndexed { i, s -> PlaylistRow(keys[i], s, setVideoIds.getOrNull(i)) }
}
