package com.ktune.shared.youtube

private val googleSize = Regex("""=w\d+-h\d+[^/]*$""")
private val ytimgQuality = Regex("""/(default|mqdefault|hqdefault|sddefault|maxresdefault|hq720)(\.jpg|\.webp)""")

/**
 * サムネイルURLを、表示サイズ（ピクセル）に合った画像のURLに書き換える。
 * 小さな一覧に大きな画像を読み込まないようにして、表示を速くする。
 */
fun thumbnailUrl(url: String?, sizePx: Int): String? {
    url ?: return null
    val px = sizePx.coerceIn(60, 1200)
    return when {
        // 例: https://lh3.googleusercontent.com/...=w120-h120-l90-rj
        "googleusercontent.com" in url || "ggpht.com" in url ->
            if (googleSize.containsMatchIn(url)) url.replace(googleSize, "=w$px-h$px-l90-rj") else "$url=w$px-h$px-l90-rj"
        // 例: https://i.ytimg.com/vi/<id>/sddefault.jpg
        "ytimg.com" in url -> {
            val quality = when {
                px <= 120 -> "default"
                px <= 320 -> "mqdefault"
                px <= 480 -> "hqdefault"
                else -> "sddefault"
            }
            url.replace(ytimgQuality, "/$quality.jpg").substringBefore("?")
        }
        else -> url
    }
}
