package com.ktune.shared.youtube

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

// InnerTubeのJSONは構造がよく変わるので、
// 「決め打ちのパス」ではなく「キー名で探す」ヘルパーを中心に使う。

internal operator fun JsonElement?.get(key: String): JsonElement? = (this as? JsonObject)?.get(key)

internal operator fun JsonElement?.get(index: Int): JsonElement? = (this as? JsonArray)?.getOrNull(index)

internal val JsonElement?.str: String? get() = (this as? JsonPrimitive)?.contentOrNull

internal val JsonElement?.array: List<JsonElement> get() = (this as? JsonArray) ?: emptyList()

/** `{"runs":[{"text":"a"},{"text":"b"}]}` や `{"simpleText":"a"}` を文字列にする。 */
internal val JsonElement?.text: String?
    get() {
        this ?: return null
        this["simpleText"].str?.let { return it }
        val runs = this["runs"].array
        if (runs.isEmpty()) return null
        return runs.joinToString("") { it["text"].str.orEmpty() }
    }

/** 指定キーの値を、ツリー全体から深さ優先ですべて集める（見つかった値の中はさらに探さない）。 */
internal fun JsonElement.findAll(key: String): List<JsonElement> {
    val out = mutableListOf<JsonElement>()
    fun walk(e: JsonElement) {
        when (e) {
            is JsonObject -> for ((k, v) in e) {
                if (k == key) out += v else walk(v)
            }
            is JsonArray -> e.forEach(::walk)
            else -> Unit
        }
    }
    walk(this)
    return out
}

internal fun JsonElement.findFirst(key: String): JsonElement? {
    fun walk(e: JsonElement): JsonElement? {
        when (e) {
            is JsonObject -> for ((k, v) in e) {
                if (k == key) return v
                walk(v)?.let { return it }
            }
            is JsonArray -> for (child in e) walk(child)?.let { return it }
            else -> Unit
        }
        return null
    }
    return walk(this)
}

/** サムネイル配列の中から一番大きい画像のURLを返す。 */
internal fun JsonElement?.bestThumbnail(): String? {
    this ?: return null
    val thumbs = this.findFirst("thumbnails").array
    val url = thumbs.lastOrNull()?.get("url").str ?: return null
    return upscaleThumbnail(url)
}

private val sizePattern = Regex("""=w\d+-h\d+""")

internal fun upscaleThumbnail(url: String): String {
    val absolute = if (url.startsWith("//")) "https:$url" else url
    return if (absolute.contains("googleusercontent.com")) {
        absolute.replace(sizePattern, "=w544-h544")
    } else {
        absolute
    }
}
