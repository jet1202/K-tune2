package com.ktune.android.session

import android.content.Context
import androidx.core.content.edit
import com.ktune.shared.model.AuthSession
import com.ktune.shared.session.SessionStore

/**
 * v0.5 までのログイン情報（Cookieなど）の保存場所。起動時に [com.ktune.shared.session.AccountStore] へ移して消す。
 */
class PrefsSessionStore(context: Context) : SessionStore {
    private val prefs = context.getSharedPreferences("auth", Context.MODE_PRIVATE)

    override fun load(): AuthSession? {
        val cookie = prefs.getString(KEY_COOKIE, null)?.takeIf { it.isNotBlank() } ?: return null
        return AuthSession(
            cookie = cookie,
            visitorData = prefs.getString(KEY_VISITOR, null),
            dataSyncId = prefs.getString(KEY_DATASYNC, null),
            authUser = prefs.getString(KEY_AUTHUSER, null),
        )
    }

    override fun clear() = prefs.edit { clear() }

    private companion object {
        const val KEY_COOKIE = "cookie"
        const val KEY_VISITOR = "visitor_data"
        const val KEY_DATASYNC = "data_sync_id"
        const val KEY_AUTHUSER = "auth_user"
    }
}
