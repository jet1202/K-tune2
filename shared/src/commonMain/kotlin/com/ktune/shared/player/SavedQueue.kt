package com.ktune.shared.player

import com.ktune.shared.model.Song
import com.ktune.shared.storage.KeyValueStore
import com.ktune.shared.util.decodeOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** アプリを閉じる前の再生キューと、再生していた曲・位置。次に起動したときに戻す。 */
data class SavedQueue(
    val songs: List<Song>,
    val index: Int,
    val positionMs: Long,
    val repeatOne: Boolean = false,
)

@Serializable
private data class SavedPosition(
    val index: Int,
    val positionMs: Long,
    val repeatOne: Boolean = false,
)

/**
 * 再生キューの保存先。曲の一覧はキューが変わったときだけ、再生位置はこまめに書く
 * （曲の数が多いと一覧の書き込みが重いので、分けて保存する）。
 */
class QueueStore(private val store: KeyValueStore) {
    private val json = Json { ignoreUnknownKeys = true }

    fun saveSongs(songs: List<Song>) {
        store.putString(KEY_SONGS, if (songs.isEmpty()) null else json.encodeToString(ListSerializer(Song.serializer()), songs))
    }

    fun savePosition(index: Int, positionMs: Long, repeatOne: Boolean) {
        store.putString(KEY_POSITION, json.encodeToString(SavedPosition.serializer(), SavedPosition(index, positionMs.coerceAtLeast(0), repeatOne)))
    }

    /** 保存したキュー。なければ（または壊れていれば）null。 */
    fun load(): SavedQueue? {
        val songs = json.decodeOrNull(ListSerializer(Song.serializer()), store.getString(KEY_SONGS))
            ?.takeIf { it.isNotEmpty() } ?: return null
        val position = json.decodeOrNull(SavedPosition.serializer(), store.getString(KEY_POSITION))
        val index = position?.index?.takeIf { it in songs.indices }
        return SavedQueue(
            songs = songs,
            index = index ?: 0,
            // 曲の位置がおかしいときは、位置も頭に戻す
            positionMs = if (index != null) position.positionMs.coerceAtLeast(0) else 0,
            repeatOne = position?.repeatOne == true,
        )
    }

    private companion object {
        const val KEY_SONGS = "queue_songs"
        const val KEY_POSITION = "queue_position"
    }
}
