package com.ktune.shared

/** アプリの名前やソースコードの場所。外部のサービスに名乗るときに使う。 */
object AppInfo {
    const val NAME = "K-tune2"
    const val SOURCE_URL = "https://github.com/virtual-ict-lab/K-tune2"

    /** 問い合わせ先（GitHub の noreply アドレス）。lrc.red の利用条件で求められている。 */
    const val CONTACT_EMAIL = "104339108+jet1202@users.noreply.github.com"

    /** 歌詞サービスやアドオンに送る User-Agent。 */
    const val USER_AGENT = "$NAME ($SOURCE_URL)"

    /** 連絡先も入れた User-Agent（lrc.red 用）。 */
    const val USER_AGENT_WITH_CONTACT = "$NAME ($SOURCE_URL; $CONTACT_EMAIL)"
}
