package com.ktune.shared.update

import com.ktune.shared.AppInfo
import com.ktune.shared.network.createHttpClient
import com.ktune.shared.util.decodeOrNull
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** 公開されている新しいバージョン。 */
data class AppUpdate(
    /** 例：v0.10.2 */
    val tag: String,
    /** リリースのページ（ダウンロードできる）。 */
    val url: String,
    /** 変更点（リリースの説明）。 */
    val notes: String,
)

/**
 * GitHub のリリースを見て、今より新しいバージョンがあるか調べる。
 * K-tune2 はプレリリースとして公開することが多いので、プレリリースも対象にする。
 */
object UpdateChecker {
    private const val RELEASES_API = "https://api.github.com/repos/virtual-ict-lab/K-tune2/releases?per_page=20"

    @Serializable
    internal data class Release(
        @SerialName("tag_name") val tag: String,
        @SerialName("html_url") val url: String,
        val body: String? = null,
        val draft: Boolean = false,
    )

    private val json = Json { ignoreUnknownKeys = true }

    /**
     * [currentVersion]（例："0.10.1"）より新しいバージョンがあれば返す。
     * 開発版など番号として読めないとき、新しいものが無いとき、通信できないときは null。
     */
    suspend fun check(currentVersion: String): AppUpdate? {
        if (parseVersion(currentVersion) == null) return null
        val client = createHttpClient()
        return try {
            val response = client.get(RELEASES_API) {
                header(HttpHeaders.Accept, "application/vnd.github+json")
                header(HttpHeaders.UserAgent, AppInfo.USER_AGENT)
            }
            if (!response.status.isSuccess()) return null
            newerRelease(currentVersion, response.bodyAsText())
        } finally {
            client.close()
        }
    }

    /** リリース一覧（GitHub の JSON）から、[currentVersion] よりいちばん新しいものを選ぶ。 */
    internal fun newerRelease(currentVersion: String, releasesJson: String): AppUpdate? {
        val current = parseVersion(currentVersion) ?: return null
        val releases = json.decodeOrNull(ListSerializer(Release.serializer()), releasesJson) ?: return null
        val latest = releases
            .filter { !it.draft }
            .mapNotNull { r -> parseVersion(r.tag)?.let { it to r } }
            .maxWithOrNull { a, b -> compareVersions(a.first, b.first) }
            ?: return null
        if (compareVersions(latest.first, current) <= 0) return null
        val r = latest.second
        return AppUpdate(tag = r.tag, url = r.url, notes = r.body.orEmpty().trim())
    }

    /** "v0.10.1" や "0.10.1" を [0, 10, 1] にする。読めなければ null。 */
    internal fun parseVersion(text: String): List<Int>? {
        val parts = text.trim().removePrefix("v").removePrefix("V").split('.')
        if (parts.isEmpty()) return null
        return parts.map { it.toIntOrNull() ?: return null }
    }

    /** 足りない桁は 0 とみなして比べる（0.10 と 0.10.0 は同じ）。 */
    internal fun compareVersions(a: List<Int>, b: List<Int>): Int {
        for (i in 0 until maxOf(a.size, b.size)) {
            val c = a.getOrElse(i) { 0 }.compareTo(b.getOrElse(i) { 0 })
            if (c != 0) return c
        }
        return 0
    }
}
