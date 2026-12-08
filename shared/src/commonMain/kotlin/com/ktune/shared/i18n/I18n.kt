package com.ktune.shared.i18n

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.Serializable

/**
 * アプリの表示言語。[label] はその言語自身での名前（設定の一覧に出す）。
 * @param youTubeCode YouTube Music に送る言語。YouTube が対応していない言語は英語にする
 */
@Serializable
enum class AppLanguage(val code: String, val label: String, val youTubeCode: String = code, val isRtl: Boolean = false) {
    Japanese("ja", "日本語"),
    English("en", "English"),
    Arabic("ar", "العربية", isRtl = true),
    Esperanto("eo", "Esperanto", youTubeCode = "en"),
    ;

    companion object {
        /** 言語を選んでいないときは端末の言語に合わせる。対応していない言語なら英語にする。 */
        fun fromSystem(languageCode: String): AppLanguage {
            val code = languageCode.lowercase().substringBefore('-').substringBefore('_')
            return entries.firstOrNull { it.code == code } ?: English
        }
    }
}

/** 今の表示言語。Compose の状態なので、変えると画面の文字がすぐ切り替わる。 */
object I18n {
    var language by mutableStateOf(AppLanguage.Japanese)
}

/** 今の言語に合わせた文を返す。アラビア語・エスペラントの訳がなければ英語にする。 */
fun tr(ja: String, en: String, ar: String = en, eo: String = en): String = when (I18n.language) {
    AppLanguage.Japanese -> ja
    AppLanguage.English -> en
    AppLanguage.Arabic -> ar
    AppLanguage.Esperanto -> eo
}

/** 一覧の定義など、先に作っておく文。読むたびに今の言語で返す。 */
class Tr(val ja: String, val en: String, val ar: String = en, val eo: String = en) {
    val text: String get() = tr(ja, en, ar, eo)
    override fun toString(): String = text
}
