package com.ktune.shared.storage

/** 設定やピン止めなど、小さなデータの保存先。Androidでは SharedPreferences で実装する。 */
interface KeyValueStore {
    fun getString(key: String): String?
    fun putString(key: String, value: String?)
}

/** テストやPC版の仮実装用。アプリを閉じると消える。 */
class InMemoryKeyValueStore : KeyValueStore {
    private val map = mutableMapOf<String, String>()
    override fun getString(key: String): String? = map[key]
    override fun putString(key: String, value: String?) {
        if (value == null) map.remove(key) else map[key] = value
    }
}
