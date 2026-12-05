package com.ktune.shared

import com.ktune.shared.lyrics.LrcParser
import com.ktune.shared.model.AccountInfo
import com.ktune.shared.model.AuthSession
import com.ktune.shared.model.SongText
import com.ktune.shared.session.AccountStore
import com.ktune.shared.storage.InMemoryKeyValueStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AccountStoreTest {
    private fun session(n: Int) = AuthSession("SAPISID=$n", "v$n", null, "0")

    @Test
    fun migratesLegacyAndPersists() {
        val kv = InMemoryKeyValueStore()
        val store = AccountStore(kv, legacySession = session(1))
        assertEquals(1, store.accounts.value.size)
        assertEquals("SAPISID=1", store.active?.session?.cookie)
        // 2回目の起動では保存したものを読む（古いログインは二重に入らない）
        val reloaded = AccountStore(kv, legacySession = session(1))
        assertEquals(1, reloaded.accounts.value.size)
        assertEquals(store.activeId.value, reloaded.activeId.value)
    }

    @Test
    fun addSwitchRemove() {
        val store = AccountStore(InMemoryKeyValueStore())
        assertNull(store.active)
        val a = store.add(session(1))
        val b = store.add(session(2))
        assertEquals(b.id, store.activeId.value)
        store.switchTo(a.id)
        assertEquals("SAPISID=1", store.active?.session?.cookie)
        // 使用中を消すと、残りに切り替わる
        val next = store.remove(a.id)
        assertEquals(b.id, next?.id)
        assertNull(store.remove(b.id))
        assertNull(store.activeId.value)
    }

    @Test
    fun sameAccountLoggedInTwiceKeepsNewest() {
        val store = AccountStore(InMemoryKeyValueStore())
        val old = store.add(session(1))
        store.updateInfo(old.id, AccountInfo("Taro", "@taro", null))
        val other = store.add(session(2))
        store.updateInfo(other.id, AccountInfo("Hanako", "@hanako", null))
        val again = store.add(session(3))
        store.updateInfo(again.id, AccountInfo("Taro", "@taro", null))
        assertEquals(listOf(other.id, again.id), store.accounts.value.map { it.id })
    }
}

class LyricsTest {
    @Test
    fun parsesLrc() {
        val lines = LrcParser.parse("[00:01.50]a\n[01:02.3]b\n[00:00]\nno tag\n[00:10.123][00:20.00]c")
        assertEquals(listOf(0L, 1500L, 10123L, 20000L, 62300L), lines.map { it.timeMs })
        assertEquals("a", lines[1].text)
        assertEquals("c", lines[3].text)
    }

    @Test
    fun cleansTitleAndDuration() {
        assertEquals("Every Breath You Take", SongText.cleanTitle("Every Breath You Take Video"))
        assertEquals("lulu.", SongText.cleanTitle("lulu. (Official Music Video)"))
        assertEquals(296, SongText.parseDurationSec("4:56"))
        assertNull(SongText.parseDurationSec(null))
        assertEquals("4:56", SongText.formatDuration(296))
        assertEquals("King Gnu", SongText.mainArtist("King Gnu feat. 菅田将暉"))
    }
}
