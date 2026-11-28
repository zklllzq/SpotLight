package com.xmankevin.lightspot.data.insight

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.insight.topic.TopicCoordinator
class TopicCoordinatorGuardTest {
    @Test
    fun livesInDataInsight_noAppContainer_noUiImport_noHomeViewModel() {
        val src = SourceGuard.read("data/insight/topic/TopicCoordinator.kt")
        assertTrue(src.hasCode("class TopicCoordinator("))
        assertFalse(src.hasCode("AppContainer."))
        assertFalse(src.hasCode("com.xmankevin.lightspot.ui."))
        assertFalse(src.hasCode("HomeViewModel"))
        assertFalse(src.hasCode("HomeUiState"))
        assertTrue(src.hasCode("fun retryTopicClassification()"))
        assertTrue(src.hasCode("fun reclassifyAllWithCustomTopics()"))
    }
}
