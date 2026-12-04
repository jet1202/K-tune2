package com.ktune.android

import android.Manifest
import android.os.Build
import android.os.Bundle
import android.webkit.CookieManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.ktune.android.login.LoginScreen
import com.ktune.android.playback.AndroidPlayerController
import com.ktune.shared.ui.KtuneApp
import com.ktune.shared.ui.KtuneDarkColors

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
        player = AndroidPlayerController(this)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        setContent {
            var showLogin by rememberSaveable { mutableStateOf(false) }
            if (showLogin) {
                MaterialTheme(colorScheme = KtuneDarkColors) {
                    BackHandler { showLogin = false }
                    LoginScreen(
                        onLoggedIn = { session ->
                            app.sessionStore.save(session)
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
                    onLoginClick = { showLogin = true },
                    onLogout = {
                        app.sessionStore.clear()
                        app.youTube.applySession(null)
                        CookieManager.getInstance().removeAllCookies(null)
                    },
                )
            }
        }
    }

    override fun onDestroy() {
        player.release()
        super.onDestroy()
    }
}
