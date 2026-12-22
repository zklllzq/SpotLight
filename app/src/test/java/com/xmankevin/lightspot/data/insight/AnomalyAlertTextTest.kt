package com.xmankevin.lightspot.data.insight

import com.xmankevin.lightspot.data.insight.anomaly.AnomalyAlert
import com.xmankevin.lightspot.data.insight.anomaly.AnomalyAlertText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AnomalyAlertTextTest {

    @Test
    fun titleShowsTheWholeTopic() {
        assertEquals(
            "本批出现「铁路畅行积分12月31日统一清零」辟谣",
            AnomalyAlertText.title("铁路畅行积分12月31日统一清零", AnomalyAlert.Kind.DEBUNK),
        )
    }

    @Test
    fun identityKeepsTheFormerStoredWording() {
        assertEquals("手机内存价格连续三个⋯", AnomalyAlertText.identityCore("手机内存价格连续三个月上涨"))
        assertEquals("一二三四五六七八九十", AnomalyAlertText.identityCore("一二三四五六七八九十"))
        assertEquals(
            AnomalyAlert.computeSignature("本批出现「手机内存价格连续三个⋯」话题骤增", AnomalyAlert.Kind.SURGE, listOf("https://e")),
            AnomalyAlert.computeSignature(
                AnomalyAlertText.title(AnomalyAlertText.identityCore("手机内存价格连续三个月上涨"), AnomalyAlert.Kind.SURGE),
                AnomalyAlert.Kind.SURGE,
                listOf("https://e"),
            ),
        )
    }

    @Test
    fun isoDateIsNotCutInHalf() {
        assertEquals(
            "本批出现「发布会改期到⋯」辟谣",
            AnomalyAlertText.displayTitle("发布会改期到2026-12-31举行", AnomalyAlert.Kind.DEBUNK),
        )
    }

    @Test
    fun longTopicIsClippedOnScreenWithoutBreakingADate() {
        fun shown(topic: String) = AnomalyAlertText.displayTitle(topic, AnomalyAlert.Kind.DEBUNK)
        assertEquals("本批出现「一二三四五六七八九十」辟谣", shown("一二三四五六七八九十"))
        assertEquals("本批出现「一二三四五六七八九十⋯」辟谣", shown("一二三四五六七八九十甲"))
        assertEquals("本批出现「铁路畅行积分⋯」辟谣", shown("铁路畅行积分12月31日统一清零"))
        assertEquals("本批出现「2026年12月31日⋯」辟谣", shown("2026年12月31日积分清零"))
    }

    @Test
    fun storedSurgeTitlesInAnyOldFormatYieldTheTopic() {
        listOf("one 话题骤增，美联储降息", "「美联储降息」话题骤增", "本批出现「美联储降息」话题骤增", "话题骤增：美联储降息").forEach {
            assertEquals("美联储降息", topicOf(it, AnomalyAlert.Kind.SURGE))
        }
        assertNull(topicOf("one topic surge", AnomalyAlert.Kind.SURGE))
    }

    @Test
    fun storedClippedTitleIsRestoredFromTheFullClaim() {
        assertEquals(
            "铁路畅行积分12月31日统一清零",
            topicOf("本批出现「铁路畅行积分12月3⋯」辟谣", AnomalyAlert.Kind.DEBUNK, "铁路畅行积分12月31日统一清零 辟谣"),
        )
    }

    @Test
    fun storedTitleThatCannotBeRestoredHasNoTopic() {
        assertNull(topicOf("本批出现「铁路畅行积分12月3⋯」辟谣", AnomalyAlert.Kind.DEBUNK, "铁路畅行积分 统一清零"))
        assertNull(topicOf("本批出现「铁路畅行积分12月3」辟谣", AnomalyAlert.Kind.DEBUNK))
        assertNull(topicOf("本批出现「对腾龙的收购提案」反转", AnomalyAlert.Kind.REVERSAL))
        assertNull(topicOf("本批出现「200亿欠款”消息」辟谣", AnomalyAlert.Kind.DEBUNK))
        assertNull(topicOf("本批出现结论反转信号", AnomalyAlert.Kind.REVERSAL))
        assertNull(topicOf("本批出现辟谣相关报道", AnomalyAlert.Kind.DEBUNK))
    }

    @Test
    fun oldReversalSuffixStillReads() {
        assertEquals("索尼收购腾龙", topicOf("本批出现「索尼收购腾龙」结论反转", AnomalyAlert.Kind.REVERSAL))
    }

    private fun topicOf(text: String, kind: AnomalyAlert.Kind, searchQuery: String = "") =
        AnomalyAlertText.topicOf(AnomalyAlert(text, kind, listOf("https://e"), "sig", searchQuery))
}
