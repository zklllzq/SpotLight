package com.xmankevin.lightspot.cli

import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.hasText
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CliInsightPeriodDirectSwitchTest {

    @Test
    fun periodCommands_keepIds_andSwitchWithoutOpeningMenu() {
        val path = SourceGuard.read("cli/CliUserPath.kt")
        val adapters = SourceGuard.read("cli/CliGestureAdapters.kt")
        val insight = SourceGuard.read("ui/screens/MyAiProfileInsightItems.kt")
        assertTrue(path.hasText("settings.profile.insight.this_week") || adapters.hasText("settings.profile.insight.this_week"))
        assertTrue(adapters.hasCode("selectInsightPeriod") || path.hasCode("selectInsightPeriod"))
        assertFalse(path.hasCode("UnifiedSelectableLargeTag"))
        assertTrue(insight.hasCode("trailingMenuCliId"))
        assertTrue(insight.hasText("settings.profile.insight.this_week"))
        assertTrue(insight.hasText("settings.profile.insight.last_90_days"))
        assertTrue(insight.hasText("settings.profile.insight.last_half_year"))
    }

    @Test
    fun periodCommand_closesOpenMenuAndTrailingFollows() {
        val vm = SourceGuard.read("ui/screens/MyAiProfileViewModel.kt")
        assertTrue(vm.hasCode("insightPeriodMenuExpanded"))
        assertTrue(vm.hasCode("selectInsightPeriod"))
        val insight = SourceGuard.read("ui/screens/MyAiProfileInsightItems.kt")
        assertTrue(insight.hasCode("trailingMenuExpanded"))
        assertTrue(insight.hasCode("trailingMenuLoading"))
        assertTrue(vm.hasCode("insightPeriodRefreshing"))
    }
}
