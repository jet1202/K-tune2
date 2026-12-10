package com.ktune.shared.model

import com.ktune.shared.i18n.Tr
import kotlinx.serialization.Serializable

/**
 * 曲の一覧の並べ方。[apply] には、元の並び（プレイリストなら YouTube Music やアプリで並べてある順、
 * ダウンロードした曲なら追加した順で古いものが先）の一覧を渡す。
 */
@Serializable
enum class SongSort(private val labelTr: Tr) {
    /** プレイリストに並べてある順（手で並べ替えた結果）。 */
    Default(Tr("デフォルト", "Default", "الافتراضي", "Defaŭlta")),
    DefaultReverse(Tr("デフォルトの逆順", "Default (reversed)", "الافتراضي (معكوس)", "Defaŭlta (inversa)")),
    Added(Tr("追加した順", "Date added", "تاريخ الإضافة", "Aldondato")),
    AddedReverse(Tr("追加した順（新しい順）", "Date added (newest first)", "تاريخ الإضافة (الأحدث أولًا)", "Aldondato (plej novaj unue)")),
    Title(Tr("曲名", "Title", "العنوان", "Titolo")),
    Artist(Tr("アーティスト", "Artist", "الفنان", "Artisto")),
    Duration(Tr("長さ（短い順）", "Length (shortest first)", "المدة (الأقصر أولًا)", "Daŭro (plej mallongaj unue)")),
    ;

    val label: String get() = labelTr.text

    fun apply(songs: List<Song>): List<Song> = applyBy(songs) { it }

    /** 曲を持つ行（プレイリストの1行など）を、[song] で取り出した曲で並べる。 */
    fun <T> applyBy(items: List<T>, song: (T) -> Song): List<T> = when (this) {
        Default, Added -> items
        DefaultReverse, AddedReverse -> items.reversed()
        Title -> items.sortedWith(compareBy<T> { song(it).title.lowercase() }.thenBy { song(it).artists.lowercase() })
        Artist -> items.sortedWith(compareBy<T> { song(it).artists.lowercase() }.thenBy { song(it).title.lowercase() })
        // 長さが分からない曲は最後
        Duration -> items.sortedWith(compareBy(nullsLast()) { SongText.parseDurationSec(song(it).durationText) })
    }

    /** プレイリストの選択肢に直す（以前の版で保存した「追加した順」は「デフォルト」として扱う）。 */
    fun forPlaylist(): SongSort = when (this) {
        Added -> Default
        AddedReverse -> DefaultReverse
        else -> this
    }

    companion object {
        /** プレイリストの並べ方。手で並べ替えられるので、追加した順ではなく「デフォルト」（並べてある順）。 */
        val playlistOptions = listOf(Default, DefaultReverse, Title, Artist, Duration)
        /** ダウンロードした曲の並べ方。 */
        val downloadOptions = listOf(Added, AddedReverse, Title, Artist, Duration)
    }
}
