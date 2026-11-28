package com.xmankevin.lightspot.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

import com.xmankevin.lightspot.util.display.DisplayCopyCache
import com.xmankevin.lightspot.util.display.DisplayCopyFormatter
import com.xmankevin.lightspot.util.display.DisplayTextKind
class DisplayCopyFormatterPerformanceTest {

    @Before
    fun clearCache() {
        DisplayCopyCache.clear()
    }

    @Test
    fun largeMixedTextFirstPassUnderThreshold() {
        val chunk = "处理200篇LightSpot文章，支持AI摘要..."
        val text = chunk.repeat(2000)
        val start = System.nanoTime()
        DisplayCopyFormatter.formatForDisplayUncached(text, DisplayTextKind.Body)
        val elapsedMs = (System.nanoTime() - start) / 1_000_000
        assertTrue("first pass ${elapsedMs}ms", elapsedMs < 50)
    }

    @Test
    fun cachedSecondPassUnderOneMs() {
        val text = "处理200篇LightSpot文章，支持AI摘要..."
        val first = DisplayCopyFormatter.formatForDisplay(text, DisplayTextKind.Body)
        val start = System.nanoTime()
        val second = DisplayCopyFormatter.formatForDisplay(text, DisplayTextKind.Body)
        val elapsedMs = (System.nanoTime() - start) / 1_000_000
        assertEquals(first, second)
        assertTrue("cache hit ${elapsedMs}ms", elapsedMs < 1)
    }
}
