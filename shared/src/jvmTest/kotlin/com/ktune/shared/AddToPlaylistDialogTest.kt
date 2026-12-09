package com.ktune.shared

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import com.ktune.shared.i18n.AppLanguage
import com.ktune.shared.i18n.I18n
import com.ktune.shared.model.CollectionKind
import com.ktune.shared.model.MusicItem
import com.ktune.shared.storage.LocalPlaylist
import com.ktune.shared.ui.AddToPlaylistDialog
import com.ktune.shared.ui.Load
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class AddToPlaylistDialogTest {
    private val ytPlaylist = MusicItem.CollectionItem("VLPLmine", "My YT mix", "Playlist", null, CollectionKind.Playlist)

    @BeforeTest
    fun english() {
        I18n.language = AppLanguage.English
    }

    @Test
    fun showsYouTubePlaylistsEvenWithoutLocalPlaylists() = runComposeUiTest {
        var added: String? = null
        setContent {
            AddToPlaylistDialog(
                songCount = 1,
                playlists = emptyList(),
                onAdd = {},
                onCreate = {},
                onDismiss = {},
                remote = Load.Ready(listOf(ytPlaylist)),
                onAddRemote = { added = it.browseId },
            )
        }
        // アプリ内のプレイリストがなくても、名前の入力画面に飛ばずに YouTube Music のプレイリストを出す
        onNodeWithText("My YT mix").assertIsDisplayed()
        onNodeWithText("New YouTube Music playlist").assertIsDisplayed()
        onNodeWithText("In app").assertIsDisplayed()
        onNodeWithText("My YT mix").performClick()
        assertEquals("VLPLmine", added)
    }

    @Test
    fun showsBothKinds() = runComposeUiTest {
        setContent {
            AddToPlaylistDialog(
                songCount = 1,
                playlists = listOf(LocalPlaylist("l1", "Local one")),
                onAdd = {},
                onCreate = {},
                onDismiss = {},
                remote = Load.Ready(listOf(ytPlaylist)),
            )
        }
        onNodeWithText("My YT mix").assertIsDisplayed()
        onNodeWithText("Local one").assertIsDisplayed()
    }

    @Test
    fun loadingAndFailureAreShown() = runComposeUiTest {
        var retried = 0
        setContent {
            AddToPlaylistDialog(
                songCount = 1,
                playlists = listOf(LocalPlaylist("l1", "Local one")),
                onAdd = {},
                onCreate = {},
                onDismiss = {},
                remote = Load.Failed("offline"),
                onRetryRemote = { retried++ },
            )
        }
        onNodeWithText("Couldn't load. Tap to retry").performClick()
        assertEquals(1, retried)
    }

    @Test
    fun notLoggedInShowsOnlyLocal() = runComposeUiTest {
        setContent {
            AddToPlaylistDialog(
                songCount = 1,
                playlists = listOf(LocalPlaylist("l1", "Local one")),
                onAdd = {},
                onCreate = {},
                onDismiss = {},
                remote = null,
            )
        }
        onNodeWithText("Local one").assertIsDisplayed()
        onNodeWithText("YouTube Music").assertDoesNotExist()
    }
}
