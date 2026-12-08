package com.ktune.shared.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ktune.shared.i18n.Tr
import com.ktune.shared.i18n.tr

/** ライセンスの種類。 */
enum class OssLicense(private val labelTr: Tr) {
    Apache2(Tr("Apache License 2.0", "Apache License 2.0", "Apache License 2.0", "Apache License 2.0")),
    Mit(Tr("MIT License", "MIT License", "MIT License", "MIT License")),
    BouncyCastle(Tr("Bouncy Castle License（MIT と同じ内容）", "Bouncy Castle License (same terms as MIT)", "Bouncy Castle License (بشروط MIT نفسها)", "Bouncy Castle License (samaj kondiĉoj kiel MIT)")),
    Gpl3(Tr("GNU General Public License v3.0", "GNU General Public License v3.0", "GNU General Public License v3.0", "GNU General Public License v3.0")),
    ;

    val label: String get() = labelTr.text
}

/**
 * アプリに入っているライブラリ。
 * @param copyright MIT 系のライセンスで、表示が必要な著作権表示
 */
data class OssLibrary(
    val name: String,
    val detail: String,
    val url: String,
    val license: OssLicense,
    val copyright: String? = null,
)

/** アプリに入っているライブラリの一覧（依存関係を調べて作成。ライブラリを増やしたら追加すること）。 */
val OSS_LIBRARIES: List<OssLibrary> get() = listOf(
    OssLibrary("InnerTubeX", tr("YouTube / YouTube Music との通信", "Talking to YouTube / YouTube Music", "الاتصال بـ YouTube / YouTube Music", "Komunikado kun YouTube / YouTube Music"), "https://github.com/MetrolistGroup/innertubex", OssLicense.Gpl3),
    OssLibrary("QuackJS", tr("InnerTubeX が使う JavaScript エンジン", "JavaScript engine used by InnerTubeX", "محرك JavaScript الذي يستخدمه InnerTubeX", "JavaScript-motoro uzata de InnerTubeX"), "https://github.com/MetrolistGroup/quackjs", OssLicense.Gpl3),
    OssLibrary(tr("Kotlin 標準ライブラリ", "Kotlin standard library", "مكتبة Kotlin القياسية", "Norma biblioteko de Kotlin"), "Kotlin", "https://github.com/JetBrains/kotlin", OssLicense.Apache2),
    OssLibrary("kotlinx.coroutines", tr("非同期処理", "Asynchronous programming", "البرمجة غير المتزامنة", "Nesinkrona programado"), "https://github.com/Kotlin/kotlinx.coroutines", OssLicense.Apache2),
    OssLibrary("kotlinx.serialization", tr("JSON の読み書き", "Reading and writing JSON", "قراءة وكتابة JSON", "Legado kaj skribado de JSON"), "https://github.com/Kotlin/kotlinx.serialization", OssLicense.Apache2),
    OssLibrary("Compose Multiplatform", tr("画面（Jetpack Compose を含む）", "UI (including Jetpack Compose)", "الواجهة (بما فيها Jetpack Compose)", "Fasado (inkluzive de Jetpack Compose)"), "https://github.com/JetBrains/compose-multiplatform", OssLicense.Apache2),
    OssLibrary("AndroidX", tr("Activity、Lifecycle、Core、AppCompat、MediaRouter など", "Activity, Lifecycle, Core, AppCompat, MediaRouter and more", "Activity وLifecycle وCore وAppCompat وMediaRouter وغيرها", "Activity, Lifecycle, Core, AppCompat, MediaRouter kaj pli"), "https://developer.android.com/jetpack/androidx", OssLicense.Apache2),
    OssLibrary("AndroidX Media3", tr("音楽の再生（ExoPlayer、MediaSession）", "Music playback (ExoPlayer, MediaSession)", "تشغيل الموسيقى (ExoPlayer وMediaSession)", "Muzikludado (ExoPlayer, MediaSession)"), "https://github.com/androidx/media", OssLicense.Apache2),
    OssLibrary("Ktor", tr("HTTP 通信", "HTTP client", "عميل HTTP", "HTTP-kliento"), "https://github.com/ktorio/ktor", OssLicense.Apache2),
    OssLibrary("OkHttp", tr("HTTP 通信", "HTTP client", "عميل HTTP", "HTTP-kliento"), "https://github.com/square/okhttp", OssLicense.Apache2),
    OssLibrary("Okio", tr("入出力", "I/O", "الإدخال والإخراج", "Enigo/eligo"), "https://github.com/square/okio", OssLicense.Apache2),
    OssLibrary("Coil", tr("画像の読み込み", "Image loading", "تحميل الصور", "Ŝargado de bildoj"), "https://github.com/coil-kt/coil", OssLicense.Apache2),
    OssLibrary("Accompanist Drawable Painter", tr("画像の表示", "Image display", "عرض الصور", "Montrado de bildoj"), "https://github.com/google/accompanist", OssLicense.Apache2),
    OssLibrary("Reorderable", tr("並べ替え", "Reorder", "إعادة الترتيب", "Reordigi"), "https://github.com/Calvin-LL/Reorderable", OssLicense.Apache2),
    OssLibrary("smbj", tr("共有フォルダ（SMB）への接続", "Connecting to shared folders (SMB)", "الاتصال بالمجلدات المشتركة (SMB)", "Konekto al komunaj dosierujoj (SMB)"), "https://github.com/hierynomus/smbj", OssLicense.Apache2),
    OssLibrary("asn-one", tr("smbj が使う ASN.1 の読み書き", "ASN.1 encoding used by smbj", "ترميز ASN.1 الذي يستخدمه smbj", "ASN.1-kodado uzata de smbj"), "https://github.com/hierynomus/asn-one", OssLicense.Apache2),
    OssLibrary(
        "MBassador", tr("smbj が使うイベント処理", "Event bus used by smbj", "ناقل الأحداث الذي يستخدمه smbj", "Eventbuso uzata de smbj"), "https://github.com/bennidi/mbassador", OssLicense.Mit,
        copyright = "Copyright (c) 2012 Benjamin Diedrichsen",
    ),
    OssLibrary(
        "Bouncy Castle", tr("smbj が使う暗号処理", "Cryptography used by smbj", "التشفير الذي يستخدمه smbj", "Ĉifrado uzata de smbj"), "https://www.bouncycastle.org", OssLicense.BouncyCastle,
        copyright = "Copyright (c) 2000-2024 The Legion of the Bouncy Castle Inc. (https://www.bouncycastle.org)",
    ),
    OssLibrary(
        "SLF4J", tr("ログ出力のインターフェース", "Logging facade", "واجهة التسجيل", "Protokola fasado"), "https://www.slf4j.org", OssLicense.Mit,
        copyright = "Copyright (c) 2004-2023 QOS.ch\nAll rights reserved.",
    ),
    OssLibrary("Guava", tr("Google のコアライブラリ（failureaccess、listenablefuture を含む）", "Google core libraries (including failureaccess and listenablefuture)", "مكتبات Google الأساسية (بما فيها failureaccess وlistenablefuture)", "Kernaj bibliotekoj de Google (inkluzive de failureaccess kaj listenablefuture)"), "https://github.com/google/guava", OssLicense.Apache2),
    OssLibrary("kaml", tr("YAML の読み込み", "YAML parsing", "تحليل YAML", "Analizo de YAML"), "https://github.com/charleskorn/kaml", OssLicense.Apache2),
    OssLibrary("snakeyaml-engine-kmp", tr("YAML の読み込み", "YAML parsing", "تحليل YAML", "Analizo de YAML"), "https://github.com/krzema12/snakeyaml-engine-kmp", OssLicense.Apache2),
    OssLibrary("urlencoder", tr("URL のエンコード", "URL encoding", "ترميز الروابط", "URL-kodado"), "https://github.com/ethauvin/urlencoder", OssLicense.Apache2),
    OssLibrary("JetBrains Java Annotations", tr("注釈", "Annotations", "التعليقات التوضيحية", "Prinotoj"), "https://github.com/JetBrains/java-annotations", OssLicense.Apache2),
    OssLibrary("JSpecify", tr("注釈", "Annotations", "التعليقات التوضيحية", "Prinotoj"), "https://jspecify.dev", OssLicense.Apache2),
    OssLibrary("Error Prone Annotations", tr("注釈", "Annotations", "التعليقات التوضيحية", "Prinotoj"), "https://github.com/google/error-prone", OssLicense.Apache2),
    OssLibrary("J2ObjC Annotations", tr("注釈", "Annotations", "التعليقات التوضيحية", "Prinotoj"), "https://github.com/google/j2objc", OssLicense.Apache2),
    OssLibrary("JSR 305", tr("注釈", "Annotations", "التعليقات التوضيحية", "Prinotoj"), "https://github.com/findbugsproject/findbugs", OssLicense.Apache2),
    OssLibrary(
        "Checker Framework Qualifiers", tr("注釈", "Annotations", "التعليقات التوضيحية", "Prinotoj"), "https://github.com/typetools/checker-framework", OssLicense.Mit,
        copyright = "Copyright 2004-present by the Checker Framework developers",
    ),
)

/** 使っているライブラリと、そのライセンス。 */
@Composable
fun LicensesScreen(contentPadding: PaddingValues) {
    var showing by remember { mutableStateOf<OssLibrary?>(null) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding) {
        item {
            Text(
                tr("K-tune2 は GNU General Public License v3.0 で公開しています。", "K-tune2 is released under the GNU General Public License v3.0. ", "يُنشر K-tune2 بموجب رخصة GNU General Public License v3.0. ", "K-tune2 estas eldonita laŭ la GNU General Public License v3.0. ") +
                    tr("ソースコードは github.com/virtual-ict-lab/K-tune2 にあります。\n\n", "The source code is at github.com/virtual-ict-lab/K-tune2.\n\n", "الشيفرة المصدرية على github.com/virtual-ict-lab/K-tune2.\n\n", "La fontkodo troviĝas ĉe github.com/virtual-ict-lab/K-tune2.\n\n") +
                    tr("このアプリは、次のオープンソースのライブラリを使っています。押すとライセンスを表示します。", "This app uses the following open source libraries. Tap one to see its license.", "يستخدم هذا التطبيق المكتبات مفتوحة المصدر التالية. اضغط على إحداها لعرض ترخيصها.", "Ĉi tiu aplikaĵo uzas la jenajn malfermkodajn bibliotekojn. Tuŝetu unu por vidi ĝian permesilon."),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            )
        }
        items(OSS_LIBRARIES, key = { it.name }) { lib ->
            Column(
                Modifier.fillMaxWidth().clickable { showing = lib }.padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Text(lib.name, style = MaterialTheme.typography.bodyLarge)
                Text(lib.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(lib.license.label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
        }
    }

    showing?.let { lib ->
        AlertDialog(
            onDismissRequest = { showing = null },
            title = { Text(lib.name) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(lib.url, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    Text(lib.license.label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp, bottom = 8.dp))
                    Text(reflow(licenseText(lib)), style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = { TextButton(onClick = { showing = null }) { Text(tr("閉じる", "Close", "إغلاق", "Fermi")) } },
        )
    }
}

/** 決まった幅で改行してある文を、段落ごとに1行につなげる（画面の幅で折り返せるように）。 */
internal fun reflow(text: String): String =
    text.split(Regex("\\n\\s*\\n")).joinToString("\n\n") { para ->
        para.lines().map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" ")
    }

/** ライブラリのライセンスの本文。 */
fun licenseText(lib: OssLibrary): String = when (lib.license) {
    OssLicense.Apache2 -> APACHE_2_0
    OssLicense.Mit, OssLicense.BouncyCastle -> lib.copyright.orEmpty() + "\n\n" + MIT_PERMISSION
    OssLicense.Gpl3 -> GPL_3_0_NOTICE
}

private const val MIT_PERMISSION = """Permission is hereby granted, free of charge, to any person obtaining a copy of this software and associated documentation files (the "Software"), to deal in the Software without restriction, including without limitation the rights to use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies of the Software, and to permit persons to whom the Software is furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE."""

private const val GPL_3_0_NOTICE = """This program is free software: you can redistribute it and/or modify it under the terms of the GNU General Public License as published by the Free Software Foundation, version 3 of the License.

This program is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU General Public License for more details.

The full text of the GNU General Public License v3.0 is available at https://www.gnu.org/licenses/gpl-3.0.txt and in the LICENSE file of the K-tune2 source code (https://github.com/virtual-ict-lab/K-tune2)."""

private const val APACHE_2_0 = """                                 Apache License
                           Version 2.0, January 2004
                        http://www.apache.org/licenses/

   TERMS AND CONDITIONS FOR USE, REPRODUCTION, AND DISTRIBUTION

   1. Definitions.

      "License" shall mean the terms and conditions for use, reproduction,
      and distribution as defined by Sections 1 through 9 of this document.

      "Licensor" shall mean the copyright owner or entity authorized by
      the copyright owner that is granting the License.

      "Legal Entity" shall mean the union of the acting entity and all
      other entities that control, are controlled by, or are under common
      control with that entity. For the purposes of this definition,
      "control" means (i) the power, direct or indirect, to cause the
      direction or management of such entity, whether by contract or
      otherwise, or (ii) ownership of fifty percent (50%) or more of the
      outstanding shares, or (iii) beneficial ownership of such entity.

      "You" (or "Your") shall mean an individual or Legal Entity
      exercising permissions granted by this License.

      "Source" form shall mean the preferred form for making modifications,
      including but not limited to software source code, documentation
      source, and configuration files.

      "Object" form shall mean any form resulting from mechanical
      transformation or translation of a Source form, including but
      not limited to compiled object code, generated documentation,
      and conversions to other media types.

      "Work" shall mean the work of authorship, whether in Source or
      Object form, made available under the License, as indicated by a
      copyright notice that is included in or attached to the work
      (an example is provided in the Appendix below).

      "Derivative Works" shall mean any work, whether in Source or Object
      form, that is based on (or derived from) the Work and for which the
      editorial revisions, annotations, elaborations, or other modifications
      represent, as a whole, an original work of authorship. For the purposes
      of this License, Derivative Works shall not include works that remain
      separable from, or merely link (or bind by name) to the interfaces of,
      the Work and Derivative Works thereof.

      "Contribution" shall mean any work of authorship, including
      the original version of the Work and any modifications or additions
      to that Work or Derivative Works thereof, that is intentionally
      submitted to Licensor for inclusion in the Work by the copyright owner
      or by an individual or Legal Entity authorized to submit on behalf of
      the copyright owner. For the purposes of this definition, "submitted"
      means any form of electronic, verbal, or written communication sent
      to the Licensor or its representatives, including but not limited to
      communication on electronic mailing lists, source code control systems,
      and issue tracking systems that are managed by, or on behalf of, the
      Licensor for the purpose of discussing and improving the Work, but
      excluding communication that is conspicuously marked or otherwise
      designated in writing by the copyright owner as "Not a Contribution."

      "Contributor" shall mean Licensor and any individual or Legal Entity
      on behalf of whom a Contribution has been received by Licensor and
      subsequently incorporated within the Work.

   2. Grant of Copyright License. Subject to the terms and conditions of
      this License, each Contributor hereby grants to You a perpetual,
      worldwide, non-exclusive, no-charge, royalty-free, irrevocable
      copyright license to reproduce, prepare Derivative Works of,
      publicly display, publicly perform, sublicense, and distribute the
      Work and such Derivative Works in Source or Object form.

   3. Grant of Patent License. Subject to the terms and conditions of
      this License, each Contributor hereby grants to You a perpetual,
      worldwide, non-exclusive, no-charge, royalty-free, irrevocable
      (except as stated in this section) patent license to make, have made,
      use, offer to sell, sell, import, and otherwise transfer the Work,
      where such license applies only to those patent claims licensable
      by such Contributor that are necessarily infringed by their
      Contribution(s) alone or by combination of their Contribution(s)
      with the Work to which such Contribution(s) was submitted. If You
      institute patent litigation against any entity (including a
      cross-claim or counterclaim in a lawsuit) alleging that the Work
      or a Contribution incorporated within the Work constitutes direct
      or contributory patent infringement, then any patent licenses
      granted to You under this License for that Work shall terminate
      as of the date such litigation is filed.

   4. Redistribution. You may reproduce and distribute copies of the
      Work or Derivative Works thereof in any medium, with or without
      modifications, and in Source or Object form, provided that You
      meet the following conditions:

      (a) You must give any other recipients of the Work or
          Derivative Works a copy of this License; and

      (b) You must cause any modified files to carry prominent notices
          stating that You changed the files; and

      (c) You must retain, in the Source form of any Derivative Works
          that You distribute, all copyright, patent, trademark, and
          attribution notices from the Source form of the Work,
          excluding those notices that do not pertain to any part of
          the Derivative Works; and

      (d) If the Work includes a "NOTICE" text file as part of its
          distribution, then any Derivative Works that You distribute must
          include a readable copy of the attribution notices contained
          within such NOTICE file, excluding those notices that do not
          pertain to any part of the Derivative Works, in at least one
          of the following places: within a NOTICE text file distributed
          as part of the Derivative Works; within the Source form or
          documentation, if provided along with the Derivative Works; or,
          within a display generated by the Derivative Works, if and
          wherever such third-party notices normally appear. The contents
          of the NOTICE file are for informational purposes only and
          do not modify the License. You may add Your own attribution
          notices within Derivative Works that You distribute, alongside
          or as an addendum to the NOTICE text from the Work, provided
          that such additional attribution notices cannot be construed
          as modifying the License.

      You may add Your own copyright statement to Your modifications and
      may provide additional or different license terms and conditions
      for use, reproduction, or distribution of Your modifications, or
      for any such Derivative Works as a whole, provided Your use,
      reproduction, and distribution of the Work otherwise complies with
      the conditions stated in this License.

   5. Submission of Contributions. Unless You explicitly state otherwise,
      any Contribution intentionally submitted for inclusion in the Work
      by You to the Licensor shall be under the terms and conditions of
      this License, without any additional terms or conditions.
      Notwithstanding the above, nothing herein shall supersede or modify
      the terms of any separate license agreement you may have executed
      with Licensor regarding such Contributions.

   6. Trademarks. This License does not grant permission to use the trade
      names, trademarks, service marks, or product names of the Licensor,
      except as required for reasonable and customary use in describing the
      origin of the Work and reproducing the content of the NOTICE file.

   7. Disclaimer of Warranty. Unless required by applicable law or
      agreed to in writing, Licensor provides the Work (and each
      Contributor provides its Contributions) on an "AS IS" BASIS,
      WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or
      implied, including, without limitation, any warranties or conditions
      of TITLE, NON-INFRINGEMENT, MERCHANTABILITY, or FITNESS FOR A
      PARTICULAR PURPOSE. You are solely responsible for determining the
      appropriateness of using or redistributing the Work and assume any
      risks associated with Your exercise of permissions under this License.

   8. Limitation of Liability. In no event and under no legal theory,
      whether in tort (including negligence), contract, or otherwise,
      unless required by applicable law (such as deliberate and grossly
      negligent acts) or agreed to in writing, shall any Contributor be
      liable to You for damages, including any direct, indirect, special,
      incidental, or consequential damages of any character arising as a
      result of this License or out of the use or inability to use the
      Work (including but not limited to damages for loss of goodwill,
      work stoppage, computer failure or malfunction, or any and all
      other commercial damages or losses), even if such Contributor
      has been advised of the possibility of such damages.

   9. Accepting Warranty or Additional Liability. While redistributing
      the Work or Derivative Works thereof, You may choose to offer,
      and charge a fee for, acceptance of support, warranty, indemnity,
      or other liability obligations and/or rights consistent with this
      License. However, in accepting such obligations, You may act only
      on Your own behalf and on Your sole responsibility, not on behalf
      of any other Contributor, and only if You agree to indemnify,
      defend, and hold each Contributor harmless for any liability
      incurred by, or claims asserted against, such Contributor by reason
      of your accepting any such warranty or additional liability.

   END OF TERMS AND CONDITIONS"""
