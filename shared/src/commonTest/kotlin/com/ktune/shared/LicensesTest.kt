package com.ktune.shared

import com.ktune.shared.ui.OSS_LIBRARIES
import com.ktune.shared.ui.OssLibrary
import com.ktune.shared.ui.OssLicense
import com.ktune.shared.ui.licenseText
import com.ktune.shared.ui.needsCopyright
import com.ktune.shared.ui.reflow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LicensesTest {
    @Test
    fun reflowJoinsLinesInsideParagraphs() {
        assertEquals("a b c\n\nd e", reflow("  a\n   b\n c\n\n   d\n e  "))
    }

    @Test
    fun mitStyleLicensesHaveCopyright() {
        OSS_LIBRARIES.filter { it.license.needsCopyright }.forEach {
            assertFalse(it.copyright.isNullOrBlank(), it.name)
            assertTrue(licenseText(it).startsWith(it.copyright), it.name)
        }
    }

    @Test
    fun everyLibraryHasLicenseText() {
        OSS_LIBRARIES.forEach { assertTrue(licenseText(it).length > 200, it.name) }
        assertEquals(OSS_LIBRARIES.size, OSS_LIBRARIES.map { it.name }.toSet().size)
    }

    @Test
    fun everyLicenseKindHasText() {
        OssLicense.entries.forEach { license ->
            val lib = OssLibrary("x", "", "", license, copyright = "Copyright (c) test")
            assertTrue(licenseText(lib).length > 200, license.name)
            if (license.needsCopyright) assertTrue(licenseText(lib).startsWith("Copyright (c) test"), license.name)
        }
    }
}
