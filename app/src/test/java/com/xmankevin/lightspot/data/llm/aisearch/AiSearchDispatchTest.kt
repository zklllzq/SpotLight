package com.xmankevin.lightspot.data.llm.aisearch

import org.junit.Assert.assertEquals
import org.junit.Test

class AiSearchDispatchTest {

    @Test
    fun cloud_always_runs_now_cloud_even_when_generating() {
        assertEquals(
            AiSearchDispatch.RUN_NOW_CLOUD,
            resolveAiSearchDispatch(
                runningLlmGeneration = true,
                setting = AiSearchSetting.CLOUD,
            ),
        )
        assertEquals(
            AiSearchDispatch.RUN_NOW_CLOUD,
            resolveAiSearchDispatch(
                runningLlmGeneration = false,
                setting = AiSearchSetting.CLOUD,
            ),
        )
    }

    @Test
    fun on_device_without_generation_runs_full_setting() {
        assertEquals(
            AiSearchDispatch.RUN_NOW_FULL,
            resolveAiSearchDispatch(
                runningLlmGeneration = false,
                setting = AiSearchSetting.EMBEDDING,
            ),
        )
        assertEquals(
            AiSearchDispatch.RUN_NOW_FULL,
            resolveAiSearchDispatch(
                runningLlmGeneration = false,
                setting = AiSearchSetting.EMBEDDING_PLUS_MAIN,
            ),
        )
    }

    @Test
    fun on_device_while_generating_falls_back_to_embed_only() {
        assertEquals(
            AiSearchDispatch.RUN_NOW_EMBED,
            resolveAiSearchDispatch(
                runningLlmGeneration = true,
                setting = AiSearchSetting.EMBEDDING,
            ),
        )
        assertEquals(
            AiSearchDispatch.RUN_NOW_EMBED,
            resolveAiSearchDispatch(
                runningLlmGeneration = true,
                setting = AiSearchSetting.EMBEDDING_PLUS_MAIN,
            ),
        )
    }

    @Test
    fun interactive_search_must_not_wait_for_generation_idle() {
        assertEquals(false, interactiveSearchMayWaitForGenerationIdle())
    }

    @Test
    fun concurrent_running_allows_one_generation_plus_one_search() {
        assertEquals(
            true,
            allowsConcurrentOnDeviceRunning(
                incomingTaskType = AI_SEARCH_TASK_TYPE,
                runningTaskTypes = listOf("翻译"),
            ),
        )
        assertEquals(
            true,
            allowsConcurrentOnDeviceRunning(
                incomingTaskType = "每日简报",
                runningTaskTypes = listOf(AI_SEARCH_TASK_TYPE),
            ),
        )
        assertEquals(
            false,
            allowsConcurrentOnDeviceRunning(
                incomingTaskType = AI_SEARCH_TASK_TYPE,
                runningTaskTypes = listOf(AI_SEARCH_TASK_TYPE),
            ),
        )
        assertEquals(
            false,
            allowsConcurrentOnDeviceRunning(
                incomingTaskType = "翻译",
                runningTaskTypes = listOf("每日简报"),
            ),
        )
    }

    @Test
    fun query_expansion_only_when_full_and_embedding_plus_main() {
        assertEquals(
            true,
            allowsQueryExpansion(AiSearchDispatch.RUN_NOW_FULL, AiSearchSetting.EMBEDDING_PLUS_MAIN),
        )
        assertEquals(
            false,
            allowsQueryExpansion(AiSearchDispatch.RUN_NOW_FULL, AiSearchSetting.EMBEDDING),
        )
        assertEquals(
            false,
            allowsQueryExpansion(AiSearchDispatch.RUN_NOW_EMBED, AiSearchSetting.EMBEDDING_PLUS_MAIN),
        )
    }
}
