package com.ktune.shared

import com.ktune.shared.model.Song
import com.ktune.shared.settings.Settings
import com.ktune.shared.settings.SongAddon
import com.ktune.shared.settings.SourceEntry
import com.ktune.shared.settings.SourceIds
import com.ktune.shared.settings.normalizeSources
import com.ktune.shared.youtube.SongAddonClient
import com.ktune.shared.youtube.StreamSource
import com.ktune.shared.youtube.streamSources
import kotlin.test.Test
import kotlin.test.assertEquals

class SourcesTest {
    private val song = Song("abc", "Take On Me (Official Video)", "a-ha", album = "Hunting High", durationText = "3:46")

    @Test fun addonUrlWithPlaceholders() {
        assertEquals(
            "https://x.test/s?id=abc&q=Take%20On%20Me&d=226",
            SongAddonClient.buildUrl("https://x.test/s?id={videoId}&q={title}&d={duration}", song),
        )
    }

    @Test fun addonUrlWithoutPlaceholders() {
        assertEquals(
            "https://x.test/s?videoId=abc&title=Take%20On%20Me&artist=a-ha&album=Hunting%20High&duration=226",
            SongAddonClient.buildUrl("https://x.test/s", song),
        )
    }

    @Test fun normalizeKeepsOrderAndAddsMissing() {
        val saved = listOf(SourceEntry(SourceIds.YOUTUBE, enabled = false), SourceEntry("gone"))
        assertEquals(
            listOf(SourceEntry(SourceIds.YOUTUBE, enabled = false), SourceEntry(SourceIds.YT_MUSIC)),
            normalizeSources(saved, SourceIds.songBuiltins),
        )
    }

    @Test fun streamSourcesFollowSettings() {
        val addon = SongAddon("a1", "My", "https://x.test")
        val s = Settings(
            songAddons = listOf(addon),
            songSources = listOf(SourceEntry(SourceIds.addon("a1")), SourceEntry(SourceIds.YT_MUSIC, enabled = false), SourceEntry(SourceIds.YOUTUBE)),
        )
        assertEquals(listOf(StreamSource.Addon(addon), StreamSource.YouTube), s.streamSources())
    }
}
