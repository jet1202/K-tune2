package com.ktune.shared

import com.ktune.shared.update.UpdateChecker
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UpdateCheckerTest {
    private val releases = """
        [
          {"tag_name":"v0.11.0","html_url":"https://github.com/virtual-ict-lab/K-tune2/releases/tag/v0.11.0","body":"下書き","draft":true},
          {"tag_name":"v0.10.2","html_url":"https://github.com/virtual-ict-lab/K-tune2/releases/tag/v0.10.2","body":" ## 変更\n- いろいろ ","draft":false,"prerelease":true},
          {"tag_name":"v0.10.1","html_url":"https://github.com/virtual-ict-lab/K-tune2/releases/tag/v0.10.1","body":"","draft":false},
          {"tag_name":"test-build","html_url":"x","draft":false},
          {"tag_name":"v0.9.2","html_url":"https://github.com/virtual-ict-lab/K-tune2/releases/tag/v0.9.2","draft":false}
        ]
    """.trimIndent()

    @Test
    fun findsNewestPublishedRelease() {
        val update = UpdateChecker.newerRelease("0.10.1", releases)!!
        assertEquals("v0.10.2", update.tag) // 下書きと、番号でないタグは無視する
        assertEquals("https://github.com/virtual-ict-lab/K-tune2/releases/tag/v0.10.2", update.url)
        assertEquals("## 変更\n- いろいろ", update.notes)
    }

    @Test
    fun noUpdateWhenUpToDateOrNewer() {
        assertNull(UpdateChecker.newerRelease("0.10.2", releases))
        assertNull(UpdateChecker.newerRelease("0.12.0", releases))
    }

    @Test
    fun devBuildAndBrokenJsonAreIgnored() {
        assertNull(UpdateChecker.newerRelease("開発版", releases))
        assertNull(UpdateChecker.newerRelease("0.10.1", "{\"message\":\"API rate limit exceeded\"}"))
    }

    @Test
    fun versionsCompareNumerically() {
        fun cmp(a: String, b: String) = UpdateChecker.compareVersions(UpdateChecker.parseVersion(a)!!, UpdateChecker.parseVersion(b)!!)
        assertTrue(cmp("0.10.0", "0.9.2") > 0) // 文字列ではなく数として比べる
        assertEquals(0, cmp("v0.10", "0.10.0"))
        assertTrue(cmp("1.0.0", "0.99.99") > 0)
        assertNull(UpdateChecker.parseVersion("0.10.1-beta"))
    }
}
