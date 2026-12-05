package com.ktune.desktop

import com.ktune.shared.ui.OssLibrary
import com.ktune.shared.ui.OssLicense

/** PC 版だけで使っているライブラリ（ライセンス画面に足す）。 */
val DESKTOP_LIBRARIES: List<OssLibrary> = listOf(
    OssLibrary("FFmpeg", "音声のデコード", "https://ffmpeg.org", OssLicense.Lgpl21),
    OssLibrary("JavaCV / JavaCPP", "FFmpeg を Java から使う", "https://github.com/bytedeco/javacv", OssLicense.Apache2),
    OssLibrary("KCEF", "ログイン用のアプリ内ブラウザ", "https://github.com/DATL4G/KCEF", OssLicense.Apache2),
    OssLibrary(
        "JCEF / Chromium Embedded Framework", "アプリ内ブラウザ", "https://github.com/chromiumembedded/java-cef", OssLicense.Bsd3,
        copyright = "Copyright (c) 2008-2024 Marshall A. Greenblatt. Portions Copyright (c) 2006-2009 Google Inc.\nAll rights reserved.",
    ),
    OssLibrary(
        "Chromium", "アプリ内ブラウザ（初めてログインするときにダウンロード）", "https://www.chromium.org", OssLicense.Bsd3,
        copyright = "Copyright 2015 The Chromium Authors",
    ),
    OssLibrary(
        "JogAmp GlueGen / JOGL", "アプリ内ブラウザの表示", "https://jogamp.org", OssLicense.Bsd2,
        copyright = "Copyright 2010 JogAmp Community. All rights reserved.",
    ),
    OssLibrary("JNA", "OS の機能の呼び出し（パスワードの保護など）", "https://github.com/java-native-access/jna", OssLicense.Apache2),
    OssLibrary("JNativeHook", "キーボードのメディアキー", "https://github.com/kwhat/jnativehook", OssLicense.Lgpl3),
    OssLibrary("OpenJDK", "アプリに同梱している Java の実行環境", "https://openjdk.org", OssLicense.Gpl2Classpath),
)
