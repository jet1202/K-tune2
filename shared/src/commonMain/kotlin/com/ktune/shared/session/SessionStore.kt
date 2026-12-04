package com.ktune.shared.session

import com.ktune.shared.model.AuthSession

/** ログイン情報の保存先。Androidでは端末内のアプリ専用領域に保存する。 */
interface SessionStore {
    fun load(): AuthSession?
    fun save(session: AuthSession)
    fun clear()
}
