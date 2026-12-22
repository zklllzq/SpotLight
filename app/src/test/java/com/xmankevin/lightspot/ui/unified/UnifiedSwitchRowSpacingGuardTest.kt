package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UnifiedSwitchRowSpacingGuardTest {
    @Test
    fun switchRowsShareTheCardTrailingGap() {
        val keyWrapper = """(?:key\([^{}]*\)\s*\{\s*)?"""
        val gap = Regex("""Spacer\(Modifier\.size\(UnifiedCardTextToTrailingSpacing\)\)\s*${keyWrapper}UnifiedSwitch""")
        val oldGap = Regex("""Spacer\(Modifier\.size\((4|12)\.dp\)\)\s*${keyWrapper}UnifiedSwitch""")
        listOf(
            "ui/screens/AiCapabilitySettingsScreen.kt",
            "ui/screens/PodcastPersonalizationScreen.kt",
            "ui/screens/MoreSettingsScreen.kt",
            "ui/screens/LlmSettingsScreen.kt",
        ).forEach { rel ->
            val text = SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/$rel").readCode()
            assertTrue(rel, gap.containsMatchIn(text))
            assertFalse(rel, oldGap.containsMatchIn(text))
        }
    }
}
