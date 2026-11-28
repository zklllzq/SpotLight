package com.xmankevin.lightspot.util

import org.junit.Assert.assertEquals
import org.junit.Test

import com.xmankevin.lightspot.util.summary.MultiSummaryFormat
class MultiSummaryFormatTest {

    @Test
    fun `collapse excessive newlines`() {
        val raw = "a\n\n\n\nb"
        assertEquals("a\n\nb", MultiSummaryFormat.normalize(raw))
    }

    @Test
    fun `trim edges`() {
        assertEquals("x", MultiSummaryFormat.normalize("  x  "))
    }
}
