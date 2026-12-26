package com.xmankevin.lightspot.data.llm.queue

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class InterruptedTaskPendingRemovalStoreTest {

    @Before
    fun reset() {
        InterruptedTaskPendingRemovalStore.clear(InterruptedTaskPendingRemovalStore.pendingIds.value)
    }

    @Test
    fun acknowledgeAbsent_keepsHidingUntilFlowDropsTheId() {
        InterruptedTaskPendingRemovalStore.mark(listOf("task-a", "task-b"))
        InterruptedTaskPendingRemovalStore.acknowledgeAbsent(setOf("task-a", "task-b", "other"))
        assertEquals(setOf("task-a", "task-b"), InterruptedTaskPendingRemovalStore.pendingIds.value)

        InterruptedTaskPendingRemovalStore.acknowledgeAbsent(setOf("task-b"))
        assertEquals(setOf("task-b"), InterruptedTaskPendingRemovalStore.pendingIds.value)
        assertFalse("task-a" in InterruptedTaskPendingRemovalStore.pendingIds.value)
        assertTrue("task-b" in InterruptedTaskPendingRemovalStore.pendingIds.value)
    }
}
