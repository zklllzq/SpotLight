package com.xmankevin.lightspot.data.tts

import org.junit.Assert.assertEquals
import org.junit.Test

class TtsNumberReaderTest {

    @Test
    fun intToChinese_cardinal() {
        assertEquals("零", TtsNumberReader.intToChinese(0))
        assertEquals("十二", TtsNumberReader.intToChinese(12))
        assertEquals("一百二十三", TtsNumberReader.intToChinese(123))
        assertEquals("一千零二十", TtsNumberReader.intToChinese(1020))
        assertEquals("一万零一", TtsNumberReader.intToChinese(10001))
        assertEquals("一亿二千三百四十五万六千七百八十九", TtsNumberReader.intToChinese(123456789L))
    }

    @Test
    fun digitsToChineseReading_phoneUsesDigitByDigit() {
        assertEquals("一三八零零一三八零零零", TtsNumberReader.digitsToChineseReading("13800138000"))
    }

    @Test
    fun digitsToChineseReading_shortUsesCardinal() {
        assertEquals("一百二十三", TtsNumberReader.digitsToChineseReading("123"))
    }

    @Test
    fun digitsToChineseReading_fourDigitYear_onlyWhenFollowedByNianInSource() {
        assertEquals("二千零二十四", TtsNumberReader.digitsToChineseReading("2024"))
        assertEquals("一千二百三十四", TtsNumberReader.digitsToChineseReading("1234"))
        assertEquals("二千二百", TtsNumberReader.digitsToChineseReading("2200"))
        assertEquals("二零二四", TtsNumberReader.digitsToChineseReading("2024", followedByNian = true))
        assertEquals("一九九九", TtsNumberReader.digitsToChineseReading("1999", followedByNian = true))
        assertEquals("二一零零", TtsNumberReader.digitsToChineseReading("2100", followedByNian = true))
    }

    @Test
    fun convertNumberRun_fourDigitsBeforeNian_usesYearDigitStyle() {
        val (s, end) = TtsNumberReader.convertNumberRun("2024年度", 0)
        assertEquals("二零二四", s)
        assertEquals(4, end)
    }

    @Test
    fun decimalToChineseUnsigned() {
        assertEquals("三点一四", TtsNumberReader.decimalToChineseUnsigned(3, "14"))
        assertEquals("十二点五", TtsNumberReader.decimalToChineseUnsigned(12, "5"))
    }

    @Test
    fun convertNumberRun_integer() {
        val (s, end) = TtsNumberReader.convertNumberRun("共123名", 1)
        assertEquals("一百二十三", s)
        assertEquals(4, end)
    }

    @Test
    fun convertNumberRun_percentDecimal() {
        val (s, _) = TtsNumberReader.convertNumberRun("增长12.5%", 2)
        assertEquals("百分之十二点五", s)
    }

    @Test
    fun convertNumberRun_monthDigits_joinsYue() {
        val (a, ea) = TtsNumberReader.convertNumberRun("4月发布", 0)
        assertEquals("四月", a)
        assertEquals(2, ea)
        val (b, eb) = TtsNumberReader.convertNumberRun("12 月活动", 0)
        assertEquals("十二月", b)
        assertEquals(4, eb)
    }
}
