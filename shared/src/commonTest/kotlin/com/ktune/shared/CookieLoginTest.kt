package com.ktune.shared

import com.ktune.shared.session.WebLogin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CookieLoginTest {
    @Test
    fun normalizesPastedCookie() {
        assertEquals("a=1; SAPISID=x; b=2", WebLogin.normalizeCookie("  cookie: a=1; SAPISID=x;b=2 \n"))
        // 改行で分かれていても1つにまとめる。= の無いかけらは捨てる
        assertEquals("a=1; b=2", WebLogin.normalizeCookie("a=1;\n b=2; junk"))
        assertEquals("", WebLogin.normalizeCookie("   "))
    }

    @Test
    fun readsConfigFromLoggedInPage() {
        val html = """<script>ytcfg.set({"LOGGED_IN":true,"VISITOR_DATA":"Cgt2aXNpdG9y","DATASYNC_ID":"UCabc||123","SESSION_INDEX":0,"X":1});</script>"""
        val session = WebLogin.session("SAPISID=x", WebLogin.configFromPage(html))!!
        assertEquals("Cgt2aXNpdG9y", session.visitorData)
        assertEquals("UCabc", session.dataSyncId)
        assertEquals("0", session.authUser)
        assertEquals("SAPISID=x", session.cookie)
    }

    @Test
    fun loggedOutPageGivesNothing() {
        assertNull(WebLogin.configFromPage("""ytcfg.set({"LOGGED_IN":false,"VISITOR_DATA":"abc"})"""))
        assertNull(WebLogin.configFromPage("<html></html>"))
    }
}
