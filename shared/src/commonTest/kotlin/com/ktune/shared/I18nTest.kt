package com.ktune.shared

import com.ktune.shared.i18n.AppLanguage
import com.ktune.shared.i18n.I18n
import com.ktune.shared.i18n.tr
import com.ktune.shared.player.EndAction
import com.ktune.shared.settings.AppSettings
import com.ktune.shared.storage.InMemoryKeyValueStore
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class I18nTest {
    @AfterTest
    fun reset() {
        I18n.language = AppLanguage.Japanese
    }

    @Test
    fun systemLanguageDecidesDefault() {
        assertEquals(AppLanguage.Japanese, AppLanguage.fromSystem("ja"))
        assertEquals(AppLanguage.Japanese, AppLanguage.fromSystem("JA"))
        assertEquals(AppLanguage.English, AppLanguage.fromSystem("en"))
        assertEquals(AppLanguage.English, AppLanguage.fromSystem("ko"))
        assertEquals(AppLanguage.Arabic, AppLanguage.fromSystem("ar"))
        assertEquals(AppLanguage.Arabic, AppLanguage.fromSystem("ar-EG"))
        assertEquals(AppLanguage.Esperanto, AppLanguage.fromSystem("eo"))
        assertEquals(AppLanguage.English, AppLanguage.fromSystem(""))
    }

    @Test
    fun settingChangesTextsAndIsSaved() {
        val kv = InMemoryKeyValueStore()
        val settings = AppSettings(kv)
        settings.update { it.copy(language = AppLanguage.English) }
        assertEquals("Play", tr("再生", "Play"))
        // 列挙型の表示名も、読むたびに今の言語になる
        assertEquals("Stop", EndAction.Stop.label)
        settings.update { it.copy(language = AppLanguage.Arabic) }
        assertEquals("تشغيل", tr("再生", "Play", "تشغيل", "Ludi"))
        assertEquals("إيقاف", EndAction.Stop.label)
        settings.update { it.copy(language = AppLanguage.Esperanto) }
        assertEquals("Ludi", tr("再生", "Play", "تشغيل", "Ludi"))
        // 訳がなければ英語
        assertEquals("Play", tr("再生", "Play"))
        settings.update { it.copy(language = AppLanguage.Japanese) }
        assertEquals("再生", tr("再生", "Play"))
        assertEquals("停止する", EndAction.Stop.label)
        // 次に起動したときも同じ言語
        settings.update { it.copy(language = AppLanguage.English) }
        I18n.language = AppLanguage.Japanese
        AppSettings(kv)
        assertEquals(AppLanguage.English, I18n.language)
    }
}
