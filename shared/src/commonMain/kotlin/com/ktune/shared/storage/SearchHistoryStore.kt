package com.ktune.shared.storage

import com.ktune.shared.util.decodeOrNull
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/** 検索した言葉の履歴。新しいものが先頭で、[MAX] 件まで残す。 */
class SearchHistoryStore(private val store: KeyValueStore) {
    private val json = Json { ignoreUnknownKeys = true }
    private val _queries = MutableStateFlow(load())
    val queries: StateFlow<List<String>> = _queries.asStateFlow()

    /** 先頭に追加する。同じ言葉（大文字・小文字の違いは同じとみなす）があれば先頭に移す。 */
    fun add(query: String) {
        val q = query.trim()
        if (q.isEmpty()) return
        save((listOf(q) + _queries.value.filterNot { it.equals(q, ignoreCase = true) }).take(MAX))
    }

    fun remove(query: String) = save(_queries.value.filterNot { it == query })

    fun clear() = save(emptyList())

    private fun save(list: List<String>) {
        _queries.value = list
        store.putString(KEY, json.encodeToString(ListSerializer(String.serializer()), list))
    }

    private fun load(): List<String> =
        json.decodeOrNull(ListSerializer(String.serializer()), store.getString(KEY)).orEmpty()
            // 保存した中身に同じ言葉が2つあると、一覧のキーが重なって落ちるので、読むときに1つにする
            .distinctBy { it.lowercase() }

    companion object {
        const val MAX = 30

        /** [history] のうち [input] で始まるもの、次に含むもの。[input] が空ならすべて。入力と同じ言葉は除く。 */
        fun matching(history: List<String>, input: String): List<String> {
            val q = input.trim()
            if (q.isEmpty()) return history
            val all = history.filterNot { it.equals(q, ignoreCase = true) }
            val prefix = all.filter { it.startsWith(q, ignoreCase = true) }
            return prefix + all.filter { it !in prefix && it.contains(q, ignoreCase = true) }
        }
        private const val KEY = "search_history"
    }
}
