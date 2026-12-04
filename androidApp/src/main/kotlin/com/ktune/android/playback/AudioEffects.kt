package com.ktune.android.playback

import android.content.Context
import android.media.AudioManager
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import com.ktune.shared.settings.AppSettings
import com.ktune.shared.settings.EqualizerInfo
import com.ktune.shared.settings.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * イコライザーと音量の正規化。
 * アプリ全体で1つの「音声セッション」を作り、再生サービスのプレイヤーもこのセッションを使う。
 */
class AudioEffects(context: Context, private val settings: AppSettings) {
    val audioSessionId: Int = (context.getSystemService(Context.AUDIO_SERVICE) as AudioManager).generateAudioSessionId()

    private val equalizer: Equalizer? = runCatching { Equalizer(0, audioSessionId) }.getOrNull()
    private val enhancer: LoudnessEnhancer? = runCatching { LoudnessEnhancer(audioSessionId) }.getOrNull()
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

    /**
     * 曲の大きさ（基準との差 dB）に合わせて音量をそろえる。
     * 大きい曲はプレイヤーの音量を下げ、小さい曲は LoudnessEnhancer で持ち上げる。
     */
    fun normalize(loudnessDb: Double?): Normalization {
        if (!settings.state.value.normalizeVolume || loudnessDb == null) {
            setBoost(0)
            return Normalization(volume = 1f, gainDb = null)
        }
        val gainDb = -loudnessDb
        return if (gainDb > 0) {
            val applied = if (enhancer != null) gainDb.coerceAtMost(MAX_BOOST_DB) else 0.0
            setBoost((applied * 100).roundToInt())
            Normalization(volume = 1f, gainDb = applied, limited = applied < gainDb)
        } else {
            setBoost(0)
            Normalization(volume = 10.0.pow(gainDb / 20).toFloat().coerceIn(0f, 1f), gainDb = gainDb)
        }
    }

    /**
     * @param volume プレイヤーに設定する音量（0〜1）
     * @param gainDb 実際に上げ下げした量。正規化しないときは null
     * @param limited 持ち上げる量が上限で打ち切られた
     */
    data class Normalization(val volume: Float, val gainDb: Double?, val limited: Boolean = false)

    private fun setBoost(millibels: Int) {
        val e = enhancer ?: return
        runCatching {
            e.setTargetGain(millibels)
            e.enabled = millibels > 0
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
        "Normal" -> "ノーマル"
        "Classical" -> "クラシック"
        "Dance" -> "ダンス"
        "Flat" -> "フラット"
        "Folk" -> "フォーク"
        "Heavy Metal" -> "ヘヴィメタル"
        "Hip Hop" -> "ヒップホップ"
        "Jazz" -> "ジャズ"
        "Pop" -> "ポップ"
        "Rock" -> "ロック"
        else -> name
    }

    private companion object {
        /** 小さい曲を持ち上げる上限。上げすぎると音が割れる。 */
        const val MAX_BOOST_DB = 6.0
    }
}
