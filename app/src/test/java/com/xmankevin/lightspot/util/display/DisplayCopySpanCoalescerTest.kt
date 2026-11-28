package com.xmankevin.lightspot.util.display

import com.xmankevin.lightspot.data.model.SpanSegment
import com.xmankevin.lightspot.util.display.DisplayCopyCache
import com.xmankevin.lightspot.util.display.DisplayTextKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class DisplayCopySpanCoalescerTest {

    @Before
    fun clearCache() {
        DisplayCopyCache.clear()
    }

    @Test
    fun coalesce_splitBrandNameAcrossSpans_appliesCjkSpacing() {
        val spans = listOf(
            SpanSegment.TextSpan(text = "Light"),
            SpanSegment.TextSpan(text = "Spot阅读"),
        )
        val out = DisplayCopySpanCoalescer.formatSpansForDisplay(spans, DisplayTextKind.Title)
        assertEquals(2, out.size)
        assertEquals("Light", (out[0] as SpanSegment.TextSpan).text)
        assertEquals("Spot 阅读", (out[1] as SpanSegment.TextSpan).text)
    }

    @Test
    fun coalesce_cjkPrefixBeforeLatin_preservesBoundarySpaceInLaterSpan() {
        val spans = listOf(
            SpanSegment.TextSpan(text = "支持"),
            SpanSegment.TextSpan(text = "LightSpot阅读"),
        )
        val out = DisplayCopySpanCoalescer.formatSpansForDisplay(spans, DisplayTextKind.Title)
        assertEquals("支持", (out[0] as SpanSegment.TextSpan).text)
        assertEquals(" LightSpot 阅读", (out[1] as SpanSegment.TextSpan).text)
    }

    @Test
    fun coalesce_singleSpan_sameAsFormatter() {
        val raw = "支持LightSpot阅读"
        val spans = listOf(SpanSegment.TextSpan(text = raw))
        val out = DisplayCopySpanCoalescer.formatSpansForDisplay(spans, DisplayTextKind.Title)
        assertEquals(
            DisplayCopyGateway.formatForDisplayUncached(raw, DisplayTextKind.Title),
            (out.single() as SpanSegment.TextSpan).text,
        )
    }

    @Test
    fun coalesce_codeSpan_skipsFormatting() {
        val spans = listOf(
            SpanSegment.TextSpan(text = "foo(", code = true),
            SpanSegment.TextSpan(text = "bar", code = true),
        )
        val out = DisplayCopySpanCoalescer.formatSpansForDisplay(spans, DisplayTextKind.Body)
        assertEquals("foo(", (out[0] as SpanSegment.TextSpan).text)
        assertEquals("bar", (out[1] as SpanSegment.TextSpan).text)
    }

    @Test
    fun emoji_insertsGapBeforeFollowingText() {
        val spans = listOf(
            SpanSegment.TextSpan(text = "🎮"),
            SpanSegment.TextSpan(text = "Switch2 港版官宣涨价"),
        )
        val out = DisplayCopySpanCoalescer.formatSpansForDisplay(spans, DisplayTextKind.Body)
        val headline = out[1] as SpanSegment.TextSpan
        assertTrue(headline.text.startsWith(" "))
        assertTrue(headline.text.contains("Switch2"))
    }

    @Test
    fun emoji_insertsGapAfterInlineIconImage() {
        val spans = listOf(
            SpanSegment.InlineImageSpan(url = "https://example.com/icon.png"),
            SpanSegment.TextSpan(text = "标题"),
        )
        val out = DisplayCopySpanCoalescer.formatSpansForDisplay(spans, DisplayTextKind.Body)
        assertEquals(" 标题", (out[1] as SpanSegment.TextSpan).text)
    }

    @Test
    fun sliceFormattedSegment_mapsSplitOffsets() {
        val merged = "LightSpot阅读"
        assertEquals(
            "Spot 阅读",
            DisplayCopySpanCoalescer.sliceFormattedSegment(merged, DisplayTextKind.Title, 5, merged.length),
        )
    }
}
