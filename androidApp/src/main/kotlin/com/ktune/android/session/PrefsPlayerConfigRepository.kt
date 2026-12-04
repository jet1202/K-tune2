package com.ktune.android.session

import android.content.Context
import androidx.core.content.edit
import com.metrolist.innertubex.cipher.PlayerConfigRepository

/**
 * InnerTubeXが使う「暗号解読のヒント」（MetrolistGroup/faraday の登録データ）を端末に保存する。
 * Metrolistと同じ取得元・同じ仕組みで、次回起動時は保存済みのヒントをすぐ使える。
 */
class PrefsPlayerConfigRepository(context: Context) : PlayerConfigRepository {
    private val prefs = context.getSharedPreferences("player_config", Context.MODE_PRIVATE)

    override val enabled: Boolean = true
    override val sourceUrl: String = FARADAY_URL
    override val defaultSourceUrl: String = FARADAY_URL

    override var cachedJson: String
        get() = prefs.getString("json", "").orEmpty()
        set(value) = prefs.edit { putString("json", value) }

    override var cachedAtMs: Long
        get() = prefs.getLong("fetched_at", 0L)
        set(value) = prefs.edit { putLong("fetched_at", value) }

    override var cachedSourceUrl: String
        get() = prefs.getString("source_url", "").orEmpty()
        set(value) = prefs.edit { putString("source_url", value) }

    override var cachedEtag: String
        get() = prefs.getString("etag", "").orEmpty()
        set(value) = prefs.edit { putString("etag", value) }

    private companion object {
        const val FARADAY_URL =
            "https://raw.githubusercontent.com/MetrolistGroup/faraday/master/registry/player_configs.json"
    }
}
