package com.ktune.android.playback

import android.content.Context
import android.media.AudioManager
import android.media.audiofx.Equalizer
import com.ktune.shared.i18n.tr
import com.ktune.shared.settings.AppSettings
import com.ktune.shared.settings.EqualizerInfo
import com.ktune.shared.settings.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * イコライザー。（音量の正規化は [GainAudioProcessor] で音声データに直接かける）
 * アプリ全体で1つの「音声セッション」を作り、再生サービスのプレイヤーもこのセッションを使う。
 */
class AudioEffects(context: Context, private val settings: AppSettings) {
    val audioSessionId: Int = (context.getSystemService(Context.AUDIO_SERVICE) as AudioManager).generateAudioSessionId()

    private val equalizer: Equalizer? = runCatching { Equalizer(0, audioSessionId) }.getOrNull()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** 端末にイコライザーが無ければ null。 */
    val equalizerInfo: EqualizerInfo? = equalizer?.let { eq -> runCatching { readInfo(eq) }.getOrNull() }

    init {
        scope.launch {
            settings.state
                .map { Triple(it.equalizerEnabled, it.equalizerLevels, it.equalizerPreset) }
                .distinctUntilChanged()
                .collect { applyEqualizer(settings.state.value) }
        }
    }

    private fun applyEqualizer(s: Settings) {
        val eq = equalizer ?: return
        runCatching {
            val bands = eq.numberOfBands.toInt()
            val levels = s.equalizerLevels.takeIf { it.size == bands } ?: List(bands) { 0 }
            levels.forEachIndexed { i, level -> eq.setBandLevel(i.toShort(), level.toShort()) }
            eq.enabled = s.equalizerEnabled
        }
    }

    private fun readInfo(eq: Equalizer): EqualizerInfo {
        val bands = eq.numberOfBands.toInt()
        val range = eq.bandLevelRange
        val frequencies = (0 until bands).map { eq.getCenterFreq(it.toShort()) / 1000 }
        val names = (0 until eq.numberOfPresets).map { presetLabel(eq.getPresetName(it.toShort())) }
        // プリセットごとの各バンドの強さを、一度当ててみて読み取っておく
        val presetLevels = (0 until eq.numberOfPresets).map { p ->
            eq.usePreset(p.toShort())
            (0 until bands).map { eq.getBandLevel(it.toShort()).toInt() }
        }
        (0 until bands).forEach { eq.setBandLevel(it.toShort(), 0) }
        return object : EqualizerInfo {
            override val bandFrequencies = frequencies
            override val levelRange = range[0].toInt()..range[1].toInt()
            override val presetNames = names
            override fun presetLevels(index: Int) = presetLevels.getOrElse(index) { List(bands) { 0 } }
        }
    }

    private fun presetLabel(raw: String): String = when (val name = raw.trim { it <= ' ' }) {
        "Normal" -> tr("ノーマル", "Normal", "عادي", "Normala")
        "Classical" -> tr("クラシック", "Classical", "كلاسيكي", "Klasika")
        "Dance" -> tr("ダンス", "Dance", "رقص", "Danco")
        "Flat" -> tr("フラット", "Flat", "مستوٍ", "Ebena")
        "Folk" -> tr("フォーク", "Folk", "فولك", "Popolmuziko")
        "Heavy Metal" -> tr("ヘヴィメタル", "Heavy Metal", "هيفي ميتال", "Peza metalo")
        "Hip Hop" -> tr("ヒップホップ", "Hip Hop", "هيب هوب", "Repo")
        "Jazz" -> tr("ジャズ", "Jazz", "جاز", "Ĵazo")
        "Pop" -> tr("ポップ", "Pop", "بوب", "Popmuziko")
        "Rock" -> tr("ロック", "Rock", "روك", "Roko")
        else -> name
    }

}
