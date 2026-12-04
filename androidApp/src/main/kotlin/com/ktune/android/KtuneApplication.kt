package com.ktune.android

import android.app.Application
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
        youTube = YouTubeMusic().apply { applySession(sessionStore.load()) }
    }
}
