package com.ktune.shared.ui

import kotlin.math.abs
import kotlin.math.roundToInt

/** 再生時間を「3:05」「1:02:03」のように表示する。 */
fun formatTime(ms: Long): String {
    if (ms <= 0) return "0:00"
    val total = ms / 1000
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "$h:${m.pad()}:${s.pad()}" else "$m:${s.pad()}"
}

private fun Long.pad() = toString().padStart(2, '0')

/** バイト数を「12.3 MB」のように表示する。 */
fun formatBytes(bytes: Long): String {
    val kb = 1024L
    val mb = kb * 1024
    val gb = mb * 1024
    return when {
        bytes >= gb -> "${bytes * 10 / gb / 10.0} GB"
        bytes >= mb -> "${bytes * 10 / mb / 10.0} MB"
        bytes >= kb -> "${bytes / kb} KB"
        else -> "$bytes B"
    }
}

/** 音量の差を「+1.5 dB」「−3 dB」のように表示する。[compact] なら空白を入れない（狭い所用）。 */
fun signedDb(db: Double, compact: Boolean = false): String {
    val rounded = (abs(db) * 10).roundToInt() / 10.0
    val unit = if (compact) "dB" else " dB"
    return when {
        rounded == 0.0 -> "0$unit"
        db > 0 -> "+$rounded$unit"
        else -> "−$rounded$unit"
    }
}
