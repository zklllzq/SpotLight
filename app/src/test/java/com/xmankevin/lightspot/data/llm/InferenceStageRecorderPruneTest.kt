package com.xmankevin.lightspot.data.llm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.llm.inference.InferenceStageRecorder
class InferenceStageRecorderPruneTest {

    @Test
    fun pruneOrphansExcept_removesStaleTaskIds() {
        val recorder = InferenceStageRecorder()
        recorder.record("keep", "request", "请求", 10L)
        recorder.record("orphan", "request", "请求", 20L)
        recorder.pruneOrphansExcept(setOf("keep"))
        assertEquals(listOf("keep"), recorder.snapshotTaskIds().sorted())
        assertTrue(recorder.peekForTask("orphan").isEmpty())
    }

    @Test
    fun discard_clearsSingleTask() {
        val recorder = InferenceStageRecorder()
        recorder.record("t1", "auth", "鉴权", 1L)
        recorder.discard("t1")
        assertTrue(recorder.snapshotTaskIds().isEmpty())
    }
}
