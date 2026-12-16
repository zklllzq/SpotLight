package com.xmankevin.lightspot.data.insight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.insight.anomaly.AnomalyAlert
import com.xmankevin.lightspot.data.insight.anomaly.AnomalyAlertConstraints
import com.xmankevin.lightspot.data.insight.anomaly.AnomalyAlertText
class AnomalyAlertTextTest {

    @Test
    fun surge_rewritesMixedEnglishCountBeforeLabel() {
        assertEquals(
            "本批出现「美联储降息」话题骤增",
            AnomalyAlertText.displayTitle("one 话题骤增，美联储降息", AnomalyAlert.Kind.SURGE),
        )
        assertEquals(
            "本批出现「芯片出口管制」话题骤增",
            AnomalyAlertText.displayTitle("1 话题骤增，芯片出口管制", AnomalyAlert.Kind.SURGE),
        )
        assertEquals(
            "本批出现「人形机器人」话题骤增",
            AnomalyAlertText.displayTitle("话题骤增：人形机器人", AnomalyAlert.Kind.SURGE),
        )
    }

    @Test
    fun surge_keepsChineseQuotedTemplate() {
        assertEquals(
            "本批出现「美联储降息」话题骤增",
            AnomalyAlertText.displayTitle("「美联储降息」话题骤增", AnomalyAlert.Kind.SURGE),
        )
        assertEquals(
            "本批出现「美联储降息」话题骤增",
            AnomalyAlertText.displayTitle("本批出现「美联储降息」话题骤增", AnomalyAlert.Kind.SURGE),
        )
    }

    @Test
    fun surge_englishOnlyFallsBackToChineseLabel() {
        assertEquals(
            "话题骤增",
            AnomalyAlertText.displayTitle("one topic surge", AnomalyAlert.Kind.SURGE),
        )
    }

    @Test
    fun surgeTitle_clipsQuotedCoreToTenChars() {
        val topic = "这是一段非常非常长的话题名称用来测试截断是否生效"
        assertEquals(
            "本批出现「这是一段非常非常长的⋯」话题骤增",
            AnomalyAlertText.surgeTitle(topic),
        )
        assertTrue(AnomalyAlertText.surgeTitle(topic).length <= AnomalyAlertConstraints.TEXT_MAX_LEN)
    }

    @Test
    fun quotedCoreOfTenCharsStaysWhole() {
        assertEquals(
            "本批出现「教师工资减半方案出台」辟谣",
            AnomalyAlertText.debunkTitle("教师工资减半方案出台"),
        )
    }

    @Test
    fun legacyReversalSuffixAndLongCoreRewriteOnDisplay() {
        assertEquals(
            "本批出现「阿里加速转向国产算力⋯」反转",
            AnomalyAlertText.displayTitle(
                "本批出现「阿里加速转向国产算力的核心逻辑」结论反转",
                AnomalyAlert.Kind.REVERSAL,
            ),
        )
        assertEquals(
            "本批出现「决赛最后一分钟」反转",
            AnomalyAlertText.reversalTitle("决赛最后一分钟"),
        )
    }
}
