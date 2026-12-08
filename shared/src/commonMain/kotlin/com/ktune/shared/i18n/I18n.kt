package com.ktune.shared.i18n

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.Serializable

/** アプリの表示言語。 */
@Serializable
enum class AppLanguage(val code: String, val label: String) {
    Japanese("ja", "日本語"),
    English("en", "English"),
    ;

    companion object {
        /** 言語を選んでいないときは、端末の言語が日本語なら日本語、それ以外は英語にする。 */
        fun fromSystem(languageCode: String): AppLanguage =
            if (languageCode.lowercase().startsWith("ja")) Japanese else English
    }
}

/** 今の表示言語。Compose の状態なので、変えると画面の文字がすぐ切り替わる。 */
object I18n {
    var language by mutableStateOf(AppLanguage.Japanese)
}

/** 今の言語に合わせて、日本語か英語の文を返す。 */
fun tr(ja: String, en: String): String = if (I18n.language == AppLanguage.English) en else ja

/** 一覧の定義など、先に作っておく文。読むたびに今の言語で返す。 */
class Tr(val ja: String, val en: String) {
    val text: String get() = tr(ja, en)
    override fun toString(): String = text
}
