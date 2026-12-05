package com.ktune.shared.session

import com.ktune.shared.model.AccountInfo
import com.ktune.shared.model.AuthSession
import com.ktune.shared.storage.KeyValueStore
import com.ktune.shared.util.decodeOrNull
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlin.time.Clock

/** 保存しているアカウント1つ分。[info] は名前やアイコンで、ログイン後に取得して入れる。 */
@Serializable
data class SavedAccount(
    val id: String,
    val session: AuthSession,
    val info: AccountInfo? = null,
)

/**
 * ログインした複数のアカウントの保存先。どれか1つが「使用中」になる。
 * Cookie などはアプリ専用の領域に保存する（他のアプリからは読めないが、暗号化はしていない）。
 */
class AccountStore(private val store: KeyValueStore, legacySession: AuthSession? = null) {
    private val json = Json { ignoreUnknownKeys = true }
    private val _accounts = MutableStateFlow(load())
    val accounts: StateFlow<List<SavedAccount>> = _accounts.asStateFlow()
    private val _activeId = MutableStateFlow(store.getString(KEY_ACTIVE)?.takeIf { id -> _accounts.value.any { it.id == id } })
    val activeId: StateFlow<String?> = _activeId.asStateFlow()

    init {
        // v0.5 までは1つのログインだけを別の場所に保存していた
        if (_accounts.value.isEmpty() && legacySession != null) add(legacySession)
        if (_activeId.value == null) _accounts.value.firstOrNull()?.let { setActive(it.id) }
    }

    val active: SavedAccount? get() = _accounts.value.firstOrNull { it.id == _activeId.value }

    /** ログインしたアカウントを加え、使用中にする。 */
    fun add(session: AuthSession): SavedAccount {
        val base = "a" + Clock.System.now().toEpochMilliseconds()
        val id = generateSequence(0) { it + 1 }.map { if (it == 0) base else "$base-$it" }.first { c -> _accounts.value.none { it.id == c } }
        val account = SavedAccount(id = id, session = session)
        save(_accounts.value + account)
        setActive(account.id)
        return account
    }

    /**
     * 名前などを保存する。同じアカウントで2回ログインしていたら、古い方を消す。
     */
    fun updateInfo(id: String, info: AccountInfo) {
        val current = _accounts.value
        val target = current.firstOrNull { it.id == id } ?: return
        if (target.info == info) return
        val updated = current
            .filterNot { it.id != id && it.info != null && sameAccount(it.info, info) }
            .map { if (it.id == id) it.copy(info = info) else it }
        save(updated)
    }

    fun switchTo(id: String): SavedAccount? {
        val account = _accounts.value.firstOrNull { it.id == id } ?: return null
        setActive(id)
        return account
    }

    /** アカウントを消す。使用中のものを消したら、残りの先頭に切り替えて返す。 */
    fun remove(id: String): SavedAccount? {
        save(_accounts.value.filterNot { it.id == id })
        if (_activeId.value == id) setActive(_accounts.value.firstOrNull()?.id)
        return active
    }

    private fun sameAccount(a: AccountInfo, b: AccountInfo): Boolean =
        if (a.email != null && b.email != null) a.email == b.email else a.name == b.name

    private fun setActive(id: String?) {
        _activeId.value = id
        store.putString(KEY_ACTIVE, id)
    }

    private fun save(list: List<SavedAccount>) {
        _accounts.value = list
        store.putString(KEY_ACCOUNTS, json.encodeToString(ListSerializer(SavedAccount.serializer()), list))
    }

    private fun load(): List<SavedAccount> =
        store.getString(KEY_ACCOUNTS)?.let {
            json.decodeOrNull(ListSerializer(SavedAccount.serializer()), it)
        }.orEmpty()

    private companion object {
        const val KEY_ACCOUNTS = "accounts"
        const val KEY_ACTIVE = "active_account"
    }
}
