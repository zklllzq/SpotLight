package com.xmankevin.lightspot.data.prefs

import com.xmankevin.lightspot.data.insight.profile.AiUserProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class ConfigExportImportAiUserProfileRoundTripTest {

    @Test
    fun aiUserProfile_exportedConfig_roundTrip() {
        val profile = AiUserProfile(
            readerSummary = "偏好 AI 与安全",
            topFollowTopics = listOf("科技"),
            topFollowTags = listOf("芯片"),
            followTopicCount = 1,
            followTagMappingCount = 2,
            generatedAtMillis = 1_700_000_000_000L,
            followLayerSyncedAtMillis = 1_699_000_000_000L,
            followLayerDiffHint = "新增主题：芯片",
        )
        val exported = ExportedAiUserProfile.from(profile)
        val config = ExportedConfig(version = 1, aiUserProfile = exported)
        val json = ConfigExportImport.toJson(config)
        assertNotNull(json)
        val parsed = ConfigExportImport.fromJson(json)
        assertNotNull(parsed?.aiUserProfile)
        val round = parsed!!.aiUserProfile!!.toProfile()
        assertEquals(profile.readerSummary, round.readerSummary)
        assertEquals(profile.topFollowTopics, round.topFollowTopics)
        assertEquals(profile.topFollowTags, round.topFollowTags)
        assertEquals(profile.followTopicCount, round.followTopicCount)
        assertEquals(profile.generatedAtMillis, round.generatedAtMillis)
        assertEquals(profile.followLayerSyncedAtMillis, round.followLayerSyncedAtMillis)
        assertEquals(profile.followLayerDiffHint, round.followLayerDiffHint)
    }
}
