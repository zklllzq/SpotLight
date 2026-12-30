package com.xmankevin.lightspot.cli

import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.hasText
import com.xmankevin.lightspot.test.guard.readCode
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CliReadingFactTriageObserveGuardTest {

    @Test
    fun recentReadCommands_keepIdsAndDoNotSayUntriaged() {
        val catalog = SourceGuard.read("cli/CliSettingsUserActions.kt")
        assertTrue(catalog.hasText("settings.profile.insight.fill"))
        assertTrue(catalog.hasText("settings.profile.reading.more"))
        assertTrue(catalog.hasText("settings.profile.insight.this_week"))
        val cliRoot = SourceGuard.listUnder("cli")
        cliRoot.forEach { file ->
            val code = file.readCode()
            assertFalse("${file.name} 不得再写未分流", code.hasText("未分流"))
        }
        val screen = SourceGuard.read("ui/screens/MyAiProfileScreen.kt")
        assertFalse(screen.hasCode("未分流"))
        assertTrue(screen.hasCode("liveLabel"))
    }
}
