package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.data.insight.anomaly.AnomalyAlert
import com.xmankevin.lightspot.data.insight.anomaly.AnomalyAlertText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Test

class DebugInboxAnomalyScenarioTest {
    @Test
    fun everyInjectedAlertPassesTheProductionTopicGate() {
        for (scenario in DebugInboxAnomalyScenario.entries - DebugInboxAnomalyScenario.CLEAR) {
            val alert = buildDebugInboxAnomalyAlerts(scenario, listOf("https://example.com/a")).single()
            assertNotNull(scenario.name, AnomalyAlertText.topicOf(alert))
        }
    }

    @Test
    fun injectedAlert_carriesFiveSourcesAndFiveTimelinePoints() {
        val alerts = buildDebugInboxAnomalyAlerts(
            DebugInboxAnomalyScenario.SURGE,
            listOf("https://example.com/a"),
        )
        val alert = alerts.single()
        assertEquals(AnomalyAlert.EnrichState.ENRICHED, alert.enrichState)
        assertEquals(5, alert.evidenceSources?.size)
        assertEquals(5, alert.timeline?.size)
        assertEquals("https://example.com/a", alert.evidenceSources?.first()?.url)
        assertFalse(alert.evidenceSources.orEmpty().any { it.title.contains("话题骤增") })
    }
}
