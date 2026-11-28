package com.xmankevin.lightspot.data.prefs

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfigImportProgressReporterTest {

    @Test
    fun parseAndApplyFinishReports100() = runTest {
        val events = mutableListOf<Pair<ConfigImportStage, Int>>()
        val reporter = ConfigImportProgressReporter { stage, percent ->
            events += stage to percent
        }
        reporter.report(ConfigImportStage.PARSE, 10)
        repeat(30) { reporter.tickApply() }
        reporter.report(ConfigImportStage.CONVERT, ConfigImportProgressReporter.convertPercent(50))
        reporter.report(ConfigImportStage.FINISH, 100)
        assertEquals(ConfigImportStage.FINISH, events.last().first)
        assertEquals(100, events.last().second)
        assertTrue(events.any { it.first == ConfigImportStage.CONVERT })
        assertTrue(events.filter { it.first == ConfigImportStage.APPLY }.all { it.second <= 89 })
        assertTrue(events.none { it.first == ConfigImportStage.CONVERT && it.second >= 100 })
    }

    @Test
    fun convertPercent_capsAtNinetyNine() {
        assertEquals(90, ConfigImportProgressReporter.convertPercent(0))
        assertEquals(99, ConfigImportProgressReporter.convertPercent(100))
    }
}
