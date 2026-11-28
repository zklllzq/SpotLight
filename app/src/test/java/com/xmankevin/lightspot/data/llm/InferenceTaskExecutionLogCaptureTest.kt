package com.xmankevin.lightspot.data.llm

import android.util.Log
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

import com.xmankevin.lightspot.data.llm.orchestration.InferenceTaskExecutionLogCapture
class InferenceTaskExecutionLogCaptureTest {

    @Before
    fun setUp() {
        InferenceTaskExecutionLogCapture.discard("task-a")
        InferenceTaskExecutionLogCapture.discard("task-b")
    }

    @Test
    fun takeSnapshot_returnsCapturedLinesAndClearsBuffer() {
        InferenceTaskExecutionLogCapture.append("task-a", Log.DEBUG, "InferencePerf", "e2e_ms=10 taskId=task-a")
        InferenceTaskExecutionLogCapture.append("task-a", Log.INFO, "InferenceTaskCoordinator", "taskCompleted: taskId=task-a")
        val snapshot = InferenceTaskExecutionLogCapture.takeSnapshot("task-a")
        assertEquals(2, snapshot.size)
        assertTrue(snapshot[0].contains("D/InferencePerf:"))
        assertTrue(snapshot[1].contains("I/InferenceTaskCoordinator:"))
        assertTrue(InferenceTaskExecutionLogCapture.takeSnapshot("task-a").isEmpty())
    }

    @Test
    fun takeSnapshotsForTaskIds_mergesAndClearsAll() {
        InferenceTaskExecutionLogCapture.append("batch-a", Log.DEBUG, "T", "line-a")
        InferenceTaskExecutionLogCapture.append("batch-b", Log.INFO, "T", "line-b")
        val merged = InferenceTaskExecutionLogCapture.takeSnapshotsForTaskIds(listOf("batch-a", "batch-b"))
        assertEquals(2, merged.size)
        assertTrue(merged[0].contains("line-a"))
        assertTrue(merged[1].contains("line-b"))
        assertTrue(InferenceTaskExecutionLogCapture.takeSnapshot("batch-a").isEmpty())
    }

    @Test
    fun pruneOrphansExcept_removesStaleTaskBuffers() {
        InferenceTaskExecutionLogCapture.append("task-a", Log.DEBUG, "T", "a")
        InferenceTaskExecutionLogCapture.append("task-b", Log.DEBUG, "T", "b")
        InferenceTaskExecutionLogCapture.pruneOrphansExcept(setOf("task-a"))
        assertEquals(1, InferenceTaskExecutionLogCapture.takeSnapshot("task-a").size)
        assertTrue(InferenceTaskExecutionLogCapture.takeSnapshot("task-b").isEmpty())
    }
}
