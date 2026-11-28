package com.xmankevin.lightspot.ui.screens

import org.junit.Assert.assertFalse
import org.junit.Test

class InferenceTaskListScrollPolicyTest {

    @Test
    fun overlayFreeze_keepsListMounted() {
        assertFalse(
            shouldUnmountInferenceTaskList(
                isPaneActive = false,
                settingsChildOverlayActive = true,
                globalPanelCoversList = false,
            ),
        )
        assertFalse(
            shouldUnmountInferenceTaskList(
                isPaneActive = true,
                settingsChildOverlayActive = true,
                globalPanelCoversList = false,
            ),
        )
    }

    @Test
    fun inactivePaneWithoutOverlay_keepsListMounted() {
        assertFalse(
            shouldUnmountInferenceTaskList(
                isPaneActive = false,
                settingsChildOverlayActive = false,
                globalPanelCoversList = false,
            ),
        )
    }

    @Test
    fun globalPanelCover_keepsListMounted() {
        assertFalse(
            shouldUnmountInferenceTaskList(
                isPaneActive = true,
                settingsChildOverlayActive = false,
                globalPanelCoversList = true,
            ),
        )
        assertFalse(
            shouldUnmountInferenceTaskList(
                isPaneActive = false,
                settingsChildOverlayActive = true,
                globalPanelCoversList = true,
            ),
        )
    }
}
