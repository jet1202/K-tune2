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
private data class PinnedEntry(
    val browseId: String,
    val title: String,
    val subtitle: String,
    val thumbnailUrl: String?,
    val kind: CollectionKind,
)

/** ピン止めしたプレイリスト・アルバム。ライブラリの先頭に表示する。 */
class PinStore(private val store: KeyValueStore) {
    private val json = Json { ignoreUnknownKeys = true }
    private val _pins = MutableStateFlow(load())
    val pins: StateFlow<List<MusicItem.CollectionItem>> = _pins.asStateFlow()

    fun toggle(item: MusicItem.CollectionItem) {
        val current = _pins.value
        val next = if (current.any { it.browseId == item.browseId }) {
            current.filterNot { it.browseId == item.browseId }
        } else {
            listOf(item) + current
        }
        _pins.value = next
        store.putString(KEY, json.encodeToString(next.map { PinnedEntry(it.browseId, it.title, it.subtitle, it.thumbnailUrl, it.kind) }))
    }

    private fun load(): List<MusicItem.CollectionItem> =
        json.decodeOrNull(ListSerializer(PinnedEntry.serializer()), store.getString(KEY)).orEmpty()
            .map { MusicItem.CollectionItem(it.browseId, it.title, it.subtitle, it.thumbnailUrl, it.kind) }
            // 保存した中身に同じものが2つあると、一覧のキーが重なって落ちるので、読むときに1つにする
            .distinctBy { it.browseId }

    private companion object {
        const val KEY = "pinned_collections"
    }
}
