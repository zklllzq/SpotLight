package com.xmankevin.lightspot.data.prefs

import com.xmankevin.lightspot.data.insight.triage.InboxTriageMemberPlacement
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TriageFollowAndWordTimeExportTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun exportRoundTripKeepsTriageFollowsPlacementsAndWordTimes() {
        val triage = ExportedInboxTriage(
            followedHeapTitles = listOf("美联储"),
            memberPlacements = listOf(InboxTriageMemberPlacement("https://a", "美联储")),
        )
        val encoded = json.encodeToString(ExportedInboxTriage.serializer(), triage)
        val decoded = json.decodeFromString(ExportedInboxTriage.serializer(), encoded)
        assertEquals(listOf("美联储"), decoded.followedHeapTitles)
        assertEquals("https://a", decoded.memberPlacements?.single()?.link)
        val round = PodcastRoundInfo(
            roundId = "1",
            speaker = "host",
            text = "你好",
            charEndTimesMs = listOf(400L, 800L),
        )
        val roundBack = json.decodeFromString(
            PodcastRoundInfo.serializer(),
            json.encodeToString(PodcastRoundInfo.serializer(), round),
        )
        assertEquals(listOf(400L, 800L), roundBack.charEndTimesMs)
    }

    @Test
    fun oldConfigMissingTheNewFieldsDecodesEmpty() {
        val triage = json.decodeFromString(ExportedInboxTriage.serializer(), """{"done_links":[]}""")
        assertNull(triage.followedHeapTitles)
        assertNull(triage.memberPlacements)
        val round = json.decodeFromString(
            PodcastRoundInfo.serializer(),
            """{"roundId":"1","speaker":"host","text":"你好"}""",
        )
        assertNull(round.charEndTimesMs)
    }
}
