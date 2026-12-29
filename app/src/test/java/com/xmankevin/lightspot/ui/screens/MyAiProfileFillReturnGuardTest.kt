package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.hasText
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MyAiProfileFillReturnGuardTest {

    @Test
    fun fillArticle_returnsToBlindSpotCard_notReadingFeedLink() {
        val insight = SourceGuard.read("ui/screens/MyAiProfileInsightItems.kt")
        val grid = SourceGuard.read("ui/unified/UnifiedInsightSignalCard.kt")
        assertTrue(insight.hasCode("anchorKey"))
        assertTrue(insight.hasText("insight.blind."))
        assertTrue(grid.hasCode("anchorKey"))
        assertTrue(insight.hasText("settings.profile.insight.fill"))
        assertTrue(insight.hasCode("showTrailingArrow"))
        assertFalse(insight.hasCode("UnifiedCapsuleButton"))
        val reading = SourceGuard.read("ui/screens/MyAiProfileScreen.kt")
        assertTrue(reading.hasCode("FeedCard("))
        assertFalse(insight.hasCode("anchorKey = fillLink"))
    }
}
