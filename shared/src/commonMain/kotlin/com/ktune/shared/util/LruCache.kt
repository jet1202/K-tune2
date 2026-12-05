package com.ktune.shared.util

/**
 * 最近使ったものだけを [maxSize] 件まで覚えておく入れ物。あふれたら、いちばん長く使っていないものから消す。
 * 値には null も入れられる（「見つからなかった」ことも覚えておくため）。スレッドセーフではない。
 */
class LruCache<K, V>(private val maxSize: Int) {
    init {
        require(maxSize > 0)
    }

    private val map = LinkedHashMap<K, V>()

    val size: Int get() = map.size

    operator fun contains(key: K): Boolean = key in map

    /** 値を返す（無ければ null）。使ったものとして順番を後ろに回す。 */
    operator fun get(key: K): V? {
        if (key !in map) return null
        @Suppress("UNCHECKED_CAST")
        val value = map.remove(key) as V
        map[key] = value
        return value
    }

    operator fun set(key: K, value: V) {
        map.remove(key)
        map[key] = value
        while (map.size > maxSize) map.remove(map.keys.first())
    }

    inline fun getOrPut(key: K, create: () -> V): V {
        if (key in this) {
            @Suppress("UNCHECKED_CAST")
            return get(key) as V
        }
        return create().also { set(key, it) }
    }

    fun removeIf(predicate: (K) -> Boolean) {
        map.keys.removeAll(predicate)
    }

    fun clear() = map.clear()
}
