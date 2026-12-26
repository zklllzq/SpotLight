package com.xmankevin.lightspot.data.prefs

import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.test.guard.hasCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 独立洞察库撤干净：文件、容器字段、装配、运行时、守卫名单都不得再出现。
 * 画像 B 层关注/排斥字段必须继续保留。
 */
class ReadingInsightsStoreRemovalGuardTest {

    @Test
    fun independentInsightStoreFileAndWiringAreGone() {
        val storeFile = File(SourceGuard.mainJavaRoot(), "data/prefs/ReadingInsightsDataStore.kt")
        assertFalse("独立洞察库文件必须删除", storeFile.exists())

        val container = KotlinAst.parseMain("AppContainer.kt")
        assertEquals(0, KotlinAst.referenceCount(container, "readingInsightsDataStore"))
        assertEquals(0, KotlinAst.referenceCount(container, "ReadingInsightsDataStore"))

        val graph = KotlinAst.parseMain("core/graph/LlmProcessGraph.kt")
        assertEquals(0, KotlinAst.referenceCount(graph, "readingInsightsDataStore"))

        val runtime = KotlinAst.parseMain("data/llm/aiprofile/AiProfileRuntime.kt")
        assertEquals(0, KotlinAst.referenceCount(runtime, "readingInsightsDataStore"))
        assertEquals(0, KotlinAst.referenceCount(runtime, "ReadingInsightsDataStore"))

        val generator = KotlinAst.parseMain("data/llm/aiprofile/ReadingInsightLayerGenerator.kt")
        assertEquals(0, KotlinAst.referenceCount(generator, "ReadingInsightsDataStore"))

        val allow = com.xmankevin.lightspot.test.guard.KotlinAst.codeOnly(
            File(
                SourceGuard.repoRoot(),
                "app/src/test/java/com/xmankevin/lightspot/test/guard/Stage0Allowlists.kt",
            ),
        )
        assertFalse(allow.hasCode("readingInsightsDataStore"))
    }

    @Test
    fun profileFollowAndNiFieldsStayWritable() {
        val profile = SourceGuard.read("data/insight/profile/AiUserProfile.kt")
        assertTrue(profile.hasCode("topFollowTopics"))
        assertTrue(profile.hasCode("topFollowTags"))
        assertTrue(profile.hasCode("notInterestedThemes"))
        assertTrue(profile.hasCode("notInterestedSampleTitles"))
        assertTrue(profile.hasCode("readingInsightSnapshots"))
    }

    @Test
    fun insightLayerWritesSnapshotsWithoutModel() {
        val generator = SourceGuard.read("data/llm/aiprofile/ReadingInsightLayerGenerator.kt")
        assertFalse(generator.hasCode("runCapabilityPrompt"))
        assertFalse(generator.hasCode("CloudLlmOutput.TEXT"))
        assertTrue(generator.hasCode("upsertInsightSnapshots"))
        assertTrue(generator.hasCode("readingInsightBlindSpots"))
    }
}
