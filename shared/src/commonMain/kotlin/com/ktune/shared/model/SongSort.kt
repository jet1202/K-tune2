package com.ktune.shared.model

import com.ktune.shared.i18n.Tr
import kotlinx.serialization.Serializable

/**
 * 曲の一覧の並べ方。[apply] には、追加した順（古いものが先）の一覧を渡す。
 */
@Serializable
enum class SongSort(private val labelTr: Tr) {
    Added(Tr("追加した順", "Date added", "تاريخ الإضافة", "Aldondato")),
    AddedReverse(Tr("追加した順（新しい順）", "Date added (newest first)", "تاريخ الإضافة (الأحدث أولًا)", "Aldondato (plej novaj unue)")),
    Title(Tr("曲名", "Title", "العنوان", "Titolo")),
    Artist(Tr("アーティスト", "Artist", "الفنان", "Artisto")),
    Duration(Tr("長さ（短い順）", "Length (shortest first)", "المدة (الأقصر أولًا)", "Daŭro (plej mallongaj unue)")),
    ;

    val label: String get() = labelTr.text

    fun apply(songs: List<Song>): List<Song> = when (this) {
        Added -> songs
        AddedReverse -> songs.reversed()
        Title -> songs.sortedWith(compareBy<Song> { it.title.lowercase() }.thenBy { it.artists.lowercase() })
        Artist -> songs.sortedWith(compareBy<Song> { it.artists.lowercase() }.thenBy { it.title.lowercase() })
        // 長さが分からない曲は最後
        Duration -> songs.sortedWith(compareBy(nullsLast()) { SongText.parseDurationSec(it.durationText) })
    }
}
