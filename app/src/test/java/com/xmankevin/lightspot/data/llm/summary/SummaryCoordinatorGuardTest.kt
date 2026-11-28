package com.xmankevin.lightspot.data.llm.summary

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SummaryCoordinatorGuardTest {

    @Test
    fun coordinator_hasNoAppContainerOrUiImport() {
        val text = readMain("data/llm/summary/SummaryCoordinator.kt")
        assertTrue(text.hasCode("class SummaryCoordinator("))
        assertTrue("SummaryCoordinator 须自持 SummaryState（Home 只订阅 state）", text.hasCode("val state: StateFlow<SummaryState>"))
        assertFalse("禁止再从外部注入 MutableStateFlow<SummaryState>", text.hasCode("_summary: MutableStateFlow<SummaryState>"))
        assertFalse(text.hasCode("AppContainer"))
        assertFalse(text.hasCode("import com.xmankevin.lightspot.ui."))
        assertFalse(text.hasCode("HomeUiState"))
    }

    private fun readMain(relative: String): String = SourceGuard.read(relative)

}
