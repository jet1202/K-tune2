package com.ktune.shared.session

import com.ktune.shared.model.AuthSession

/**
 * v0.5 までのログイン情報の保存先。今は [AccountStore] に移すために読むだけ。
 */
interface SessionStore {
    fun load(): AuthSession?
    fun clear()
}
