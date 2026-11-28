package com.xmankevin.lightspot.data.llm

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.llm.translate.OnDeviceTranslateOutcome
class OnDeviceTranslateOutcomeQueueContractTest {

    @Test
    fun queue_readsTranslateOutcomePartialSuccess() {
        val queue = readMain("data/llm/OnDeviceTaskQueue.kt")
        assertTrue(queue.hasCode("OnDeviceTranslateOutcome"))
        assertTrue(queue.hasCode("translateOutcome?.partialSuccess == true"))
        assertFalse(queue.hasCode("packed units still unusable, refuse success"))
    }

    @Test
    fun taskCardPartial_comesFromOutcomeNotUiState() {
        // 重试全愈后任务卡须显示「运行成功」：禁止从 UI 状态 translationPartial 回填 partial
        // （文章未打开时该状态是重试开始时的陈旧 true，曾把全愈任务卡错标成「部分运行成功」）
        val helper = readMain("data/llm/translate/TranslationCoordinator.kt")
        assertFalse(
            "任务卡 partial 只认 outcome，禁止用 UI 状态回填",
            helper.hasCode("outcome.copy(partialSuccess = true)"),
        )
        val queue = readMain("data/llm/OnDeviceTaskQueue.kt")
        assertTrue(queue.hasCode("translateOutcome?.partialSuccess == true"))
    }

    @Test
    fun cacheEntry_carriesPartialAndDraftFields() {
        val entryModels = readMain("data/prefs/FeedCacheEntryModels.kt")
        assertTrue(entryModels.hasCode("val partialSuccess: Boolean = false"))
        assertTrue(entryModels.hasCode("val sourceUnits: List<String>? = null"))
        assertTrue(entryModels.hasCode("val glossary: List<"))
        val cache = readMain("data/prefs/FeedCacheDataStore.kt")
        assertTrue(cache.hasCode("return entry.copy(translatedTitle = title, translatedBody = body)"))
    }

    private fun readMain(relative: String): String = SourceGuard.read(relative)

}
