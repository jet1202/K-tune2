package com.ktune.android

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.mediarouter.app.SystemOutputSwitcherDialogController
import com.ktune.android.login.LoginScreen
import com.ktune.android.playback.AndroidPlayerController
import com.ktune.shared.ui.KtuneApp
import com.ktune.shared.ui.KtuneTheme
import com.ktune.shared.ui.PlatformFeatures
import com.ktune.shared.ui.isDarkTheme

class MainActivity : ComponentActivity() {
    private lateinit var player: AndroidPlayerController

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* 拒否されても再生はできる */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        // 暗い背景なので、ステータスバーのアイコンを白にする
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        val app = application as KtuneApplication
        player = AndroidPlayerController(this, app.settings)
        val platform = PlatformFeatures(
            appVersion = packageManager.getPackageInfo(packageName, 0).versionName.orEmpty(),
            openOutputSwitcher = ::openOutputSwitcher,
            equalizer = app.audioEffects.equalizerInfo,
            playbackDetails = app.playbackDetails,
            downloads = app.downloads,
            networkShares = app.smbShares,
            sleepTimer = app.sleepTimer,
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        setContent {
            val appSettings by app.settings.state.collectAsState()
            val dark = appSettings.isDarkTheme()
            // テーマに合わせて、ステータスバーなどのアイコンを白か黒にする
            DisposableEffect(dark) {
                val transparent = android.graphics.Color.TRANSPARENT
                val style = if (dark) SystemBarStyle.dark(transparent) else SystemBarStyle.light(transparent, transparent)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose { }
            }
            var showLogin by rememberSaveable { mutableStateOf(false) }
            if (showLogin) {
                KtuneTheme(appSettings) {
                    BackHandler { showLogin = false }
                    LoginScreen(
                        onLoggedIn = { session ->
                            app.accountStore.add(session)
                            app.youTube.applySession(session)
                            showLogin = false
                        },
                        onCancel = { showLogin = false },
                    )
                }
            } else {
                KtuneApp(
                    youTube = app.youTube,
                    player = player,
                    pinStore = app.pinStore,
                    sharedPlaylistStore = app.sharedPlaylistStore,
                    searchHistoryStore = app.searchHistoryStore,
                    playlistStore = app.playlistStore,
                    settings = app.settings,
                    platform = platform,
                    accountStore = app.accountStore,
                    onLoginClick = { showLogin = true },
                )
            }
        }
    }

    /** 再生デバイス（スピーカー・Bluetooth など）の切り替え画面を開く。 */
    private fun openOutputSwitcher() {
        if (!SystemOutputSwitcherDialogController.showDialog(this)) {
            startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
        }
    }

    override fun onDestroy() {
        player.release()
        super.onDestroy()
    }
}
