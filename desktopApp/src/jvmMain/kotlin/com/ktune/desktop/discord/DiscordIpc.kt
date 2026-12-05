package com.ktune.desktop.discord

import com.ktune.desktop.storage.AppDirs
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.net.StandardProtocolFamily
import java.net.UnixDomainSocketAddress
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.SocketChannel
import java.util.UUID

/** Discord の本体とのつながり（Windows は名前付きパイプ、Mac・Linux は Unix ドメインソケット）。 */
internal interface IpcChannel : Closeable {
    fun write(bytes: ByteArray)

    /** ちょうど [size] バイト読む。読めなければ IOException。 */
    fun read(size: Int): ByteArray
}

/** Discord の本体に Rich Presence を送る（Discord の RPC の決まりに沿う）。1つのスレッドから使う。 */
internal class DiscordIpc(
    private val applicationId: String,
    private val connect: () -> IpcChannel? = ::openDiscordChannel,
) : Closeable {
    private var channel: IpcChannel? = null

    val isConnected: Boolean get() = channel != null

    /**
     * 表示を [activity] にする（null なら消す）。つながっていなければつなぐ。
     * 消すだけのときは、つながっていなければ何もしない。
     * @return 送れたか（Discord が起動していないなどで送れなければ false）
     */
    fun setActivity(activity: JsonObject?): Boolean {
        if (activity == null && channel == null) return true
        return try {
            val c = channel ?: handshake() ?: return false
            val response = request(c, activityCommand(activity))
            if (response.isError() && activity != null) {
                // 古い Discord が知らない項目で断られたときは、基本の項目だけで送り直す
                request(c, activityCommand(activity.basicOnly()))
            }
            true
        } catch (e: IOException) {
            close()
            false
        }
    }

    private fun handshake(): IpcChannel? {
        val c = connect() ?: return null
        try {
            c.write(frame(OP_HANDSHAKE, buildJsonObject { put("v", 1); put("client_id", applicationId) }))
            val (op, ready) = readFrame(c)
            if (op != OP_FRAME || ready["evt"]?.jsonPrimitive?.content != "READY") throw IOException("Discord に断られました: $ready")
        } catch (e: IOException) {
            runCatching { c.close() }
            throw e
        }
        channel = c
        return c
    }

    private fun request(c: IpcChannel, command: JsonObject): JsonObject {
        c.write(frame(OP_FRAME, command))
        while (true) {
            val (op, body) = readFrame(c)
            when (op) {
                OP_FRAME -> if (body["nonce"] == command["nonce"]) return body
                OP_PING -> c.write(frame(OP_PONG, body))
                OP_CLOSE -> throw IOException("Discord が接続を閉じました: $body")
            }
        }
    }

    private fun activityCommand(activity: JsonObject?) = buildJsonObject {
        put("cmd", "SET_ACTIVITY")
        put("args", buildJsonObject {
            put("pid", ProcessHandle.current().pid())
            put("activity", activity ?: JsonNull)
        })
        put("nonce", UUID.randomUUID().toString())
    }

    override fun close() {
        channel?.let { runCatching { it.close() } }
        channel = null
    }

    companion object {
        const val OP_HANDSHAKE = 0
        const val OP_FRAME = 1
        const val OP_CLOSE = 2
        const val OP_PING = 3
        const val OP_PONG = 4

        private val json = Json { ignoreUnknownKeys = true }

        /** 送る形：命令の番号（4バイト）・長さ（4バイト）・JSON（どれもリトルエンディアン）。 */
        fun frame(op: Int, body: JsonElement): ByteArray {
            val payload = json.encodeToString(JsonElement.serializer(), body).encodeToByteArray()
            return ByteBuffer.allocate(8 + payload.size).order(ByteOrder.LITTLE_ENDIAN)
                .putInt(op).putInt(payload.size).put(payload).array()
        }

        fun readFrame(c: IpcChannel): Pair<Int, JsonObject> {
            val header = ByteBuffer.wrap(c.read(8)).order(ByteOrder.LITTLE_ENDIAN)
            val op = header.int
            val length = header.int
            if (length !in 0..MAX_FRAME) throw IOException("Discord から思わぬデータが届きました")
            val body = c.read(length).decodeToString()
            val obj = runCatching { json.parseToJsonElement(body).jsonObject }.getOrElse { throw IOException("Discord からの返事を読めません", it) }
            return op to obj
        }

        private const val MAX_FRAME = 1 shl 20

        private fun JsonObject.isError() = this["evt"]?.jsonPrimitive?.content == "ERROR"

        /** 古い Discord でも通る項目だけにする。 */
        private fun JsonObject.basicOnly() = JsonObject(filterKeys { it in BASIC_KEYS })

        private val BASIC_KEYS = setOf("details", "state", "timestamps", "assets", "buttons")
    }
}

/** 起動している Discord（安定版・PTB・Canary のどれか）につなぐ。見つからなければ null。 */
internal fun openDiscordChannel(): IpcChannel? {
    for (i in 0..9) {
        if (AppDirs.isWindows) {
            val pipe = runCatching { RandomAccessFile("\\\\.\\pipe\\discord-ipc-$i", "rw") }.getOrNull() ?: continue
            return PipeChannel(pipe)
        }
        for (dir in unixSocketDirs()) {
            val path = File(dir, "discord-ipc-$i")
            if (!path.exists()) continue
            val socket = runCatching {
                SocketChannel.open(StandardProtocolFamily.UNIX).apply { connect(UnixDomainSocketAddress.of(path.toPath())) }
            }.getOrNull() ?: continue
            return SocketIpcChannel(socket)
        }
    }
    return null
}

/** Discord がソケットを置く場所（Flatpak・Snap 版も含む）。 */
private fun unixSocketDirs(): List<File> {
    val bases = listOf("XDG_RUNTIME_DIR", "TMPDIR", "TMP", "TEMP").mapNotNull { System.getenv(it)?.takeIf(String::isNotBlank) } + "/tmp"
    return bases.distinct().flatMap { base ->
        listOf(File(base), File(base, "app/com.discordapp.Discord"), File(base, "snap.discord"))
    }
}

private class PipeChannel(private val file: RandomAccessFile) : IpcChannel {
    override fun write(bytes: ByteArray) = file.write(bytes)

    override fun read(size: Int): ByteArray = ByteArray(size).also { file.readFully(it) }

    override fun close() = file.close()
}

private class SocketIpcChannel(private val socket: SocketChannel) : IpcChannel {
    override fun write(bytes: ByteArray) {
        val buffer = ByteBuffer.wrap(bytes)
        while (buffer.hasRemaining()) socket.write(buffer)
    }

    override fun read(size: Int): ByteArray {
        val buffer = ByteBuffer.allocate(size)
        while (buffer.hasRemaining()) if (socket.read(buffer) < 0) throw IOException("Discord との接続が切れました")
        return buffer.array()
    }

    override fun close() = socket.close()
}
