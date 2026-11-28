package com.xmankevin.lightspot.util.display

import com.xmankevin.lightspot.util.display.DisplayCopyCache
import com.xmankevin.lightspot.util.display.DisplayTextKind
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class DisplayCopyGatewayTest {

    @Before
    fun clearCache() {
        DisplayCopyCache.clear()
    }

    @Test
    fun formatForDisplay_delegatesToFormatterWithCache() {
        val raw = "支持LightSpot阅读"
        val expected = DisplayCopyGateway.formatForDisplayUncached(raw, DisplayTextKind.Title)
        assertEquals(expected, DisplayCopyGateway.formatForDisplay(raw, DisplayTextKind.Title))
        assertEquals(expected, DisplayCopyGateway.formatForDisplay(raw, DisplayTextKind.Title))
    }

    @Test
    fun formatForDisplay_rawKindPassthrough() {
        assertEquals("12:34", DisplayCopyGateway.formatForDisplay("12:34", DisplayTextKind.Raw))
    }

    @Test
    fun formatForDisplay_cjkEnglishSpacing() {
        val out = DisplayCopyGateway.formatForDisplayUncached("支持LightSpot阅读", DisplayTextKind.Title)
        assertEquals("支持 LightSpot 阅读", out)
    }

    @Test
    fun formatForDisplay_wordDigitChemistryAndEastAsianPeriod() {
        assertEquals(
            "iPhone 15 发布",
            DisplayCopyGateway.formatForDisplayUncached("iPhone15发布", DisplayTextKind.Title),
        )
        assertEquals(
            "CO2 排放",
            DisplayCopyGateway.formatForDisplayUncached("CO2排放", DisplayTextKind.Title),
        )
        assertEquals(
            "请稍后。",
            DisplayCopyGateway.formatForDisplayUncached("请稍后.", DisplayTextKind.Body),
        )
    }
}
