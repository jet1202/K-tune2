package com.ktune.desktop.storage

import com.ktune.shared.storage.KeyValueStore
import com.metrolist.innertubex.cipher.PlayerConfigRepository

/**
 * InnerTubeX が使う「暗号解読のヒント」（MetrolistGroup/faraday の登録データ）を保存する（Android 版と同じ取得元）。
 */
class FilePlayerConfigRepository(private val store: KeyValueStore) : PlayerConfigRepository {
    override val enabled: Boolean = true
    override val sourceUrl: String = FARADAY_URL
    override val defaultSourceUrl: String = FARADAY_URL

    override var cachedJson: String
        get() = store.getString("json").orEmpty()
        set(value) = store.putString("json", value)

    override var cachedAtMs: Long
        get() = store.getString("fetched_at")?.toLongOrNull() ?: 0L
        set(value) = store.putString("fetched_at", value.toString())

    override var cachedSourceUrl: String
        get() = store.getString("source_url").orEmpty()
        set(value) = store.putString("source_url", value)

    override var cachedEtag: String
        get() = store.getString("etag").orEmpty()
        set(value) = store.putString("etag", value)

    private companion object {
        const val FARADAY_URL =
            "https://raw.githubusercontent.com/MetrolistGroup/faraday/master/registry/player_configs.json"
    }
}
