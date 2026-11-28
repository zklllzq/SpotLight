package com.xmankevin.lightspot.data.llm

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.llm.inference.InferenceDiskLog
import com.xmankevin.lightspot.data.llm.inference.InferenceExecutionReport
import com.xmankevin.lightspot.data.llm.inference.InferenceExecutionRuntimeSnapshot
import com.xmankevin.lightspot.data.llm.inference.captureInferenceExecutionRuntimeSnapshot
import com.xmankevin.lightspot.data.llm.inference.finishForegroundWork
/**
 * v14810 bug3：推理详情温度采用热控真实口径（电池温度/限频比/热档），
 * 快照在任务完成点采集（不得留在 DataStore edit{} 内做 sysfs 读），执行日志含 thermal 摘要。
 */
class InferenceThermalSnapshotTest {

    @Test
    fun `snapshot carries thermal governor metrics with defaults for old records`() {
        val snap = InferenceExecutionRuntimeSnapshot(
            deviceModel = "m", osVersion = "o", appVersionName = "v", appVersionCode = "1",
            cpuCores = 8, availMemGb = "1.0", totalMemGb = "8.0", lowMemory = false,
            thermalStatus = "正常", thermalStatusShort = "发热正常",
        )
        // 旧记录（无新字段）反序列化兼容：默认 null/空
        assertEquals(null, snap.battTempC)
        assertEquals(null, snap.cpuCapRatio)
        assertEquals("", snap.thermalTier)
    }

    @Test
    fun `thermal detail lines include governor metrics when present`() {
        val snap = InferenceExecutionRuntimeSnapshot(
            deviceModel = "m", osVersion = "o", appVersionName = "v", appVersionCode = "1",
            cpuCores = 8, availMemGb = "1.0", totalMemGb = "8.0", lowMemory = false,
            thermalStatus = "正常", thermalStatusShort = "发热正常",
            battTempC = 38.5, cpuCapRatio = 0.548, thermalTier = "WARM",
        )
        val lines = InferenceExecutionReport.formatThermalDetailLines(snap)
        assertTrue(lines.any { it.contains("38.5") })
        assertTrue(lines.any { it.contains("54.8") })
        assertTrue(lines.any { it.contains("WARM") })
    }

    @Test
    fun `thermal detail lines absent when metrics missing`() {
        val snap = InferenceExecutionRuntimeSnapshot(
            deviceModel = "m", osVersion = "o", appVersionName = "v", appVersionCode = "1",
            cpuCores = 8, availMemGb = "1.0", totalMemGb = "8.0", lowMemory = false,
            thermalStatus = "正常", thermalStatusShort = "发热正常",
        )
        assertTrue(InferenceExecutionReport.formatThermalDetailLines(snap).isEmpty())
    }

    @Test
    fun `snapshot captured outside datastore edit block`() {
        val src = SourceGuard.readFamily("data/prefs/InferenceTaskHistoryDataStore.kt")
        val addRecord = src.let { KotlinAst.functionTail(it, "addRecord") }
        assertTrue(
            "快照采集须在分片写入之前（sysfs 读不得留在 DataStore 变更块内）",
            addRecord.hasCode("captureInferenceExecutionRuntimeSnapshot") &&
                !addRecord.hasCode(".edit {"),
        )
    }

    @Test
    fun `disk log mirrors thermal tags`() {
        val src = SourceGuard.readFamily("data/llm/inference/InferenceDiskLog.kt")
        assertTrue(src.hasCode("\"InferenceThermal\""))
        assertTrue(src.hasCode("\"LightSpot/Power\""))
    }

    @Test
    fun `task completed appends thermal summary to execution log`() {
        val src = SourceGuard.readFamily("data/llm/InferenceTaskCoordinator.kt")
        val completedFn = src.substringAfter("fun finishForegroundWork")
        assertTrue(
            "任务完成时须向执行日志追加 thermal 摘要行",
            completedFn.hasCode("\"InferenceThermal\""),
        )
    }
}
