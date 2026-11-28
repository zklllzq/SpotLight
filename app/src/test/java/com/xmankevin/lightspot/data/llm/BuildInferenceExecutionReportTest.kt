package com.xmankevin.lightspot.data.llm

import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

import com.xmankevin.lightspot.data.llm.inference.InferenceExecutionReport
import com.xmankevin.lightspot.data.llm.inference.InferenceExecutionRuntimeSnapshot
@RunWith(RobolectricTestRunner::class)
class BuildInferenceExecutionReportTest {

    @Test
    fun buildReport_logSectionMatchesResolveLogLines() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val storedLines = listOf(
            "05-29 12:00:00.001 D/InferencePerf: e2e_ms=1200 taskId=t-stored",
            "05-29 12:00:01.000 I/InferenceTaskCoordinator: taskCompleted: taskId=t-stored",
        )
        val record = InferenceTaskRecord(
            taskId = "t-stored",
            taskType = "翻译",
            backend = "端侧",
            articleTitle = null,
            articleLink = null,
            completedAt = 1_700_000_000_000L,
            durationMs = 1200L,
            executionLogLines = storedLines,
        )
        val report = InferenceExecutionReport.buildReport(record, context)
        val expectedLogBlock = buildString {
            appendLine("```log")
            InferenceExecutionReport.resolveLogLinesForRecord(record).forEach { appendLine(it) }
            appendLine("```")
        }
        assertTrue(report.contains("#### [Hardware & Runtime Metrics]"))
        assertTrue(report.contains("CPU Cores Count"))
        assertTrue(report.contains("Thermal State"))
        assertTrue(report.contains(expectedLogBlock.trim()))
        assertEquals(report, InferenceExecutionReport.buildReport(record, context))
    }

    @Test
    fun buildReport_copyStringContainsHardwareAndStoredPerfLine() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val record = InferenceTaskRecord(
            taskId = "t-copy",
            taskType = "翻译",
            backend = "端侧 NPU",
            articleTitle = null,
            articleLink = null,
            completedAt = 1_700_000_000_000L,
            durationMs = 3000L,
            executionLogLines = listOf("05-29 12:00:00.000 D/InferencePerf: e2e_ms=3000 taskId=t-copy"),
        )
        val first = InferenceExecutionReport.buildReport(record, context)
        val second = InferenceExecutionReport.buildReport(record, context)
        assertEquals(first, second)
        assertTrue(first.contains("#### [System Metadata]"))
        assertTrue(first.contains("#### [Hardware & Runtime Metrics]"))
        assertTrue(first.contains("D/InferencePerf: e2e_ms=3000 taskId=t-copy"))
    }

    @Test
    fun formatLogPanelText_usesStoredLines_notFullReport() {
        val record = InferenceTaskRecord(
            taskId = "panel-1",
            taskType = "翻译",
            backend = "云端",
            articleTitle = null,
            articleLink = null,
            completedAt = 1L,
            durationMs = 100L,
            executionLogLines = listOf("05-29 00:00:00.000 D/Test: only-log"),
        )
        val panel = InferenceExecutionReport.formatLogPanelText(record)
        assertEquals("05-29 00:00:00.000 D/Test: only-log", panel)
        assertFalse(panel.contains("#### [Hardware"))
    }

    @Test
    fun formatCombinedLogDetailText_mergesMetadataAndLog_inSinglePanel() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val record = InferenceTaskRecord(
            taskId = "expand-1",
            taskType = "翻译",
            backend = "端侧",
            articleTitle = null,
            articleLink = null,
            completedAt = 1_700_000_000_000L,
            durationMs = 2500L,
            modelPipeline = "QNN NPU",
            executionLogLines = listOf("05-29 00:00:00.000 D/Test: line-one"),
        )
        val combined = InferenceExecutionReport.formatCombinedLogDetailText(record, context)
        assertTrue(combined.contains("【系统信息】"))
        assertTrue(combined.contains("【硬件与运行环境】"))
        assertTrue(combined.contains("CPU 核心数"))
        assertTrue(combined.contains("【执行日志】"))
        assertTrue(combined.contains("05-29 00:00:00.000 D/Test: line-one"))
        assertFalse(
            InferenceExecutionReport.formatMetadataSummaryLine(record, context)
                .contains("点击展开"),
        )
    }

    @Test
    fun collectSnapshot_usesPersistedRuntimeSnapshot_notLiveDeviceFields() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val snapshot = InferenceExecutionRuntimeSnapshot(
            deviceModel = "SnapDevice",
            osVersion = "Android 14 (API 34)",
            appVersionName = "9.9.9",
            appVersionCode = "999",
            cpuCores = 8,
            availMemGb = "1.23",
            totalMemGb = "7.89",
            lowMemory = true,
            thermalStatus = "轻微发热 (Light)",
            thermalStatusShort = "轻微发热",
        )
        val record = InferenceTaskRecord(
            taskId = "snap-1",
            taskType = "翻译",
            backend = "端侧",
            articleTitle = null,
            articleLink = null,
            completedAt = 1_700_000_000_000L,
            durationMs = 1000L,
            runtimeSnapshot = snapshot,
        )
        val panel = InferenceExecutionReport.formatMetadataAndHardwarePanelText(
            InferenceExecutionReport.collectSnapshot(record, context),
        )
        assertTrue(panel.contains("SnapDevice"))
        assertTrue(panel.contains("1.23"))
        assertTrue(panel.contains("轻微发热 (Light)"))
        val summary = InferenceExecutionReport.formatMetadataSummaryLine(record, context)
        assertTrue(summary.contains("SnapDevice"))
        assertTrue(summary.contains("轻微发热"))
        val report = InferenceExecutionReport.buildReport(record, context)
        assertTrue(report.contains("1.23 GB Available"))
        assertTrue(report.contains("SnapDevice"))
    }
}
