package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.data.insight.anomaly.AnomalyAlert
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class DebugInboxAnomalyScenarioTest {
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
