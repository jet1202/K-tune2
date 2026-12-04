package com.ktune.android.session

import android.content.Context
import androidx.core.content.edit
import com.ktune.shared.storage.KeyValueStore

/** 設定・ピン止めを SharedPreferences に保存する。 */
class PrefsKeyValueStore(context: Context, name: String = "app") : KeyValueStore {
    private val prefs = context.getSharedPreferences(name, Context.MODE_PRIVATE)
    override fun getString(key: String): String? = prefs.getString(key, null)
    override fun putString(key: String, value: String?) = prefs.edit { if (value == null) remove(key) else putString(key, value) }
}
