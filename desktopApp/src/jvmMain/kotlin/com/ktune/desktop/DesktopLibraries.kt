package com.ktune.desktop

import com.ktune.shared.ui.OssLibrary
import com.ktune.shared.ui.OssLicense

/** PC 版だけで使っているライブラリ（ライセンス画面に足す）。 */
val DESKTOP_LIBRARIES: List<OssLibrary> = listOf(
    OssLibrary("FFmpeg", "音声のデコード", "https://ffmpeg.org", OssLicense.Lgpl21),
    OssLibrary("JavaCV / JavaCPP", "FFmpeg を Java から使う", "https://github.com/bytedeco/javacv", OssLicense.Apache2),
    OssLibrary("JNA", "OS の機能の呼び出し（パスワードの保護など）", "https://github.com/java-native-access/jna", OssLicense.Apache2),
    OssLibrary("JNativeHook", "キーボードのメディアキー", "https://github.com/kwhat/jnativehook", OssLicense.Lgpl3),
    OssLibrary("OpenJDK", "アプリに同梱している Java の実行環境", "https://openjdk.org", OssLicense.Gpl2Classpath),
)
