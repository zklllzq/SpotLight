package com.xmankevin.lightspot.cli

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UnfinishedCapabilityCommandGateTest {
    @Test
    fun hiddenGroupsAreGated() {
        assertTrue(UnfinishedCapabilityCommandGate.applies("capability_group:topic_follow"))
        assertTrue(UnfinishedCapabilityCommandGate.applies("capability_group:research_tracking"))
        assertFalse(UnfinishedCapabilityCommandGate.applies(" capability_group:review_insight "))
    }

    @Test
    fun finishedRowsStayAvailable() {
        assertFalse(UnfinishedCapabilityCommandGate.applies("summary"))
        assertFalse(UnfinishedCapabilityCommandGate.applies("capability_group:article_decision"))
        assertFalse(UnfinishedCapabilityCommandGate.applies(null))
    }
}
