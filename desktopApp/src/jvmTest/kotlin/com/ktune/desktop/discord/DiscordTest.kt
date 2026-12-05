package com.ktune.desktop.discord

import com.ktune.shared.model.Song
import com.ktune.shared.player.PlayerState
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Discord の代わり。届いた命令を覚え、決まった返事を返す。 */
private class FakeDiscord(private val rejectExtraFields: Boolean = false) : IpcChannel {
    val received = mutableListOf<Pair<Int, JsonObject>>()
    private val pending = java.util.ArrayDeque<Byte>()
    var closed = false
    var broken = false

    override fun write(bytes: ByteArray) {
        if (broken) throw IOException("切れた")
        val buffer = java.nio.ByteBuffer.wrap(bytes).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        val op = buffer.int
        val len = buffer.int
        val body = kotlinx.serialization.json.Json.parseToJsonElement(String(bytes, 8, len)).jsonObject
        received += op to body
        val reply = when (op) {
            DiscordIpc.OP_HANDSHAKE -> buildJsonObject { put("cmd", "DISPATCH"); put("evt", "READY") }
            else -> {
                val activity = body["args"]!!.jsonObject["activity"]
                val error = rejectExtraFields && activity is JsonObject && "type" in activity
                buildJsonObject {
                    put("cmd", "SET_ACTIVITY")
                    put("nonce", body["nonce"]!!.jsonPrimitive.content)
                    if (error) put("evt", "ERROR")
                }
            }
        }
        DiscordIpc.frame(DiscordIpc.OP_FRAME, reply).forEach(pending::add)
    }

    override fun read(size: Int): ByteArray {
        if (pending.size < size) throw IOException("返事がない")
        return ByteArray(size) { pending.poll() }
    }

    override fun close() {
        closed = true
    }
}

class DiscordTest {
    private val activity = buildJsonObject { put("type", 2); put("details", "曲名"); put("state", "歌手") }

    @Test
    fun handshakeThenSetActivity() {
        val fake = FakeDiscord()
        val ipc = DiscordIpc("123") { fake }
        assertTrue(ipc.setActivity(activity))
        assertEquals(DiscordIpc.OP_HANDSHAKE, fake.received[0].first)
        assertEquals("123", fake.received[0].second["client_id"]!!.jsonPrimitive.content)
        val command = fake.received[1].second
        assertEquals("SET_ACTIVITY", command["cmd"]!!.jsonPrimitive.content)
        assertEquals(activity, command["args"]!!.jsonObject["activity"])
        assertEquals(ProcessHandle.current().pid(), command["args"]!!.jsonObject["pid"]!!.jsonPrimitive.long)

        // 2回目からは、つなぎ直さない
        assertTrue(ipc.setActivity(null))
        assertEquals(3, fake.received.size)
        assertEquals(JsonNull, fake.received[2].second["args"]!!.jsonObject["activity"])
    }

    @Test
    fun retriesWithBasicFieldsWhenRejected() {
        val fake = FakeDiscord(rejectExtraFields = true)
        assertTrue(DiscordIpc("1") { fake }.setActivity(activity))
        val retry = fake.received.last().second["args"]!!.jsonObject["activity"]!!.jsonObject
        assertFalse("type" in retry)
        assertEquals("曲名", retry["details"]!!.jsonPrimitive.content)
    }

    @Test
    fun clearingWithoutConnectionDoesNotConnect() {
        var tried = 0
        val ipc = DiscordIpc("1") { tried++; null }
        assertTrue(ipc.setActivity(null))
        assertEquals(0, tried)
        assertFalse(ipc.setActivity(activity)) // Discord が起動していない
        assertEquals(1, tried)
    }

    @Test
    fun brokenConnectionIsClosedAndReopened() {
        val first = FakeDiscord()
        val second = FakeDiscord()
        val channels = ArrayDeque(listOf(first, second))
        val ipc = DiscordIpc("1") { channels.removeFirst() }
        assertTrue(ipc.setActivity(activity))
        first.broken = true
        assertFalse(ipc.setActivity(activity))
        assertTrue(first.closed)
        assertFalse(ipc.isConnected)
        assertTrue(ipc.setActivity(activity))
        assertEquals(2, second.received.size)
    }

    private val song = Song("abc123", "夜に駆ける", "YOASOBI", thumbnailUrl = "https://lh3.googleusercontent.com/x=w120")

    @Test
    fun nowPlayingOnlyWhilePlaying() {
        assertNull(NowPlaying.of(PlayerState(current = song, isPlaying = false)))
        assertNull(NowPlaying.of(PlayerState(current = null, isPlaying = true)))
        val playing = NowPlaying.of(PlayerState(current = song, isPlaying = true, positionMs = 30_000, durationMs = 260_000), nowMs = 1_000_000)!!
        assertEquals(970_000, playing.startedAtMs)
    }

    @Test
    fun smallDriftIsSameButSeekIsNot() {
        val a = NowPlaying.of(PlayerState(current = song, isPlaying = true, positionMs = 10_000), nowMs = 100_000)!!
        val drift = NowPlaying.of(PlayerState(current = song, isPlaying = true, positionMs = 10_400), nowMs = 101_000)!!
        val seek = NowPlaying.of(PlayerState(current = song, isPlaying = true, positionMs = 90_000), nowMs = 101_000)!!
        assertTrue(a.sameAs(drift))
        assertFalse(a.sameAs(seek))
        assertFalse(a.sameAs(null))
    }

    @Test
    fun activityContent() {
        val a = NowPlaying.of(PlayerState(current = song, isPlaying = true, positionMs = 1_000, durationMs = 200_000), nowMs = 10_000)!!.toActivity()
        assertEquals(2, a["type"]!!.jsonPrimitive.content.toInt())
        assertEquals("夜に駆ける", a["details"]!!.jsonPrimitive.content)
        assertEquals("YOASOBI", a["state"]!!.jsonPrimitive.content)
        assertEquals(9_000, a["timestamps"]!!.jsonObject["start"]!!.jsonPrimitive.long)
        assertEquals(209_000, a["timestamps"]!!.jsonObject["end"]!!.jsonPrimitive.long)
        assertEquals(song.thumbnailUrl, a["assets"]!!.jsonObject["large_image"]!!.jsonPrimitive.content)
        assertEquals("https://music.youtube.com/watch?v=abc123", a["buttons"]!!.jsonArray[0].jsonObject["url"]!!.jsonPrimitive.content)
        assertEquals("https://github.com/jet1202/K-tune2", a["buttons"]!!.jsonArray[1].jsonObject["url"]!!.jsonPrimitive.content)
    }

    @Test
    fun smbSongHasNoLinkOrImage() {
        val smb = song.copy(videoId = com.ktune.shared.network.SmbSongs.id("srv", "Music/a.flac"), thumbnailUrl = null)
        val a = NowPlaying.of(PlayerState(current = smb, isPlaying = true), nowMs = 0)!!.toActivity()
        // 曲へのリンクは無く、GitHub のボタンだけ
        assertEquals(listOf("https://github.com/jet1202/K-tune2"), a["buttons"]!!.jsonArray.map { it.jsonObject["url"]!!.jsonPrimitive.content })
        assertFalse("large_image" in a["assets"]!!.jsonObject)
    }

    @Test
    fun textFitsDiscordLimits() {
        assertEquals(2, NowPlaying.fit("A").length)
        assertEquals(128, NowPlaying.fit("あ".repeat(300)).length)
        assertEquals("曲名", NowPlaying.fit("  曲名 "))
    }
}
