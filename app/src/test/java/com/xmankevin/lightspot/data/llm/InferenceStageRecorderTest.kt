package com.xmankevin.lightspot.data.llm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.llm.inference.InferenceStageRecorder
class InferenceStageRecorderTest {

    @Test
    fun drain_returnsRecordedEvents_andClearsBuffer() {
        val recorder = InferenceStageRecorder()
        recorder.record("t1", "prefill", "Prefill", 120L)
        recorder.record("t1", "decode", "Decode", 800L)
        val events = recorder.drainForTask("t1")
        assertEquals(2, events.size)
        assertEquals("prefill", events[0].stageId)
        assertTrue(recorder.drainForTask("t1").isEmpty())
    }

    @Test
    fun discard_removesPendingEvents() {
        val recorder = InferenceStageRecorder()
        recorder.record("t2", "unload", "卸载", 50L)
        recorder.discard("t2")
        assertTrue(recorder.drainForTask("t2").isEmpty())
    }
}
