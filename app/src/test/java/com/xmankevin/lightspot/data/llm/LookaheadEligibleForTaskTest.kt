package com.xmankevin.lightspot.data.llm

import org.junit.Assert.assertFalse
import org.junit.Test

import com.xmankevin.lightspot.data.llm.podcast.lookaheadEligibleForTask
/** Lookahead 已移除；[lookaheadEligibleForTask] 恒为 false。 */
class LookaheadEligibleForTaskTest {

    @Test
    fun `lookahead 已关闭`() {
        assertFalse(lookaheadEligibleForTask(LlmTaskRouter.TaskType.FAVORITE_SUMMARY))
        assertFalse(lookaheadEligibleForTask(LlmTaskRouter.TaskType.FAVORITE_TAGS))
        assertFalse(lookaheadEligibleForTask(null))
        assertFalse(lookaheadEligibleForTask(LlmTaskRouter.TaskType.PODCAST_ARTICLE))
    }
}
