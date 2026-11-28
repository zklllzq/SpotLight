package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.data.prefs.ModelSlot
import org.junit.Assert.assertNull
import org.junit.Test

class LlmDeleteDialogStateTest {

    @Test
    fun resolveLlmDeleteDialogState_ignoresRetiredMainLiteDeleteTarget() {
        val state = LlmSettingsUiState(deleteMainLiteTarget = ModelSlot.SUMMARY)

        assertNull(resolveLlmDeleteDialogState(state))
    }

    @Test
    fun resolveLlmDeleteDialogState_returnsNullWhenNothingRequested() {
        assertNull(resolveLlmDeleteDialogState(LlmSettingsUiState()))
    }
}
