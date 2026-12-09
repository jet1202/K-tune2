package com.ktune.shared

import com.ktune.shared.youtube.PlaylistRef
import com.ktune.shared.youtube.PlaylistUrl
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlaylistUrlTest {
    @Test
    fun musicPlaylist() {
        assertEquals(
            PlaylistRef("PLabcdefghijk12345"),
            PlaylistUrl.parse("https://music.youtube.com/playlist?list=PLabcdefghijk12345&si=XyZ123"),
        )
    }

    @Test
    fun mixFromWatchUrl() {
        val ref = PlaylistUrl.parse("https://www.youtube.com/watch?v=dQw4w9WgXcQ&list=RDdQw4w9WgXcQ&start_radio=1")
        assertEquals(PlaylistRef("RDdQw4w9WgXcQ", "dQw4w9WgXcQ"), ref)
        assertTrue(ref!!.isMix)
    }

    @Test
    fun shortUrlAndMobile() {
        assertEquals(PlaylistRef("RDAMVMdQw4w9WgXcQ", "dQw4w9WgXcQ"), PlaylistUrl.parse("youtu.be/dQw4w9WgXcQ?list=RDAMVMdQw4w9WgXcQ"))
        assertEquals(PlaylistRef("PLabcdefghijk12345"), PlaylistUrl.parse("https://m.youtube.com/playlist?list=PLabcdefghijk12345"))
    }

    @Test
    fun officialMusicPlaylistIsNotMix() {
        assertFalse(PlaylistRef("RDCLAK5uy_kmPRjHDECIcuVwnKsx2Ng7fyNgFKWNJFs").isMix)
    }

    @Test
    fun bareIds() {
        assertEquals(PlaylistRef("PLabcdefghijk12345"), PlaylistUrl.parse("  VLPLabcdefghijk12345 "))
        assertNull(PlaylistUrl.parse("ハルカ"))
    }

    @Test
    fun notPlaylists() {
        assertNull(PlaylistUrl.parse("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertNull(PlaylistUrl.parse("https://example.com/playlist?list=PLabcdefghijk12345"))
        assertNull(PlaylistUrl.parse(""))
    }
}
