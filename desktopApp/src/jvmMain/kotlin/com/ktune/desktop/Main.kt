package com.ktune.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.ApplicationScope
import androidx.compose.ui.window.Notification
import androidx.compose.ui.window.Tray
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState
import androidx.compose.ui.window.application
import androidx.compose.ui.window.isTraySupported
import androidx.compose.ui.window.rememberTrayState
import androidx.compose.ui.window.rememberWindowState
import com.ktune.desktop.login.EmbeddedBrowser
import com.ktune.desktop.login.LoginContent
import com.ktune.desktop.playback.AudioOutputs
import com.ktune.desktop.storage.AppDirs
import com.ktune.desktop.storage.FileKeyValueStore
import com.ktune.shared.player.SoftwareEqualizer
import com.ktune.shared.settings.EqualizerInfo
import com.ktune.shared.ui.ChoiceDialog
import com.ktune.shared.ui.KtuneApp
import com.ktune.shared.ui.KtuneTheme
import com.ktune.shared.ui.PlatformFeatures
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.io.File

fun main() {
    val app = DesktopApp()
    val windowStore = FileKeyValueStore(File(AppDirs.data, "window.json"))
    val mediaKeys = MediaKeys(app.player).apply { start() }
    application(exitProcessOnExit = true) {
        KtuneDesktop(app, windowStore, onExit = {
            mediaKeys.stop()
            app.close()
            EmbeddedBrowser.shutdown()
            exitApplication()
        })
    }
}

@Composable
private fun ApplicationScope.KtuneDesktop(app: DesktopApp, windowStore: FileKeyValueStore, onExit: () -> Unit) {
    val appSettings by app.settings.state.collectAsState()
    // トレイに要る値だけを見る（再生位置が変わるたびにトレイや窓を作り直さない）
    val tray by remember {
        app.player.state.map { TrayInfo(it.current?.let { s -> "${s.title} - ${s.artists}" }, it.current != null, it.isPlaying, it.hasNext) }
            .distinctUntilChanged()
    }.collectAsState(TrayInfo())
    var windowVisible by remember { mutableStateOf(true) }
    var showLogin by remember { mutableStateOf(false) }
    var choosingOutput by remember { mutableStateOf(false) }
    val icon = remember { appIcon() }
    val trayState = rememberTrayState()
    var toldAboutTray by remember { mutableStateOf(false) }

    val windowState = rememberWindowState(
        size = DpSize(
            (windowStore.getString("width")?.toFloatOrNull() ?: 520f).dp,
            (windowStore.getString("height")?.toFloatOrNull() ?: 900f).dp,
        ),
        position = windowStore.getString("x")?.toFloatOrNull()?.let { x ->
            windowStore.getString("y")?.toFloatOrNull()?.let { y -> WindowPosition(x.dp, y.dp) }
        } ?: WindowPosition.PlatformDefault,
    )
    RememberWindowBounds(windowState, windowStore)

    val platform = remember {
        PlatformFeatures(
            appVersion = System.getProperty("jpackage.app-version") ?: "開発版",
            openOutputSwitcher = { choosingOutput = true },
            equalizer = DesktopEqualizerInfo,
            playbackDetails = app.player.details,
            downloads = app.downloads,
            networkShares = app.smbShares,
            extraLibraries = DESKTOP_LIBRARIES,
            discordPresence = app.discord != null,
        )
    }

    if (isTraySupported) {
        Tray(
            icon = icon,
            state = trayState,
            tooltip = tray.nowPlaying ?: "K-tune2",
            onAction = { windowVisible = true },
        ) {
            Item(if (tray.isPlaying) "一時停止" else "再生", enabled = tray.hasSong, onClick = app.player::togglePlayPause)
            Item("次の曲", enabled = tray.hasNext, onClick = app.player::next)
            Item("前の曲", enabled = tray.hasSong, onClick = app.player::previous)
            Separator()
            Item("K-tune2 を開く", onClick = { windowVisible = true })
            Item("終了", onClick = onExit)
        }
    }

    Window(
        onCloseRequest = {
            // 再生中なら、窓を閉じてもトレイで再生を続ける（Android でアプリを閉じても再生が続くのと同じ）
            if (isTraySupported && app.player.state.value.isPlaying) {
                windowVisible = false
                if (!toldAboutTray) {
                    toldAboutTray = true
                    trayState.sendNotification(Notification("K-tune2", "再生を続けています。トレイのアイコンから開けます"))
                }
            } else {
                onExit()
            }
        },
        state = windowState,
        visible = windowVisible,
        title = "K-tune2",
        icon = icon,
    ) {
        window.minimumSize = java.awt.Dimension(380, 560)
        KtuneApp(
            youTube = app.youTube,
            player = app.player,
            pinStore = app.pinStore,
            settings = app.settings,
            playlistStore = app.playlistStore,
            accountStore = app.accountStore,
            onLoginClick = { showLogin = true },
            platform = platform,
        )
        if (choosingOutput) {
            KtuneTheme(appSettings) {
                ChoiceDialog(
                    title = "再生デバイス",
                    options = listOf<String?>(null) + AudioOutputs.names(),
                    selected = app.player.outputDevice,
                    label = { it ?: "システムの標準の出力" },
                    onSelect = { app.player.outputDevice = it },
                    onDismiss = { choosingOutput = false },
                )
            }
        }
    }

    if (showLogin) {
        Window(
            onCloseRequest = { showLogin = false },
            title = "YouTube Music にログイン",
            icon = icon,
            state = rememberWindowState(size = DpSize(520.dp, 760.dp)),
        ) {
            KtuneTheme(appSettings) {
                LoginContent(
                    onLoggedIn = { session ->
                        app.accountStore.add(session)
                        app.youTube.applySession(session)
                        showLogin = false
                    },
                    onCancel = { showLogin = false },
                )
            }
        }
    }
}

/** トレイに出す内容。 */
private data class TrayInfo(
    val nowPlaying: String? = null,
    val hasSong: Boolean = false,
    val isPlaying: Boolean = false,
    val hasNext: Boolean = false,
)

/** 窓の大きさと位置を覚えておき、次に開いたときに戻す。 */
@OptIn(kotlinx.coroutines.FlowPreview::class)
@Composable
private fun RememberWindowBounds(state: WindowState, store: FileKeyValueStore) {
    LaunchedEffect(state) {
        snapshotFlow { state.size to state.position }
            .debounce(500)
            .collect { (size, position) ->
                store.putString("width", size.width.value.toString())
                store.putString("height", size.height.value.toString())
                if (position is WindowPosition.Absolute) {
                    store.putString("x", position.x.value.toString())
                    store.putString("y", position.y.value.toString())
                }
            }
    }
}

/** PC 版のイコライザー（アプリ内で処理する。バンドとプリセットは Android の標準と同じ）。 */
private object DesktopEqualizerInfo : EqualizerInfo {
    override val bandFrequencies = SoftwareEqualizer.BAND_FREQUENCIES
    override val levelRange = SoftwareEqualizer.LEVEL_RANGE
    override val presetNames = SoftwareEqualizer.PRESETS.map { it.first }
    override fun presetLevels(index: Int) = SoftwareEqualizer.PRESETS.getOrNull(index)?.second?.map { it * 100 } ?: List(bandFrequencies.size) { 0 }
}

/** アプリのアイコン（resources/icon.png）。 */
private fun appIcon(): BitmapPainter {
    val bytes = DesktopApp::class.java.getResourceAsStream("/icon.png")!!.use { it.readAllBytes() }
    return BitmapPainter(org.jetbrains.skia.Image.makeFromEncoded(bytes).toComposeImageBitmap())
}
