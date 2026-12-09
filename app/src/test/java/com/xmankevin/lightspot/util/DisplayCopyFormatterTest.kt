package com.xmankevin.lightspot.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

import com.xmankevin.lightspot.util.display.DisplayCopyCache
import com.xmankevin.lightspot.util.display.DisplayCopyFormatter
import com.xmankevin.lightspot.util.display.DisplayTextKind
class DisplayCopyFormatterTest {

    @Before
    fun clearCache() {
        DisplayCopyCache.clear()
    }

    @Test
    fun cjkNumberSpacing() {
        val raw = "处理200篇文章"
        val once = DisplayCopyFormatter.formatForDisplayUncached(raw, DisplayTextKind.Title)
        assertEquals("处理 200 篇文章", once)
        val twice = DisplayCopyFormatter.formatForDisplayUncached(once, DisplayTextKind.Title)
        assertEquals(once, twice)
    }

    @Test
    fun cjkEnglishSpacing() {
        val raw = "支持LightSpot阅读"
        val out = DisplayCopyFormatter.formatForDisplayUncached(raw, DisplayTextKind.Title)
        assertEquals("支持 LightSpot 阅读", out)
    }

    @Test
    fun digitUnitNoSpace() {
        val raw = "下载200MB文件"
        val out = DisplayCopyFormatter.formatForDisplayUncached(raw, DisplayTextKind.Description)
        assertEquals("下载 200MB 文件", out)
    }

    @Test
    fun ellipsisNormalized() {
        val raw = "加载中..."
        val out = DisplayCopyFormatter.formatForDisplayUncached(raw, DisplayTextKind.Button)
        assertEquals("加载中⋯", out)
    }

    @Test
    fun formatterVersionIs3() {
        assertEquals(3, DisplayCopyCache.FORMATTER_VERSION)
    }

    @Test
    fun latinWordSpacingAroundSymmetricPunctuationIsKept() {
        for (raw in listOf(
            "Nvidia made 'non-public' agreement with China, top lawyer tells Congress",
            "He said \"no\" today",
            "He said “no” today",
            "Tom & Jerry",
            "well - known",
            "Apple (AAPL) shares rise",
            "AC/DC and / or",
        )) {
            assertEquals(raw, DisplayCopyFormatter.formatForDisplayUncached(raw, DisplayTextKind.Title))
            assertEquals(raw, DisplayCopyFormatter.formatForDisplayUncached(raw, DisplayTextKind.Body))
        }
    }

    @Test
    fun latinSpaceBeforeClosingAndAfterOpeningIsRemoved() {
        assertEquals("Hello, world!", DisplayCopyFormatter.formatForDisplayUncached("Hello , world !", DisplayTextKind.Body))
        assertEquals("Apple (AAPL) rises", DisplayCopyFormatter.formatForDisplayUncached("Apple ( AAPL ) rises", DisplayTextKind.Body))
    }

    @Test
    fun eastAsianPunctuationSpacingUnchanged() {
        assertEquals("苹果-发布会", DisplayCopyFormatter.formatForDisplayUncached("苹果 - 发布会", DisplayTextKind.Title))
        assertEquals("你好“世界”很好", DisplayCopyFormatter.formatForDisplayUncached("你好 “世界” 很好", DisplayTextKind.Body))
        assertEquals("苹果（发布）会", DisplayCopyFormatter.formatForDisplayUncached("苹果 (发布) 会", DisplayTextKind.Body))
        assertEquals("你好，世界", DisplayCopyFormatter.formatForDisplayUncached("你好 , 世界", DisplayTextKind.Body))
    }

    @Test
    fun latinEllipsisAndSequenceEllipsis() {
        assertEquals("Wait…", DisplayCopyFormatter.formatForDisplayUncached("Wait...", DisplayTextKind.Body))
        assertEquals("1, 2, 3⋯", DisplayCopyFormatter.formatForDisplayUncached("1, 2, 3...", DisplayTextKind.Body))
        assertEquals("省略⋯", DisplayCopyFormatter.formatForDisplayUncached("省略。。。", DisplayTextKind.Body))
    }

    @Test
    fun wordDigitSpacingAndProperNouns() {
        assertEquals("iPhone 15 发布", DisplayCopyFormatter.formatForDisplayUncached("iPhone15发布", DisplayTextKind.Title))
        assertEquals("iPhone 15", DisplayCopyFormatter.formatForDisplayUncached("iPhone15", DisplayTextKind.Title))
        assertEquals("任天堂 Switch2 发布", DisplayCopyFormatter.formatForDisplayUncached("任天堂Switch2发布", DisplayTextKind.Title))
        assertEquals("Sony PS5", DisplayCopyFormatter.formatForDisplayUncached("Sony PS5", DisplayTextKind.Title))
        assertEquals("CO2 排放", DisplayCopyFormatter.formatForDisplayUncached("CO2排放", DisplayTextKind.Title))
    }

    @Test
    fun dashCurrencyPercentAndEastAsianPeriod() {
        assertEquals("2020-2025", DisplayCopyFormatter.formatForDisplayUncached("2020—2025", DisplayTextKind.Description))
        assertEquals("售价 $99", DisplayCopyFormatter.formatForDisplayUncached("售价$ 99", DisplayTextKind.Body))
        assertEquals("增长 20%", DisplayCopyFormatter.formatForDisplayUncached("增长20 %", DisplayTextKind.Body))
        assertEquals("请稍后。", DisplayCopyFormatter.formatForDisplayUncached("请稍后.", DisplayTextKind.Body))
        assertEquals("请稍后", DisplayCopyFormatter.formatForDisplayUncached("请稍后.", DisplayTextKind.Title))
        assertEquals("Hello.", DisplayCopyFormatter.formatForDisplayUncached("Hello.", DisplayTextKind.Body))
    }

    @Test
    fun kanaHangulSpacing() {
        assertEquals("こんにちは World", DisplayCopyFormatter.formatForDisplayUncached("こんにちはWorld", DisplayTextKind.Title))
        assertEquals("한국어 iPhone", DisplayCopyFormatter.formatForDisplayUncached("한국어iPhone", DisplayTextKind.Title))
    }

    @Test
    fun latinNeedsFormattingForWordDigit() {
        assertTrue(DisplayCopyFormatter.needsFormatting("iPhone15", DisplayTextKind.Title))
        assertFalse(DisplayCopyFormatter.needsFormatting("Hello World", DisplayTextKind.Body))
    }

    @Test
    fun unitsCurrencyChemistryLocks() {
        assertEquals("200MB", DisplayCopyFormatter.formatForDisplayUncached("200 MB", DisplayTextKind.Body))
        assertEquals("增长 20%", DisplayCopyFormatter.formatForDisplayUncached("增长20%", DisplayTextKind.Body))
        assertEquals("\$200", DisplayCopyFormatter.formatForDisplayUncached("\$ 200", DisplayTextKind.Body))
        assertEquals("200\$", DisplayCopyFormatter.formatForDisplayUncached("200 \$", DisplayTextKind.Body))
        assertEquals("售价 ¥199 起", DisplayCopyFormatter.formatForDisplayUncached("售价¥199起", DisplayTextKind.Body))
        assertEquals("200 元", DisplayCopyFormatter.formatForDisplayUncached("200元", DisplayTextKind.Body))
        assertEquals("USB 3", DisplayCopyFormatter.formatForDisplayUncached("USB3", DisplayTextKind.Title))
        assertEquals("4K 视频", DisplayCopyFormatter.formatForDisplayUncached("4K视频", DisplayTextKind.Title))
        assertEquals("3-5 人", DisplayCopyFormatter.formatForDisplayUncached("3—5人", DisplayTextKind.Body))
        assertEquals("Fe2O3", DisplayCopyFormatter.formatForDisplayUncached("Fe2O3", DisplayTextKind.Title))
        assertEquals("36°C", DisplayCopyFormatter.formatForDisplayUncached("36 °C", DisplayTextKind.Body))
    }

    @Test
    fun titleStripsTrailingPeriod() {
        val raw = "设置。"
        val out = DisplayCopyFormatter.formatForDisplayUncached(raw, DisplayTextKind.Title)
        assertEquals("设置", out)
    }

    @Test
    fun toastStripsTrailingAsciiPeriod() {
        val raw = "已复制链接."
        val out = DisplayCopyFormatter.formatForDisplayUncached(raw, DisplayTextKind.Toast)
        assertEquals("已复制链接", out)
    }

    @Test
    fun rawKindSkipsFormatting() {
        val raw = "12:34"
        assertEquals(raw, DisplayCopyFormatter.formatForDisplay(raw, DisplayTextKind.Raw))
    }

    @Test
    fun codeKindSkipsFormatting() {
        val raw = "foo(bar)"
        assertEquals(raw, DisplayCopyFormatter.formatForDisplay(raw, DisplayTextKind.Code))
    }

    @Test
    fun englishOnlyFastPath() {
        val raw = "Hello World"
        assertFalse(DisplayCopyFormatter.needsFormatting(raw, DisplayTextKind.Body))
        assertEquals(raw, DisplayCopyFormatter.formatForDisplay(raw, DisplayTextKind.Body))
    }

    @Test
    fun cacheHitReturnsSame() {
        val raw = "测试API接口"
        val a = DisplayCopyFormatter.formatForDisplay(raw, DisplayTextKind.Description)
        val b = DisplayCopyFormatter.formatForDisplay(raw, DisplayTextKind.Description)
        assertEquals(a, b)
        assertTrue(a.contains("API"))
    }

    @Test
    fun punctuationFullWidthNearCjk() {
        val raw = "你好,世界"
        val out = DisplayCopyFormatter.formatForDisplayUncached(raw, DisplayTextKind.Body)
        assertEquals("你好，世界", out)
    }

    @Test
    fun idempotentAfterFormat() {
        val raw = "iPhone15发布"
        val once = DisplayCopyFormatter.formatForDisplayUncached(raw, DisplayTextKind.Title)
        val twice = DisplayCopyFormatter.formatForDisplayUncached(once, DisplayTextKind.Title)
        assertEquals(once, twice)
    }

    @Test
    fun chineseCalendarDateSpacing() {
        val raw = "资讯来源 2025年5月31日"
        val out = DisplayCopyFormatter.formatForDisplayUncached(raw, DisplayTextKind.Description)
        assertEquals("资讯来源 2025 年 5 月 31 日", out)
    }

    @Test
    fun cutoffDateTimeSpacing() {
        val raw = "取材时间截止至 2025年5月31日 17:47"
        val out = DisplayCopyFormatter.formatForDisplayUncached(raw, DisplayTextKind.Description)
        assertEquals("取材时间截止至 2025 年 5 月 31 日 17:47", out)
    }

    @Test
    fun cutoffDateSpacing() {
        val raw = "截止至 2025年5月31日"
        val out = DisplayCopyFormatter.formatForDisplayUncached(raw, DisplayTextKind.Description)
        assertEquals("截止至 2025 年 5 月 31 日", out)
    }
}
