package com.ktune.shared.storage

import com.ktune.shared.model.CollectionKind
import com.ktune.shared.model.MusicItem
import com.ktune.shared.util.decodeOrNull
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

@Serializable
private data class SharedEntry(
    val browseId: String,
    val title: String,
    val subtitle: String,
    val thumbnailUrl: String?,
)

/**
 * URL から取り込んだ、他の人の YouTube のプレイリスト（ライブラリの「共有」）。
 * 曲は保存せず、開くたびに YouTube から読み込むので、元のプレイリストの変更がそのまま反映される。
 * 保存するのは一覧に出す名前・画像だけで、開いたときや引っ張って更新したときに新しくする。
 */
class SharedPlaylistStore(private val store: KeyValueStore) {
    private val json = Json { ignoreUnknownKeys = true }
    private val _playlists = MutableStateFlow(load())
    val playlists: StateFlow<List<MusicItem.CollectionItem>> = _playlists.asStateFlow()

    fun contains(browseId: String): Boolean = _playlists.value.any { it.browseId == browseId }

    /** 先頭に追加する。すでにあれば、名前などを新しくして先頭に移す。 */
    fun add(item: MusicItem.CollectionItem) =
        save(listOf(item.copy(kind = CollectionKind.Playlist)) + _playlists.value.filterNot { it.browseId == item.browseId })

    fun remove(browseId: String) = save(_playlists.value.filterNot { it.browseId == browseId })

    /** 名前・説明・画像を新しくする（並びは変えない）。登録していなければ何もしない。 */
    fun refresh(browseId: String, title: String, subtitle: String, thumbnailUrl: String?) {
        val current = _playlists.value
        val old = current.firstOrNull { it.browseId == browseId } ?: return
        val updated = old.copy(
            title = title.ifBlank { old.title },
            subtitle = subtitle.ifBlank { old.subtitle },
            thumbnailUrl = thumbnailUrl ?: old.thumbnailUrl,
        )
        if (updated != old) save(current.map { if (it.browseId == browseId) updated else it })
    }

    private fun save(list: List<MusicItem.CollectionItem>) {
        _playlists.value = list
        store.putString(KEY, json.encodeToString(ListSerializer(SharedEntry.serializer()), list.map { SharedEntry(it.browseId, it.title, it.subtitle, it.thumbnailUrl) }))
    }

    private fun load(): List<MusicItem.CollectionItem> =
        json.decodeOrNull(ListSerializer(SharedEntry.serializer()), store.getString(KEY)).orEmpty()
            .map { MusicItem.CollectionItem(it.browseId, it.title, it.subtitle, it.thumbnailUrl, CollectionKind.Playlist) }
            // 保存した中身に同じものが2つあると、一覧のキーが重なって落ちるので、読むときに1つにする
            .distinctBy { it.browseId }

    private companion object {
        const val KEY = "shared_playlists"
    }
}
