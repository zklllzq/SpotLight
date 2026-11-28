package com.xmankevin.lightspot.data.prefs

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class ConfigExportProgressReporterTest {

    @Test
    fun reportsStageChangesAndIncreasingPercent() = runTest {
        val events = mutableListOf<Pair<ConfigExportStage, Int>>()
        val reporter = ConfigExportProgressReporter { stage, percent ->
            events += stage to percent
        }
        reporter.report(ConfigExportStage.PREPARE, 10)
        reporter.report(ConfigExportStage.EXPORT_IMAGES, 25)
        reporter.report(ConfigExportStage.EXPORT_IMAGES, 30)
        reporter.report(ConfigExportStage.EXPORT_MEDIA, 76)
        assertEquals(
            listOf(
                ConfigExportStage.PREPARE to 10,
                ConfigExportStage.EXPORT_IMAGES to 25,
                ConfigExportStage.EXPORT_IMAGES to 30,
                ConfigExportStage.EXPORT_MEDIA to 76,
            ),
            events,
        )
    }

    @Test
    fun stageChangeDoesNotDecreasePercent() = runTest {
        val events = mutableListOf<Int>()
        val reporter = ConfigExportProgressReporter { _, percent ->
            events += percent
        }
        reporter.report(ConfigExportStage.PACK_AUDIO, 25)
        reporter.report(ConfigExportStage.EXPORT_IMAGES, 20)
        assertEquals(listOf(25, 25), events)
    }
}
