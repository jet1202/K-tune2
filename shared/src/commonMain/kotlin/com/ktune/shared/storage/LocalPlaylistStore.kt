package com.ktune.shared.storage

import com.ktune.shared.model.Song
import com.ktune.shared.util.decodeOrNull
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlin.time.Clock

/** アプリ内で作ったプレイリスト。YouTube Music のアカウントには保存しない。 */
@Serializable
data class LocalPlaylist(
    val id: String,
    val name: String,
    val songs: List<Song> = emptyList(),
    val createdAtEpochMs: Long = 0,
)

/** アプリ内のプレイリストの保存先。新しく作ったものが先頭。 */
class LocalPlaylistStore(private val store: KeyValueStore) {
    private val json = Json { ignoreUnknownKeys = true }
    private val _playlists = MutableStateFlow(load())
    val playlists: StateFlow<List<LocalPlaylist>> = _playlists.asStateFlow()

    fun get(id: String): LocalPlaylist? = _playlists.value.firstOrNull { it.id == id }

    /** プレイリストを作り、その ID を返す。 */
    fun create(name: String, songs: List<Song> = emptyList()): String {
        val now = Clock.System.now().toEpochMilliseconds()
        var id = "local-$now"
        while (get(id) != null) id += "x"
        save(listOf(LocalPlaylist(id, name.trim(), songs.distinctBy { it.videoId }, now)) + _playlists.value)
        return id
    }

    fun rename(id: String, name: String) = edit(id) { it.copy(name = name.trim()) }

    fun delete(id: String) = save(_playlists.value.filterNot { it.id == id })

    /** 曲を末尾に足す。すでに入っている曲は足さない。@return 実際に足した曲数 */
    fun addSongs(id: String, songs: List<Song>): Int {
        var added = 0
        edit(id) { p ->
            val existing = p.songs.mapTo(HashSet()) { it.videoId }
            val fresh = songs.distinctBy { it.videoId }.filterNot { it.videoId in existing }
            added = fresh.size
            p.copy(songs = p.songs + fresh)
        }
        return added
    }

    fun removeAt(id: String, index: Int) = edit(id) { p ->
        if (index in p.songs.indices) p.copy(songs = p.songs.toMutableList().apply { removeAt(index) }) else p
    }

    fun move(id: String, from: Int, to: Int) = edit(id) { p ->
        if (from in p.songs.indices && to in p.songs.indices) p.copy(songs = p.songs.toMutableList().apply { add(to, removeAt(from)) }) else p
    }

    private fun edit(id: String, transform: (LocalPlaylist) -> LocalPlaylist) =
        save(_playlists.value.map { if (it.id == id) transform(it) else it })

    private fun save(list: List<LocalPlaylist>) {
        _playlists.value = list
        store.putString(KEY, json.encodeToString(list))
    }

    private fun load(): List<LocalPlaylist> =
        json.decodeOrNull(ListSerializer(LocalPlaylist.serializer()), store.getString(KEY)).orEmpty()
            // 保存した中身に同じ ID が2つあると、一覧のキーが重なって落ちるので、読むときに1つにする
            .distinctBy { it.id }

    private companion object {
        const val KEY = "local_playlists"
    }
}
