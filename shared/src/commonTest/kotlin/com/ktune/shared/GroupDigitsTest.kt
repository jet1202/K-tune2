package com.ktune.shared

import com.ktune.shared.ui.groupDigits
import kotlin.test.Test
import kotlin.test.assertEquals

class GroupDigitsTest {
    @Test
    fun groupsByThousands() {
        assertEquals("0", groupDigits(0))
        assertEquals("999", groupDigits(999))
        assertEquals("1,000", groupDigits(1000))
        assertEquals("1,234,567", groupDigits(1234567))
    }
}
