package com.xmankevin.lightspot.util

import com.xmankevin.lightspot.util.time.getDateLabelFromEpoch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/** 按天缓存边界后，标签须与逐条建日历的旧算法逐一相同（含跨年、夏令时、未来时间）。 */
class DateLabelFromEpochTest {

    private lateinit var previousTz: TimeZone

    @Before
    fun saveTz() {
        previousTz = TimeZone.getDefault()
    }

    @After
    fun restoreTz() {
        TimeZone.setDefault(previousTz)
    }

    @Test
    fun matchesPerItemCalendarAlgorithm() {
        val zones = listOf("Asia/Shanghai", "Europe/Berlin", "America/New_York", "UTC")
        val nows = listOf(
            "2026-12-05 09:30",
            "2026-12-05 00:00",
            "2026-12-05 23:59",
            "2027-01-01 08:00",
            "2027-01-03 12:00",
            "2026-03-29 12:00",
            "2026-11-02 01:30",
        )
        val hour = 3_600_000L
        for (zoneId in zones) {
            val zone = TimeZone.getTimeZone(zoneId)
            TimeZone.setDefault(zone)
            val parse = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).apply { timeZone = zone }
            for (nowText in nows) {
                val now = parse.parse(nowText)!!.time
                var epoch = now - 10L * 24 * hour
                while (epoch <= now + 2L * 24 * hour) {
                    assertEquals(
                        "$zoneId now=$nowText epoch=$epoch",
                        reference(epoch, now),
                        getDateLabelFromEpoch(epoch, now),
                    )
                    epoch += 37L * 60_000L
                }
            }
        }
    }

    @Test
    fun nonPositive_isBlank() {
        assertEquals("", getDateLabelFromEpoch(0L, 1_000L))
        assertEquals("", getDateLabelFromEpoch(-5L, 1_000L))
    }

    private fun reference(epochMs: Long, nowMs: Long): String {
        val today = Calendar.getInstance().apply { timeInMillis = nowMs }
        val itemCal = Calendar.getInstance().apply { timeInMillis = epochMs }
        val todayDay = today.get(Calendar.DAY_OF_YEAR) + today.get(Calendar.YEAR) * 1000
        val itemDay = itemCal.get(Calendar.DAY_OF_YEAR) + itemCal.get(Calendar.YEAR) * 1000
        val diff = todayDay - itemDay
        return when {
            diff == 0 -> "今天"
            diff == 1 -> "昨天"
            diff in 2..6 -> "${diff} 天前"
            else -> SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(itemCal.time)
        }
    }
}
