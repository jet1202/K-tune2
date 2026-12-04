package com.ktune.android

import android.app.Application
import com.ktune.android.session.PrefsPlayerConfigRepository
import com.ktune.android.session.PrefsSessionStore
import com.ktune.shared.youtube.YouTubeMusic

class KtuneApplication : Application() {
    lateinit var youTube: YouTubeMusic
        private set
    lateinit var sessionStore: PrefsSessionStore
        private set

    override fun onCreate() {
        super.onCreate()
        sessionStore = PrefsSessionStore(this)
        // applySession の中で再生の準備（prewarm）も裏で始まる
        youTube = YouTubeMusic(playerConfigRepository = PrefsPlayerConfigRepository(this))
            .apply { applySession(sessionStore.load()) }
    }
}
