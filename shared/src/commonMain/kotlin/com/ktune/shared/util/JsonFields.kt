package com.ktune.shared.util

import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull

/** 文字の値（空なら null）。 */
fun JsonObject.stringOrNull(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }

fun JsonObject.doubleOrNull(key: String): Double? = (this[key] as? JsonPrimitive)?.doubleOrNull

fun JsonObject.longOrNull(key: String): Long? = (this[key] as? JsonPrimitive)?.longOrNull

/** 保存しておいた JSON を読む。無いか、形が合わない（古い形式・壊れている）ときは null。 */
fun <T> Json.decodeOrNull(deserializer: DeserializationStrategy<T>, text: String?): T? {
    if (text == null) return null
    return try {
        decodeFromString(deserializer, text)
    } catch (e: IllegalArgumentException) {
        // SerializationException も IllegalArgumentException の仲間
        null
    }
}
