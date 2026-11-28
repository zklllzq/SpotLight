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
            "「美联储降息」话题骤增",
            AnomalyAlertText.displayTitle("one 话题骤增，美联储降息", AnomalyAlert.Kind.SURGE),
        )
        assertEquals(
            "「芯片出口管制」话题骤增",
            AnomalyAlertText.displayTitle("1 话题骤增，芯片出口管制", AnomalyAlert.Kind.SURGE),
        )
        assertEquals(
            "「人形机器人」话题骤增",
            AnomalyAlertText.displayTitle("话题骤增：人形机器人", AnomalyAlert.Kind.SURGE),
        )
    }

    @Test
    fun surge_keepsChineseQuotedTemplate() {
        assertEquals(
            "「美联储降息」话题骤增",
            AnomalyAlertText.displayTitle("「美联储降息」话题骤增", AnomalyAlert.Kind.SURGE),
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
    fun surgeTitle_clipsToMaxLen() {
        val topic = "这是一段非常非常长的话题名称用来测试截断是否生效"
        val title = AnomalyAlertText.surgeTitle(topic)
        assertEquals(AnomalyAlertConstraints.TEXT_MAX_LEN, title.length)
        assertTrue(title.startsWith("「"))
        assertTrue(title.endsWith("」话题骤增"))
    }
}
