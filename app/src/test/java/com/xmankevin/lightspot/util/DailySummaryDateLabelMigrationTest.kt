package com.xmankevin.lightspot.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Locale

import com.xmankevin.lightspot.util.time.migrateDailySummaryDateLabelToYmd
class DailySummaryDateLabelMigrationTest {

    private fun epochAt(ymdHms: String): Long =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).parse(ymdHms)!!.time

    @Test
    fun migrateDailySummaryDateLabelToYmd_relativeYesterday() {
        assertEquals(
            "2025-05-30",
            migrateDailySummaryDateLabelToYmd("昨天", epochAt("2025-05-31 09:00:00")),
        )
    }

    @Test
    fun migrateDailySummaryDateLabelToYmd_relativeToday() {
        assertEquals(
            "2025-05-31",
            migrateDailySummaryDateLabelToYmd("今天", epochAt("2025-05-31 18:00:00")),
        )
    }

    @Test
    fun migrateDailySummaryDateLabelToYmd_relativeDaysAgo() {
        assertEquals(
            "2025-05-28",
            migrateDailySummaryDateLabelToYmd("3 天前", epochAt("2025-05-31 12:00:00")),
        )
    }

    @Test
    fun migrateDailySummaryDateLabelToYmd_alreadyYmd() {
        assertEquals("2025-05-28", migrateDailySummaryDateLabelToYmd("2025-05-28", null))
    }

    @Test
    fun migrateDailySummaryDateLabelToYmd_nullLabelUsesGeneratedAtAsToday() {
        assertEquals(
            "2025-05-31",
            migrateDailySummaryDateLabelToYmd(null, epochAt("2025-05-31 08:30:00")),
        )
    }

    @Test
    fun migrateDailySummaryDateLabelToYmd_noAnchorReturnsNull() {
        assertNull(migrateDailySummaryDateLabelToYmd("昨天", null))
        assertNull(migrateDailySummaryDateLabelToYmd(null, null))
    }
}
