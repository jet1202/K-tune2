package com.ktune.shared.session

import com.ktune.shared.model.AuthSession
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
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

    /** DATASYNC_ID は「チャンネルID||アカウントID」の形なので、使う部分だけ取り出す。 */
    fun sanitizeDataSyncId(value: String): String =
        if ("||" in value) value.substringBefore("||").ifBlank { value.substringAfter("||") } else value
}
