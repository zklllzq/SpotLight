package com.xmankevin.lightspot.ui.unified

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 大屏右栏整组换 L2：离场的层、进来的层、方向只给一次、播完收尾撤层。 */
class FluxPaneGroupLeaveTest {

    @Test
    fun leave_marksLayersAndIncoming_untilFinished() {
        val group = FluxPaneGroupLeaveCoordinator()
        var left = 0
        group.leave(setOf("heap", "podcast"), incoming = "article", fromKey = null, toKey = null, readyWhen = { true }) {
            left++
        }
        assertTrue(group.isLeaving("heap"))
        assertTrue(group.isLeaving("podcast"))
        assertFalse(group.isLeaving("article"))
        assertTrue(group.isIncoming("article"))

        group.finish(group.generation)
        assertEquals(1, left)
        assertFalse(group.isLeaving("heap"))
        assertFalse(group.isIncoming("article"))
        assertEquals(group.generation, group.leftGeneration("heap"))
        assertEquals(0, group.leftGeneration("article"))
    }

    @Test
    fun direction_isGivenToOneSwitchOnly() {
        val group = FluxPaneGroupLeaveCoordinator()
        group.leave(setOf("podcast"), incoming = null, fromKey = null, toKey = null, readyWhen = { true }) {}
        assertEquals(true, group.consumeDirection())
        assertNull(group.consumeDirection())
    }

    @Test
    fun newLeave_finishesThePreviousOneFirst() {
        val group = FluxPaneGroupLeaveCoordinator()
        val order = mutableListOf<String>()
        group.leave(setOf("article"), incoming = "heap", fromKey = null, toKey = null, readyWhen = { true }) {
            order += "first"
        }
        val first = group.generation
        group.leave(setOf("heap"), incoming = null, fromKey = null, toKey = null, readyWhen = { true }) {
            order += "second"
        }
        assertEquals(listOf("first"), order)
        assertEquals(first, group.leftGeneration("article"))
        assertTrue(group.isLeaving("heap"))
        // 过期的那一段播完回来也不能把新的一段收掉。
        group.finish(first)
        assertTrue(group.isLeaving("heap"))
    }
}
