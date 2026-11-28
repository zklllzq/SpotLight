package com.xmankevin.lightspot.ui.screens

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InferenceTaskListCrossGroupMotionTest {

    @Test
    fun computeNewEnterLazyKeys_groupMoveSameTaskId_isNotNewEnter() {
        val prev = setOf("inf_fg_batch1", "inf_hdr_running", "inf_hdr_queued")
        val cur = setOf("inf_fg_batch1", "inf_hdr_queued", "inf_hdr_history")
        val newKeys = computeNewEnterLazyKeys(prev, cur)
        assertFalse(newKeys.contains("inf_fg_batch1"))
        assertTrue(newKeys.contains("inf_hdr_history"))
    }
}
