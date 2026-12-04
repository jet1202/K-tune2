package com.ktune.shared.player

import com.ktune.shared.model.ResolvedStream

/** 再生中の曲の、音声についての情報。「詳細」に表示する。 */
data class PlaybackDetails(
    val videoId: String,
    /** 再生に使っている音源。まだ取得していなければ null。 */
    val stream: ResolvedStream? = null,
    /** デコード前の音声のチャンネル数（2ならステレオ音源）。 */
    val channelCount: Int? = null,
    val sampleRateHz: Int? = null,
    /** 音量の正規化で、実際に上げ下げした量（dB）。正規化しなかったら null。 */
    val gainDb: Double? = null,
    /** 小さい曲を持ち上げる量が、上限で打ち切られた。 */
    val gainLimited: Boolean = false,
    /** ダウンロード済みのファイルから再生している。 */
    val offline: Boolean = false,
    /** 「音量を一定にする」で、今かけている量（dB）。オフなら null。 */
    val stableGainDb: Double? = null,
)
