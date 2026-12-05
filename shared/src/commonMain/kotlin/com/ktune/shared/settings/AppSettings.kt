package com.ktune.shared.settings

import com.ktune.shared.player.EndAction
import com.ktune.shared.player.VolumeLeveler
import com.ktune.shared.storage.KeyValueStore
import com.ktune.shared.util.decodeOrNull
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** 音源の音質。 */
@Serializable
enum class StreamQuality(val label: String, val description: String) {
    High("高音質", "いちばん音質の良い音源"),
    Auto("自動", "YouTube に任せる"),
    Low("低音質", "通信量を節約"),
}

/** 画面の明るさ。 */
@Serializable
enum class ThemeMode(val label: String) {
    System("システムの設定に従う"),
    Dark("ダーク"),
    Light("ライト"),
}

/** ハイライトやシークバーに使える色。暗い背景用と明るい背景用で少し濃さを変える。 */
@Serializable
enum class AccentColor(val label: String, val onDark: Long, val onLight: Long) {
    Pink("ピンク", 0xFFFF5C7A, 0xFFD81B4A),
    Red("レッド", 0xFFFF5252, 0xFFD32F2F),
    Orange("オレンジ", 0xFFFF9E40, 0xFFE65100),
    Yellow("イエロー", 0xFFFFD54F, 0xFFB28704),
    Green("グリーン", 0xFF66D17A, 0xFF2E7D32),
    Teal("ティール", 0xFF4DD0C4, 0xFF00796B),
    Blue("ブルー", 0xFF64B5F6, 0xFF1565C0),
    Indigo("インディゴ", 0xFF8C9EFF, 0xFF3949AB),
    Purple("パープル", 0xFFC792EA, 0xFF7B1FA2),
    Gray("グレー", 0xFFBDBDBD, 0xFF616161),
}

/** アプリの設定。画面と再生サービスの両方から読む。 */
@Serializable
data class Settings(
    val endAction: EndAction = EndAction.Autoplay,
    val qualityWifi: StreamQuality = StreamQuality.High,
    val qualityMobile: StreamQuality = StreamQuality.Auto,
    val qualityDownload: StreamQuality = StreamQuality.High,
    /** 曲ごとの音量の差をなくす（ラウドネスノーマライズ）。 */
    val normalizeVolume: Boolean = true,
    /** 1曲の中の音量の変化を小さくする（小さい所を持ち上げ、大きい所を抑える）。 */
    val stableVolume: Boolean = false,
    /** 「音量を一定にする」の強さ。1 が 100%（0.1〜1）。 */
    val stableVolumeStrength: Float = VolumeLeveler.DEFAULT_AMOUNT,
    /** 左右の音を混ぜて、両耳から同じ音を出す。 */
    val mono: Boolean = false,
    /** 左右のバランス。-1 で左だけ、0 で中央、1 で右だけ。 */
    val balance: Float = 0f,
    val equalizerEnabled: Boolean = false,
    /** 各バンドの強さ（ミリベル）。空ならフラット。 */
    val equalizerLevels: List<Int> = emptyList(),
    /** 選んだプリセットの番号。手で調整したら -1。 */
    val equalizerPreset: Int = -1,
    /** 再生画面に巻き戻し・早送りボタンを出す。 */
    val seekButtons: Boolean = true,
    val seekBackSeconds: Int = 10,
    val seekForwardSeconds: Int = 10,
    /** Wi-Fi など従量制でない回線のときだけダウンロードする。 */
    val downloadWifiOnly: Boolean = true,
    /** 画面の明るさ。これまでの見た目に合わせて、最初はダーク。 */
    val themeMode: ThemeMode = ThemeMode.Dark,
    /** ボタンや選択中の項目などに使う色。 */
    val accentColor: AccentColor = AccentColor.Pink,
    /** 再生位置のバーの色。null ならハイライトカラーと同じ。 */
    val seekBarColor: AccentColor? = null,
    /** 歌詞を探す順番。 */
    val lyricsSources: List<SourceEntry> = SourceIds.lyricsBuiltins.map { SourceEntry(it) },
    /** 順番に関係なく、同期歌詞が見つかればそれを使う。 */
    val preferSyncedLyrics: Boolean = true,
    /** 曲の音声を取る順番。 */
    val songSources: List<SourceEntry> = SourceIds.songBuiltins.map { SourceEntry(it) },
    val songAddons: List<SongAddon> = emptyList(),
    /** 再生中の曲を Discord のプロフィールに出す（PC 版）。 */
    val discordPresence: Boolean = true,
    /** 起動したときに、新しいバージョンがあるか調べて知らせる。 */
    val checkUpdates: Boolean = true,
    /** 「この版は通知しない」を選んだバージョン（例：v0.10.2）。 */
    val skippedUpdate: String? = null,
)

/** 巻き戻し・早送りの秒数として選べる値。 */
val SeekSecondsChoices = listOf(5, 10, 15, 30)

class AppSettings(private val store: KeyValueStore) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val _state = MutableStateFlow(load())
    val state: StateFlow<Settings> = _state.asStateFlow()

    /** 設定を変えて保存する。 */
    fun update(transform: (Settings) -> Settings) {
        _state.update(transform)
        store.putString(KEY, json.encodeToString(Settings.serializer(), _state.value))
    }

    /**
     * 設定を変えるが、まだ保存しない。スライダーを動かしているあいだ、音にはすぐ反映しつつ、
     * 毎回保存しないようにするために使う。指を離したら [update] で保存する。
     */
    fun preview(transform: (Settings) -> Settings) {
        _state.update(transform)
    }

    fun setEndAction(action: EndAction) = update { it.copy(endAction = action) }

    private fun load(): Settings {
        json.decodeOrNull(Settings.serializer(), store.getString(KEY))?.let { return it }
        // v0.3 までは「キューの最後まで再生したら」だけを別に保存していた
        val oldEndAction = store.getString(OLD_KEY_END_ACTION)?.let { name -> EndAction.entries.firstOrNull { it.name == name } }
        return Settings(endAction = oldEndAction ?: EndAction.Autoplay)
    }

    private companion object {
        const val KEY = "settings"
        const val OLD_KEY_END_ACTION = "end_action"
    }
}

/** 端末のイコライザーの情報。プラットフォームごとに実装する。 */
interface EqualizerInfo {
    /** 各バンドの中心周波数（Hz）。 */
    val bandFrequencies: List<Int>
    /** 調整できる範囲（ミリベル）。 */
    val levelRange: IntRange
    val presetNames: List<String>
    fun presetLevels(index: Int): List<Int>
}
