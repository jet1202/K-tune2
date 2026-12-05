package com.ktune.desktop

import com.github.kwhat.jnativehook.GlobalScreen
import com.github.kwhat.jnativehook.keyboard.NativeKeyEvent
import com.github.kwhat.jnativehook.keyboard.NativeKeyListener
import com.ktune.desktop.storage.AppDirs
import com.ktune.shared.player.PlayerController
import java.util.logging.Level
import java.util.logging.Logger
import javax.swing.SwingUtilities

/**
 * キーボードのメディアキー（再生・一時停止、次の曲、前の曲）で操作する。窓が裏にあっても効く。
 * Mac では「アクセシビリティ」の許可を求められるため使わない（Mac は OS 側の操作に任せる）。
 */
class MediaKeys(private val player: PlayerController) {
    private var started = false

    private val listener = object : NativeKeyListener {
        override fun nativeKeyPressed(e: NativeKeyEvent) {
            val action: (() -> Unit)? = when (e.keyCode) {
                NativeKeyEvent.VC_MEDIA_PLAY -> player::togglePlayPause
                NativeKeyEvent.VC_MEDIA_NEXT -> player::next
                NativeKeyEvent.VC_MEDIA_PREVIOUS -> player::previous
                else -> null
            }
            action?.let { SwingUtilities.invokeLater(it) }
        }
    }

    fun start() {
        if (AppDirs.isMac) return
        runCatching {
            Logger.getLogger(GlobalScreen::class.java.packageName).apply {
                level = Level.OFF
                useParentHandlers = false
            }
            GlobalScreen.registerNativeHook()
            GlobalScreen.addNativeKeyListener(listener)
            started = true
        }
    }

    fun stop() {
        if (!started) return
        runCatching {
            GlobalScreen.removeNativeKeyListener(listener)
            GlobalScreen.unregisterNativeHook()
        }
        started = false
    }
}
