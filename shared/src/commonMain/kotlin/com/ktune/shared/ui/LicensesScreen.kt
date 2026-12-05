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

/** ライセンスの種類。 */
enum class OssLicense(val label: String) {
    Apache2("Apache License 2.0"),
    Mit("MIT License"),
    BouncyCastle("Bouncy Castle License（MIT と同じ内容）"),
    Gpl3("GNU General Public License v3.0"),
    Lgpl21("GNU Lesser General Public License v2.1 以降"),
    Lgpl3("GNU Lesser General Public License v3.0"),
    Bsd2("BSD 2-Clause License"),
    Bsd3("BSD 3-Clause License"),
    Gpl2Classpath("GNU General Public License v2.0（Classpath Exception 付き）"),
}

/** 著作権表示が必要なライセンス（本文の前に [OssLibrary.copyright] を付ける）。 */
val OssLicense.needsCopyright: Boolean
    get() = this == OssLicense.Mit || this == OssLicense.BouncyCastle || this == OssLicense.Bsd2 || this == OssLicense.Bsd3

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
val OSS_LIBRARIES: List<OssLibrary> = listOf(
    OssLibrary("InnerTubeX", "YouTube / YouTube Music との通信", "https://github.com/MetrolistGroup/innertubex", OssLicense.Gpl3),
    OssLibrary("QuackJS", "InnerTubeX が使う JavaScript エンジン", "https://github.com/MetrolistGroup/quackjs", OssLicense.Gpl3),
    OssLibrary("Kotlin 標準ライブラリ", "Kotlin", "https://github.com/JetBrains/kotlin", OssLicense.Apache2),
    OssLibrary("kotlinx.coroutines", "非同期処理", "https://github.com/Kotlin/kotlinx.coroutines", OssLicense.Apache2),
    OssLibrary("kotlinx.serialization", "JSON の読み書き", "https://github.com/Kotlin/kotlinx.serialization", OssLicense.Apache2),
    OssLibrary("Compose Multiplatform", "画面（Jetpack Compose を含む）", "https://github.com/JetBrains/compose-multiplatform", OssLicense.Apache2),
    OssLibrary("AndroidX", "Activity、Lifecycle、Core、AppCompat、MediaRouter など", "https://developer.android.com/jetpack/androidx", OssLicense.Apache2),
    OssLibrary("AndroidX Media3", "音楽の再生（ExoPlayer、MediaSession）", "https://github.com/androidx/media", OssLicense.Apache2),
    OssLibrary("Ktor", "HTTP 通信", "https://github.com/ktorio/ktor", OssLicense.Apache2),
    OssLibrary("OkHttp", "HTTP 通信", "https://github.com/square/okhttp", OssLicense.Apache2),
    OssLibrary("Okio", "入出力", "https://github.com/square/okio", OssLicense.Apache2),
    OssLibrary("Coil", "画像の読み込み", "https://github.com/coil-kt/coil", OssLicense.Apache2),
    OssLibrary("Accompanist Drawable Painter", "画像の表示", "https://github.com/google/accompanist", OssLicense.Apache2),
    OssLibrary("Reorderable", "並べ替え", "https://github.com/Calvin-LL/Reorderable", OssLicense.Apache2),
    OssLibrary("smbj", "共有フォルダ（SMB）への接続", "https://github.com/hierynomus/smbj", OssLicense.Apache2),
    OssLibrary("asn-one", "smbj が使う ASN.1 の読み書き", "https://github.com/hierynomus/asn-one", OssLicense.Apache2),
    OssLibrary(
        "MBassador", "smbj が使うイベント処理", "https://github.com/bennidi/mbassador", OssLicense.Mit,
        copyright = "Copyright (c) 2012 Benjamin Diedrichsen",
    ),
    OssLibrary(
        "Bouncy Castle", "smbj が使う暗号処理", "https://www.bouncycastle.org", OssLicense.BouncyCastle,
        copyright = "Copyright (c) 2000-2024 The Legion of the Bouncy Castle Inc. (https://www.bouncycastle.org)",
    ),
    OssLibrary(
        "SLF4J", "ログ出力のインターフェース", "https://www.slf4j.org", OssLicense.Mit,
        copyright = "Copyright (c) 2004-2023 QOS.ch\nAll rights reserved.",
    ),
    OssLibrary("Guava", "Google のコアライブラリ（failureaccess、listenablefuture を含む）", "https://github.com/google/guava", OssLicense.Apache2),
    OssLibrary("kaml", "YAML の読み込み", "https://github.com/charleskorn/kaml", OssLicense.Apache2),
    OssLibrary("snakeyaml-engine-kmp", "YAML の読み込み", "https://github.com/krzema12/snakeyaml-engine-kmp", OssLicense.Apache2),
    OssLibrary("urlencoder", "URL のエンコード", "https://github.com/ethauvin/urlencoder", OssLicense.Apache2),
    OssLibrary("JetBrains Java Annotations", "注釈", "https://github.com/JetBrains/java-annotations", OssLicense.Apache2),
    OssLibrary("JSpecify", "注釈", "https://jspecify.dev", OssLicense.Apache2),
    OssLibrary("Error Prone Annotations", "注釈", "https://github.com/google/error-prone", OssLicense.Apache2),
    OssLibrary("J2ObjC Annotations", "注釈", "https://github.com/google/j2objc", OssLicense.Apache2),
    OssLibrary("JSR 305", "注釈", "https://github.com/findbugsproject/findbugs", OssLicense.Apache2),
    OssLibrary(
        "Checker Framework Qualifiers", "注釈", "https://github.com/typetools/checker-framework", OssLicense.Mit,
        copyright = "Copyright 2004-present by the Checker Framework developers",
    ),
)

/** 使っているライブラリと、そのライセンス。 */
@Composable
fun LicensesScreen(contentPadding: PaddingValues, extraLibraries: List<OssLibrary> = emptyList()) {
    val libraries = remember(extraLibraries) { OSS_LIBRARIES + extraLibraries }
    var showing by remember { mutableStateOf<OssLibrary?>(null) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding) {
        item {
            Text(
                "K-tune2 は GNU General Public License v3.0 で公開しています。" +
                    "ソースコードは github.com/jet1202/K-tune2 にあります。\n\n" +
                    "このアプリは、次のオープンソースのライブラリを使っています。押すとライセンスを表示します。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            )
        }
        items(libraries, key = { it.name }) { lib ->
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
            confirmButton = { TextButton(onClick = { showing = null }) { Text("閉じる") } },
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
    OssLicense.Lgpl21 -> lgplNotice("2.1 of the License, or (at your option) any later version", "https://www.gnu.org/licenses/old-licenses/lgpl-2.1.txt")
    OssLicense.Lgpl3 -> lgplNotice("3 of the License", "https://www.gnu.org/licenses/lgpl-3.0.txt")
    OssLicense.Bsd2 -> lib.copyright.orEmpty() + "\n\n" + BSD_CONDITIONS + "\n\n" + BSD_DISCLAIMER
    OssLicense.Bsd3 -> lib.copyright.orEmpty() + "\n\n" + BSD_CONDITIONS + "\n\n" + BSD_THIRD_CLAUSE + "\n\n" + BSD_DISCLAIMER
    OssLicense.Gpl2Classpath -> GPL_2_CLASSPATH_NOTICE
}

private fun lgplNotice(version: String, url: String) = """This library is free software; you can redistribute it and/or modify it under the terms of the GNU Lesser General Public License as published by the Free Software Foundation; either version $version.

This library is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU Lesser General Public License for more details.

The full text of the license is available at $url. The source code of this library is available from the project page shown above."""

private const val BSD_CONDITIONS = """Redistribution and use in source and binary forms, with or without modification, are permitted provided that the following conditions are met:

1. Redistributions of source code must retain the above copyright notice, this list of conditions and the following disclaimer.

2. Redistributions in binary form must reproduce the above copyright notice, this list of conditions and the following disclaimer in the documentation and/or other materials provided with the distribution."""

private const val BSD_THIRD_CLAUSE = """3. Neither the name of the copyright holder nor the names of its contributors may be used to endorse or promote products derived from this software without specific prior written permission."""

private const val BSD_DISCLAIMER = """THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE."""

private const val GPL_2_CLASSPATH_NOTICE = """This code is free software; you can redistribute it and/or modify it under the terms of the GNU General Public License version 2 only, as published by the Free Software Foundation, with the "Classpath" exception.

This code is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU General Public License version 2 for more details.

The full text of the license and the Classpath exception is available at https://openjdk.org/legal/gplv2+ce.html. The source code is available from the project page shown above."""

private const val MIT_PERMISSION = """Permission is hereby granted, free of charge, to any person obtaining a copy of this software and associated documentation files (the "Software"), to deal in the Software without restriction, including without limitation the rights to use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies of the Software, and to permit persons to whom the Software is furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE."""

private const val GPL_3_0_NOTICE = """This program is free software: you can redistribute it and/or modify it under the terms of the GNU General Public License as published by the Free Software Foundation, version 3 of the License.

This program is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU General Public License for more details.

The full text of the GNU General Public License v3.0 is available at https://www.gnu.org/licenses/gpl-3.0.txt and in the LICENSE file of the K-tune2 source code (https://github.com/jet1202/K-tune2)."""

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
