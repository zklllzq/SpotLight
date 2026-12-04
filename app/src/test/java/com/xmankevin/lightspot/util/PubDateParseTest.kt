package com.xmankevin.lightspot.util

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.TimeZone
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

import com.xmankevin.lightspot.util.time.parsePubDateForLabel
import com.xmankevin.lightspot.util.time.parsePubDateForLabelWithFallback
/**
 * 资讯 pubDate 解析：必须整串消费偏移，禁止把 `+0800` 半截吃成东二区墙钟。
 * 断言只比 Instant / 指定时区墙钟，不跟「现在」比近期。
 */
class PubDateParseTest {

    private lateinit var previousTz: TimeZone

    @Before
    fun pinShanghai() {
        previousTz = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Shanghai"))
    }

    @After
    fun restoreTz() {
        TimeZone.setDefault(previousTz)
    }

    private fun shanghaiClock(raw: String): Pair<Int, Int> {
        val ms = parsePubDateForLabel(raw)
        assertTrue("未解析: $raw", ms > 0L)
        val zdt = Instant.ofEpochMilli(ms).atZone(SHANGHAI)
        return zdt.hour to zdt.minute
    }

    @Test
    fun tmtpostPlus0800_isShanghai1205_not1805() {
        val raw = "Sat, 05 Sep 2026 12:05:28 +0800"
        assertEquals(12 to 5, shanghaiClock(raw))
        val ms = parsePubDateForLabel(raw)
        val berlinHour = Instant.ofEpochMilli(ms).atZone(ZoneId.of("Europe/Berlin")).hour
        assertNotEquals("不得把 +0800 当成东二区墙钟", 12, berlinHour)
    }

    @Test
    fun ithomeGmt_isShanghai1345() {
        assertEquals(13 to 45, shanghaiClock("Sat, 05 Sep 2026 05:45:48 GMT"))
    }

    @Test
    fun rfc822Plus0000_isShanghaiClock() {
        assertEquals(12 to 0, shanghaiClock("Sat, 05 Sep 2026 04:00:00 +0000"))
    }

    @Test
    fun isoOffsetZ_isUtc() {
        assertEquals(18 to 5, shanghaiClock("2026-09-05T10:05:28Z"))
    }

    @Test
    fun isoOffsetColon0800() {
        assertEquals(12 to 5, shanghaiClock("2026-09-05T12:05:28+08:00"))
    }

    @Test
    fun offsetlessLocal_usesSystemZone() {
        val raw = "2026-09-05T12:05:28"
        val ms = parsePubDateForLabel(raw)
        val expected = LocalDateTime.of(2026, 9, 5, 12, 5, 28)
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
        assertEquals(expected, ms)
    }

    @Test
    fun unixSeconds_andMillis() {
        assertEquals(1_750_000_000L * 1000L, parsePubDateForLabel("1750000000"))
        assertEquals(1_750_000_000_123L, parsePubDateForLabel("1750000000123"))
    }

    @Test
    fun sameThread_gmtThenPlus0800_bothCorrect() {
        assertEquals(13 to 45, shanghaiClock("Sat, 05 Sep 2026 05:45:48 GMT"))
        assertEquals(12 to 5, shanghaiClock("Sat, 05 Sep 2026 12:05:28 +0800"))
    }

    @Test
    fun leftoverSuffix_isNotSuccess() {
        assertEquals(0L, parsePubDateForLabel("Sat, 05 Sep 2026 12:05:28 +0800 leftover"))
    }

    @Test
    fun trailingParenComment_stillParsesOffset() {
        assertEquals(12 to 5, shanghaiClock("Sat, 05 Sep 2026 12:05:28 +0800 (CST)"))
    }

    @Test
    fun wrongWeekday_stillUsesOffset() {
        assertEquals(12 to 5, shanghaiClock("Mon, 05 Sep 2026 12:05:28 +0800"))
    }

    @Test
    fun repeatedParse_sameResult_forEveryFormat() {
        val samples = listOf(
            "Sat, 05 Sep 2026 12:05:28 +0800",
            "Sat, 05 Sep 2026 05:45:48 GMT",
            "Sat, 05 Sep 2026 12:05:28 +0800 (CST)",
            "2026-09-05T10:05:28Z",
            "2026-09-05T12:05:28.123+08:00",
            "2026-09-05T12:05:28",
            "2026-09-05",
            "1750000000",
            "Sat, 05 Sep 2026 12:05:28 +0800 leftover",
            "not a date",
        )
        val first = samples.map { parsePubDateForLabel(it) }
        repeat(3) { assertEquals(first, samples.map { parsePubDateForLabel(it) }) }
    }

    @Test
    fun offsetlessLocal_followsZoneChange_offsetForm_doesNot() {
        val local = listOf("2026-09-05T12:05:28", "2026-09-05T12:05:28.500", "2026-09-05")
        val zoned = "2026-09-05T12:05:28+08:00"
        val shanghaiLocal = local.map { parsePubDateForLabel(it) }
        val shanghaiZoned = parsePubDateForLabel(zoned)
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Berlin"))
        local.zip(shanghaiLocal).forEach { (raw, before) ->
            assertEquals(raw, before + 6 * 3_600_000L, parsePubDateForLabel(raw))
        }
        assertEquals(shanghaiZoned, parsePubDateForLabel(zoned))
    }

    @Test
    fun parsePubDateForLabel_sourceDoesNotUsePartialSimpleDateFormat() {
        val cwd = SourceGuard.repoFile("app")
        val file = listOf(
            java.io.File(cwd, "src/main/java/com/xmankevin/lightspot/util/time/DateUtils.kt"),
            java.io.File(cwd, "src/main/java/com/xmankevin/lightspot/util/DateUtils.kt"),
            java.io.File(cwd, "app/src/main/java/com/xmankevin/lightspot/util/time/DateUtils.kt"),
            java.io.File(cwd, "app/src/main/java/com/xmankevin/lightspot/util/DateUtils.kt"),
        ).first { it.isFile }
        val src = file.readCode()
        val parseFn = KotlinAst.functionSpan(src, "parsePubDateForLabel", "parsePubDateForLabelWithFallback")
        assertTrue(src.hasCode("wallClockAsGmtMillis"))
        assertTrue(src.hasCode("offsetTokenToMillis"))
        assertTrue(src.hasCode("TimeZone.getTimeZone(\"GMT\")"))
        assertTrue(!parseFn.hasCode("SimpleDateFormat"))
        assertTrue(!parseFn.hasCode("DateTimeFormatter"))
        assertTrue(!parseFn.hasCode("parseUnresolved"))
        assertTrue(!src.hasCode("pos.index > 0"))
        assertTrue(!src.hasCode("INSTANT_PUB_DATE_FORMATTERS"))
    }

    companion object {
        private val SHANGHAI: ZoneId = ZoneId.of("Asia/Shanghai")
    }
}
