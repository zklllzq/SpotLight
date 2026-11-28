package com.xmankevin.lightspot.data.llm

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.llm.summary.MultiSummaryOutlookAppender
class MultiSummaryOutlookAppenderTest {

    @Test
    fun noWebSearch_usesLocalFutureOutlook() = runTest {
        val body = "【人工智能】\n• 要点一"
        var webCalled = false
        var localCalled = false
        val result = MultiSummaryOutlookAppender.appendOutlookClosing(
            bodyText = body,
            keywords = listOf("人工智能"),
            resolveSearchPrefix = { "" },
            generateWebAugmentedOutlook = { _, _ ->
                webCalled = true
                Result.success("未来展望：联网")
            },
            generateLocalOutlook = {
                localCalled = true
                Result.success("未来展望：本地趋势")
            },
        )
        assertFalse(webCalled)
        assertTrue(localCalled)
        assertTrue(result.contains("未来展望：本地趋势"))
        assertTrue(result.startsWith(body))
    }

    @Test
    fun withWebSearch_prefersWebAugmentedOutlook() = runTest {
        val body = "【商业】\n• 要点"
        var localCalled = false
        val result = MultiSummaryOutlookAppender.appendOutlookClosing(
            bodyText = body,
            keywords = emptyList(),
            resolveSearchPrefix = { "检索前缀" },
            generateWebAugmentedOutlook = { _, prefix ->
                assertEquals("检索前缀", prefix)
                Result.success("未来展望：联网增强")
            },
            generateLocalOutlook = {
                localCalled = true
                Result.success("未来展望：本地")
            },
        )
        assertFalse(localCalled)
        assertTrue(result.contains("未来展望：联网增强"))
    }

    @Test
    fun webFailure_fallsBackToLocalOutlook() = runTest {
        val body = "【商业】\n• 要点"
        var localCalled = false
        val result = MultiSummaryOutlookAppender.appendOutlookClosing(
            bodyText = body,
            keywords = listOf("商业"),
            resolveSearchPrefix = { "前缀" },
            generateWebAugmentedOutlook = { _, _ -> Result.failure(RuntimeException("timeout")) },
            generateLocalOutlook = {
                localCalled = true
                Result.success("未来展望：回退本地")
            },
        )
        assertTrue(localCalled)
        assertTrue(result.contains("未来展望：回退本地"))
    }

    @Test
    fun alreadyHasOutlook_skipsGeneration() = runTest {
        val body = "正文\n\n未来展望：已有"
        var called = false
        val result = MultiSummaryOutlookAppender.appendOutlookClosing(
            bodyText = body,
            keywords = listOf("x"),
            resolveSearchPrefix = { called = true; "" },
            generateWebAugmentedOutlook = { _, _ -> Result.success("未来展望：新") },
            generateLocalOutlook = { Result.success("未来展望：新") },
        )
        assertEquals(body, result)
        assertFalse(called)
    }
}
