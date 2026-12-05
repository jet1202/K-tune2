package com.ktune.desktop.playback

import com.ktune.shared.model.ResolvedStream
import kotlinx.coroutines.runBlocking
import java.io.InputStream
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration

/**
 * YouTube の音声を、範囲リクエストに分けて読む（Android の YouTubeDataSource と同じ考え方）。
 * 一度に大きな範囲を要求すると速度制限されることがあるので、[ResolvedStream.chunkSize] ずつ取る。
 * URL の期限切れ（403・410）のときは、[refresh] で取り直して1回だけやり直す。
 */
class HttpByteSource(
    private var stream: ResolvedStream,
    private val refresh: suspend () -> ResolvedStream,
) : ByteSource {
    override val length: Long? get() = stream.contentLength

    private var body: InputStream? = null
    /** 開いている範囲で、次に読める位置と、その範囲の終わり（含まない）。 */
    private var bodyPosition = -1L
    private var bodyEnd = -1L

    override fun read(position: Long, buffer: ByteArray, offset: Int, len: Int): Int {
        length?.let { if (position >= it) return -1 }
        repeat(3) { attempt ->
            if (body == null || position != bodyPosition || bodyPosition >= bodyEnd) open(position, retried = false)
            val n = try {
                body!!.read(buffer, offset, minOf(len.toLong(), bodyEnd - bodyPosition).toInt())
            } catch (e: java.io.IOException) {
                if (attempt == 2) throw e
                -2
            }
            if (n > 0) {
                bodyPosition += n
                return n
            }
            // 範囲の途中で切られたら、続きから取り直す
            closeBody()
            if (n == -1 && length == null) return -1
        }
        return -1
    }

    private fun open(position: Long, retried: Boolean) {
        closeBody()
        val end = length?.let { minOf(it, position + stream.chunkSize) } ?: (position + stream.chunkSize)
        val request = HttpRequest.newBuilder(URI(stream.url))
            .timeout(Duration.ofSeconds(20))
            .header("Range", "bytes=$position-${end - 1}")
            .apply { stream.headers.forEach { (k, v) -> if (!k.equals("Range", true) && k.lowercase() !in RESTRICTED) header(k, v) } }
            .GET()
            .build()
        val response = client.send(request, HttpResponse.BodyHandlers.ofInputStream())
        val code = response.statusCode()
        if ((code == 403 || code == 410) && !retried) {
            response.body().close()
            stream = runBlocking { refresh() }
            open(position, retried = true)
            return
        }
        if (code !in 200..299) {
            response.body().close()
            throw ioError("音声を読み込めませんでした（HTTP $code）")
        }
        body = response.body()
        bodyPosition = position
        bodyEnd = if (code == 206) end else Long.MAX_VALUE
        if (code == 200 && position > 0) response.body().skipNBytes(position)
    }

    private fun closeBody() {
        runCatching { body?.close() }
        body = null
        bodyPosition = -1
    }

    override fun close() = closeBody()

    private companion object {
        val client: HttpClient = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL)
            .connectTimeout(Duration.ofSeconds(15))
            .build()

        /** java.net.http が自分で付けるので、指定できないヘッダー。 */
        val RESTRICTED = setOf("connection", "content-length", "expect", "host", "upgrade")
    }
}
