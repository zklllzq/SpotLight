package com.xmankevin.lightspot.ui.adaptive

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChildPaneStackStateTest {

    @Test
    fun push_pop_maintainsL3ThenL4Order() {
        val stack = ChildPaneStackState(listOf(ChildPaneRoute.None))
        stack.pushInferenceTaskDetail("task-1")
        stack.push(ChildPaneRoute.Podcast("podcast-1"))
        assertTrue(stack.top is ChildPaneRoute.Podcast)
        stack.pop()
        assertTrue(stack.top is ChildPaneRoute.InferenceTaskDetail)
        stack.pop()
        assertEquals(ChildPaneRoute.None, stack.top)
    }

    @Test
    fun pushInferenceTaskDetail_replacesExistingDetailInsteadOfStacking() {
        val stack = ChildPaneStackState(listOf(ChildPaneRoute.None))
        stack.pushInferenceTaskDetail("task-1")
        stack.pushInferenceTaskDetail("task-2")
        assertTrue(stack.top is ChildPaneRoute.InferenceTaskDetail)
        assertEquals("task-2", (stack.top as ChildPaneRoute.InferenceTaskDetail).taskId)
        assertEquals(
            1,
            stack.stack.count { it is ChildPaneRoute.InferenceTaskDetail },
        )
        stack.pop()
        assertEquals(ChildPaneRoute.None, stack.top)
    }

    @Test
    fun encode_decode_roundTrip() {
        val routes = listOf(
            ChildPaneRoute.InferenceTaskDetail("t1"),
            ChildPaneRoute.ArticleFromSettings("https://example.com/a"),
            ChildPaneRoute.Podcast("p1"),
            ChildPaneRoute.HdrVerification,
            ChildPaneRoute.LiveVerification,
        )
        routes.forEach { original ->
            val encoded = original.encode()
            assertEquals(original, decodeChildPaneRoute(encoded))
        }
    }

    @Test
    fun pushHdrVerification_keepsUnderL2Semantics() {
        val stack = ChildPaneStackState(listOf(ChildPaneRoute.None))
        stack.pushHdrVerification()
        assertEquals(ChildPaneRoute.HdrVerification, stack.top)
        stack.pop()
        assertEquals(ChildPaneRoute.None, stack.top)
    }
}
