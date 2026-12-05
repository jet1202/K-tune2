package com.ktune.desktop

import com.ktune.desktop.discord.DiscordPresence
import com.ktune.desktop.download.DesktopDownloads
import com.ktune.desktop.playback.DesktopPlayerController
import com.ktune.desktop.smb.SmbShares
import com.ktune.desktop.storage.AppDirs
import com.ktune.desktop.storage.EncryptedKeyValueStore
import com.ktune.desktop.storage.FileKeyValueStore
import com.ktune.desktop.storage.FilePlayerConfigRepository
import com.ktune.desktop.storage.Secrets
import com.ktune.shared.session.AccountStore
import com.ktune.shared.settings.AppSettings
import com.ktune.shared.settings.lyricsSourceOrder
import com.ktune.shared.storage.LocalPlaylistStore
import com.ktune.shared.storage.PinStore
import com.ktune.shared.youtube.YouTubeMusic
import com.ktune.shared.youtube.streamSources
import kotlinx.coroutines.flow.map
import java.io.File

/**
 * Discord Developer Portal で作ったアプリの ID（Application ID）。
 * Discord のプロフィールには、そのアプリの名前とアイコンで「〇〇を聴いています」と出る。
 */
private const val DISCORD_APPLICATION_ID = "1578699567506002021"

/** PC 版のアプリ全体で1つずつ持つもの（Android 版の KtuneApplication に当たる）。 */
class DesktopApp {
    private val secrets = Secrets()
    private fun store(name: String) = FileKeyValueStore(File(AppDirs.data, "$name.json"))

    /** ログイン情報（Cookie）を含むので、暗号化して保存する。 */
    val accountStore = AccountStore(EncryptedKeyValueStore(store("accounts"), secrets))
    /** 設定・ピン止め・プレイリスト（同じファイルを複数で開くと上書きし合うので、1つを共有する）。 */
    private val mainStore = store("settings")
    val settings = AppSettings(mainStore)
    val pinStore = PinStore(mainStore)
    val playlistStore = LocalPlaylistStore(mainStore)

    // PC には従量制の回線という区別が無いので、いつも Wi-Fi の音質を使う
    val youTube = YouTubeMusic(playerConfigRepository = FilePlayerConfigRepository(store("player_config"))).apply {
        qualityProvider = { settings.state.value.qualityWifi }
        songSourcesProvider = { settings.state.value.streamSources() }
        lyricsSourcesProvider = { settings.state.value.lyricsSourceOrder.filter { it.enabled }.map { it.id } }
        preferSyncedLyricsProvider = { settings.state.value.preferSyncedLyrics }
        applySession(accountStore.active?.session)
    }

    val downloads = DesktopDownloads(youTube, settings, store("downloads"), AppDirs.dir("downloads"))
    val smbShares = SmbShares(store("smb"), secrets)
    val player = DesktopPlayerController(youTube, settings, downloads, smbShares, store("player"))

    /** Discord に再生中の曲を出す。アプリの ID が決まっていなければ使わない。 */
    val discord: DiscordPresence? = DISCORD_APPLICATION_ID.takeIf { it.isNotBlank() }?.let { id ->
        DiscordPresence(id, player.state, settings.state.map { it.discordPresence })
    }

    init {
        // v0.11 までのアプリ内ブラウザ（Chromium）は使わなくなったので、残っていれば消して容量を空ける
        Thread({
            listOf("kcef-bundle", "kcef-cache").map { File(AppDirs.data, it) }.filter { it.exists() }.forEach { it.deleteRecursively() }
        }, "ktune-cleanup").apply { isDaemon = true }.start()
    }

    fun close() {
        discord?.close()
        player.release()
        youTube.close()
    }
}
