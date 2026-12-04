package com.ktune.shared.youtube

import com.metrolist.innertubex.models.YouTubeLocale

/** 端末の言語・国・文字体系（例: "zh", "TW", "Hant"）。 */
internal expect fun systemLocaleParts(): Triple<String, String, String>

/**
 * 端末の設定から、YouTubeが受け付ける形の言語（hl）と地域（gl）を作る。
 *
 * Android 14以降は「地域の設定」（温度の単位など）を変えると、言語タグが
 * `ja-JP-u-mu-celsius` のようになる。これをそのまま送るとHTTP 400になるため、
 * 言語と国だけを取り出す。
 */
internal fun youTubeLocaleOf(language: String, region: String, script: String = ""): YouTubeLocale {
    val lang = when (language.lowercase()) {
        "" -> "en"
        "iw" -> "he"
        "in" -> "id"
        "ji" -> "yi"
        else -> language.lowercase()
    }
    val gl = region.uppercase().takeIf { it.length == 2 && it.all(Char::isLetter) } ?: "US"
    val hl = when (lang) {
        "zh" -> if (script.equals("Hant", ignoreCase = true) || gl in setOf("TW", "HK", "MO")) "zh-TW" else "zh-CN"
        "pt" -> if (gl == "PT") "pt-PT" else "pt"
        else -> lang
    }
    return YouTubeLocale(gl = gl, hl = hl)
}

internal fun systemYouTubeLocale(): YouTubeLocale {
    val (language, region, script) = systemLocaleParts()
    return youTubeLocaleOf(language, region, script)
}
