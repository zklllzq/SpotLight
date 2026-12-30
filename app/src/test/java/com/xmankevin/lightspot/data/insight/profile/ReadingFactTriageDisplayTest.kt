package com.xmankevin.lightspot.data.insight.profile

import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.ui.screens.buildReadingFactMetaPreview
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadingFactTriageDisplayTest {

    @Test
    fun missingLiveLabel_showsOnlyDepth() {
        val preview = buildReadingFactMetaPreview(
            fact = fact(),
            liveLabel = null,
        )
        assertEquals("", preview.label)
        assertTrue(preview.body.contains("阅读深度"))
        assertFalse(preview.body.contains("未分流"))
        assertFalse(preview.label.contains("未分流"))
        assertFalse(preview.label.contains("未知"))
    }

    @Test
    fun liveNowLabel_showsOnSubtitle() {
        val preview = buildReadingFactMetaPreview(
            fact = fact(),
            liveLabel = InboxTriageLabelAtRead.NOW,
        )
        assertEquals("立即读", preview.label)
    }

    @Test
    fun prompt_omitsUnknownAndMissingLabels() {
        val block = buildReadingFactsBlock(
            facts = listOf(fact()),
            liveLabelsByLink = emptyMap(),
        )
        assertFalse(block.contains("未知"))
        assertFalse(block.contains("未分流"))
        assertTrue(block.contains("深度"))
    }

    @Test
    fun factRecord_noLongerKeepsYearTriageField() {
        val record = SourceGuard.read("data/insight/profile/AiProfileReadingFactRecord.kt")
        assertFalse(record.hasCode("triageLabel"))
        val screen = SourceGuard.read("ui/screens/MyAiProfileScreen.kt")
        assertFalse(screen.hasCode("未分流"))
        assertFalse(screen.hasCode("fact.triageLabel"))
        assertFalse(screen.hasCode("inboxTriage"))
        val vm = SourceGuard.read("ui/screens/MyAiProfileViewModel.kt")
        assertTrue(vm.hasCode("matchStores.liveTriageLabels()"))
        val prompt = SourceGuard.read("data/insight/profile/AiProfileReadingFactsPrompt.kt")
        assertFalse(prompt.hasCode("未知"))
        assertFalse(KotlinAst.functionTail(prompt, "buildReadingFactsBlock").hasCode("fact.triageLabel"))
    }

    private fun fact() = AiProfileReadingFactRecord(
        link = "https://a",
        title = "标题",
        lastReadAtMillis = 1L,
        totalDwellMs = 4_000L,
        wordCount = 80,
        engagementRatio = 0.4f,
    )
}
