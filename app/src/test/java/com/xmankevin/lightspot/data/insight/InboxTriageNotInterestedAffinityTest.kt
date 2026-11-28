package com.xmankevin.lightspot.data.insight

import com.xmankevin.lightspot.data.model.FeedItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.insight.triage.InboxTriageNotInterestedAffinity
import com.xmankevin.lightspot.data.insight.triage.buildNotInterestedAffinityPromptAppendix
class InboxTriageNotInterestedAffinityTest {

    @Test
    fun softNudge_laterToSkip_atLoweredThreshold() {
        assertEquals(
            "SKIP",
            InboxTriageNotInterestedAffinity.applySoftNudgeBucket("LATER", 0.85f, followLiteralScore = 0),
        )
        assertEquals(
            "LATER",
            InboxTriageNotInterestedAffinity.applySoftNudgeBucket("LATER", 0.84f, followLiteralScore = 0),
        )
    }

    @Test
    fun softNudge_nowChainsToSkip_whenAffinityHigh() {
        assertEquals(
            "SKIP",
            InboxTriageNotInterestedAffinity.applySoftNudgeBucket("NOW", 0.91f, followLiteralScore = 0),
        )
    }

    @Test
    fun softNudge_skipsWhenFollowLiteralScoreHigh() {
        assertEquals(
            "LATER",
            InboxTriageNotInterestedAffinity.applySoftNudgeBucket("LATER", 0.99f, followLiteralScore = 6),
        )
    }

    @Test
    fun affinityAppendix_encouragesSkipForHighSimilarity() {
        val items = listOf(
            FeedItem(
                title = "娱乐八卦",
                link = "https://example.com/ni",
                description = "摘要",
                pubDate = "2025-01-01",
                source = "测试",
            ),
        )
        val appendix = buildNotInterestedAffinityPromptAppendix(
            items,
            mapOf("https://example.com/ni" to 0.80f),
        )
        assertTrue(appendix.contains("应优先 SKIP"))
        assertTrue(appendix.contains("禁止把无关相近条目一律塞进 LATER"))
        assertFalse(appendix.contains("禁止因相似度中等就批量 SKIP"))
    }
}
