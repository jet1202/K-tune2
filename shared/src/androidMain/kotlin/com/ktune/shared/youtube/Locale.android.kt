package com.ktune.shared.youtube

import java.util.Locale

internal actual fun systemLocaleParts(): Triple<String, String, String> {
    val locale = Locale.getDefault()
    return Triple(locale.language, locale.country, locale.script)
}
