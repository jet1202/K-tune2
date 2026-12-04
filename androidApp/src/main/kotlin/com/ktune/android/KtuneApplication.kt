package com.ktune.android

import android.app.Application
import com.ktune.android.session.PrefsPlayerConfigRepository
import com.ktune.android.session.PrefsKeyValueStore
import com.ktune.android.session.PrefsSessionStore
import com.ktune.shared.settings.AppSettings
import com.ktune.shared.storage.PinStore
import com.ktune.shared.youtube.YouTubeMusic

class KtuneApplication : Application() {
    lateinit var youTube: YouTubeMusic
        private set
    lateinit var sessionStore: PrefsSessionStore
        private set
    lateinit var settings: AppSettings
        private set
    lateinit var pinStore: PinStore
        private set

    override fun onCreate() {
        super.onCreate()
        sessionStore = PrefsSessionStore(this)
        val store = PrefsKeyValueStore(this)
        settings = AppSettings(store)
        pinStore = PinStore(store)
        // applySession の中で再生の準備（prewarm）も裏で始まる
        youTube = YouTubeMusic(playerConfigRepository = PrefsPlayerConfigRepository(this))
            .apply { applySession(sessionStore.load()) }
    }
}
