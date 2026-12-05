package com.ktune.shared.session

import com.ktune.shared.model.AuthSession
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull

/**
 * アプリ内のブラウザで Google にログインし、YouTube Music に戻ってきたところで
 * Cookie とページ内の値（yt.config_）からログイン情報を作る（Android・PC 共通）。
 * パスワードは Google のページに直接入力され、アプリは受け取らない。
 */
object WebLogin {
    const val LOGIN_URL = "https://accounts.google.com/ServiceLogin?continue=https%3A%2F%2Fmusic.youtube.com"
    const val MUSIC_ORIGIN = "https://music.youtube.com"
    const val MUSIC_HOST = "music.youtube.com"

    /** ページ内の yt.config_ から、ログインに必要な値を JSON の文字列で返す式。 */
    const val READ_CONFIG_JS = """
(function() {
  var c = window.yt && window.yt.config_;
  if (!c) return null;
  return JSON.stringify({
    visitorData: c.VISITOR_DATA || null,
    dataSyncId: c.DATASYNC_ID || null,
    authUser: c.SESSION_INDEX != null ? String(c.SESSION_INDEX) : null
  });
})()
"""

    /** ログインが済んだ Cookie か（YouTube の API の認証に SAPISID が要る）。 */
    fun isLoggedInCookie(cookie: String?): Boolean = !cookie.isNullOrBlank() && cookie.contains("SAPISID")

    /** [READ_CONFIG_JS] の結果（JSON の文字列）と Cookie から、ログイン情報を作る。足りなければ null。 */
    fun session(cookie: String, configJson: String?): AuthSession? {
        val config = configJson?.let { runCatching { Json.parseToJsonElement(it) as? JsonObject }.getOrNull() } ?: return null
        val visitorData = config["visitorData"]?.str() ?: return null
        return AuthSession(
            cookie = cookie,
            visitorData = visitorData,
            dataSyncId = config["dataSyncId"]?.str()?.let(::sanitizeDataSyncId),
            authUser = config["authUser"]?.str(),
        )
    }

    private fun JsonElement.str(): String? =
        (this as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() && it != "null" }

    /**
     * 貼り付けられた Cookie を「名前=値; 名前=値」の形にそろえる（PC 版で、普段のブラウザからコピーしてもらう）。
     * 先頭の「cookie:」や改行・前後の空白は取り除く。
     */
    fun normalizeCookie(pasted: String): String =
        pasted.lines()
            .map { it.trim().removePrefix("Cookie:").removePrefix("cookie:").trim() }
            .filter { it.isNotEmpty() }
            .joinToString("; ")
            .split(';')
            .map { it.trim() }
            .filter { '=' in it }
            .joinToString("; ")

    /**
     * YouTube Music のページ（HTML）にある ytcfg から、[session] に渡す JSON を作る。
     * ログインしていないページなら null。
     */
    fun configFromPage(html: String): String? {
        if (Regex(""""LOGGED_IN"\s*:\s*true""").find(html) == null) return null
        fun value(key: String): String? =
            Regex(""""$key"\s*:\s*"?([^",}]*)""").find(html)?.groupValues?.get(1)?.takeIf { it.isNotBlank() }
        val visitorData = value("VISITOR_DATA") ?: return null
        val json = buildJsonObject {
            put("visitorData", JsonPrimitive(visitorData))
            value("DATASYNC_ID")?.let { put("dataSyncId", JsonPrimitive(it)) }
            value("SESSION_INDEX")?.let { put("authUser", JsonPrimitive(it)) }
        }
        return json.toString()
    }

    /** DATASYNC_ID は「チャンネルID||アカウントID」の形なので、使う部分だけ取り出す。 */
    fun sanitizeDataSyncId(value: String): String =
        if ("||" in value) value.substringBefore("||").ifBlank { value.substringAfter("||") } else value
}
