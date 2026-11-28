package com.xmankevin.lightspot.data.prefs

import com.xmankevin.lightspot.data.insight.profile.AiProfileReadingFactRecord
import com.xmankevin.lightspot.data.insight.profile.AiUserProfile
import com.xmankevin.lightspot.data.insight.profile.InboxTriageLabelAtRead
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class ConfigExportImportReadingFactsRoundTripTest {

    @Test
    fun readingFacts_exportedConfig_roundTrip() {
        val profile = AiUserProfile(
            readerSummary = "常深读 AI 资讯",
            readingFacts = listOf(
                AiProfileReadingFactRecord(
                    link = "https://example.com/a",
                    title = "测试标题",
                    source = "来源",
                    peerMatchText = "测试 peer",
                    lastReadAtMillis = 1_700_000_000_000L,
                    totalDwellMs = 12_000L,
                    wordCount = 800,
                    engagementRatio = 0.72f,
                    triageLabel = InboxTriageLabelAtRead.NOW,
                ),
            ),
            readingFactsUpdatedAtMillis = 1_700_000_100_000L,
            generatedAtMillis = 1_699_000_000_000L,
        )
        val exported = ExportedAiUserProfile.from(profile)
        val config = ExportedConfig(version = 1, aiUserProfile = exported)
        val json = ConfigExportImport.toJson(config)
        assertNotNull(json)
        val parsed = ConfigExportImport.fromJson(json)
        val round = parsed!!.aiUserProfile!!.toProfile()
        assertEquals(1, round.readingFacts.size)
        assertEquals("https://example.com/a", round.readingFacts.first().link)
        assertEquals(InboxTriageLabelAtRead.NOW, round.readingFacts.first().triageLabel)
        assertEquals(1_700_000_100_000L, round.readingFactsUpdatedAtMillis)
    }
}
