package com.xmankevin.lightspot.data.llm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.llm.inboxtriage.INBOX_TRIAGE_CLASSIFIER_SYSTEM_PROMPT
import com.xmankevin.lightspot.data.llm.inboxtriage.ONDEVICE_READLATER_ORDER_SYSTEM_PROMPT
import com.xmankevin.lightspot.data.llm.inboxtriage.inboxTriageReadLaterArticleTitleSuffix
import com.xmankevin.lightspot.data.llm.inboxtriage.readLaterOnDeviceBatchCount
class ReadLaterTriageBatchTest {

    @Test
    fun readLaterOnDeviceBatchCount_threeItems_singleBatch() {
        assertEquals(1, readLaterOnDeviceBatchCount(3))
    }

    @Test
    fun readLaterOnDeviceBatchCount_thirtyNineItems_twoBatches() {
        assertEquals(2, readLaterOnDeviceBatchCount(39))
    }

    @Test
    fun readLaterOnDeviceBatchCount_fortyOneItems_twoBatches() {
        assertEquals(2, readLaterOnDeviceBatchCount(41))
    }

    @Test
    fun readLaterOnDeviceBatchCount_oneHundredItems_fiveBatches() {
        assertEquals(5, readLaterOnDeviceBatchCount(100))
    }

    @Test
    fun readLaterOnDeviceBatchCount_belowTwo_returnsZero() {
        assertEquals(0, readLaterOnDeviceBatchCount(0))
        assertEquals(0, readLaterOnDeviceBatchCount(1))
    }

    @Test
    fun inboxTriageReadLaterArticleTitleSuffix_reflectsFullCount() {
        assertNull(inboxTriageReadLaterArticleTitleSuffix(1, onDevice = true))
        assertEquals(
            "稍后读 41 条（端侧分批）",
            inboxTriageReadLaterArticleTitleSuffix(41, onDevice = true),
        )
        assertNull(inboxTriageReadLaterArticleTitleSuffix(100, onDevice = false))
    }

    @Test
    fun onDeviceReadLaterOrderPrompt_isIndexLineNotJsonBuckets() {
        assertTrue(ONDEVICE_READLATER_ORDER_SYSTEM_PROMPT.contains("READLATER_ORDER"))
        assertFalse(ONDEVICE_READLATER_ORDER_SYSTEM_PROMPT.contains("JSON"))
        assertTrue(INBOX_TRIAGE_CLASSIFIER_SYSTEM_PROMPT.contains("索引|类别|堆名"))
        assertFalse(INBOX_TRIAGE_CLASSIFIER_SYSTEM_PROMPT.contains("JSON 数组"))
    }
}
