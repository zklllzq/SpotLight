package com.xmankevin.lightspot.data.llm.translate

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TranslationCoordinatorGuardTest {

    @Test
    fun coordinator_hasNoAppContainerOrUiImport() {
        val text = readMain("data/llm/translate/TranslationCoordinator.kt")
        assertTrue(text.hasCode("class TranslationCoordinator("))
        assertFalse(text.hasCode("AppContainer"))
        assertFalse(text.hasCode("import com.xmankevin.lightspot.ui."))
        assertFalse(text.hasCode("HomeUiState"))
    }

    private fun readMain(relative: String): String = SourceGuard.read(relative)

}
