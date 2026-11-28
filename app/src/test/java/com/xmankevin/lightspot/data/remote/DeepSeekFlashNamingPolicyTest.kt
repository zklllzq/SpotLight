package com.xmankevin.lightspot.data.remote

import org.junit.Assert.assertEquals
import org.junit.Test

class DeepSeekFlashNamingPolicyTest {
    @Test
    fun legacyFlashId_isCalledAsDeepSeekFlash() {
        assertEquals(DeepSeekModel.V4_FLASH, DeepSeekModel.canonicalModelId(DeepSeekModel.LEGACY_V4_FLASH_ID))
        assertEquals("deepseek-flash", DeepSeekModel.V4_FLASH)
    }

    @Test
    fun newDisplayName_isV41Flash() {
        assertEquals(
            "DeepSeek V4.1 Flash",
            DeepSeekModel.displayNameForModelId(DeepSeekModel.LEGACY_V4_FLASH_ID),
        )
    }

    @Test
    fun historicalPipelineLabel_keepsStoredName() {
        assertEquals(
            "DeepSeek V4 Flash",
            DeepSeekModel.historicalPipelineLabel("DeepSeek V4 Flash"),
        )
        assertEquals(
            "DeepSeek V4 Flash",
            CloudPipelineLabel.resolveForTaskListDisplay(
                pipelineDescription = "DeepSeek V4 Flash",
                modelPipeline = null,
                backend = null,
            ),
        )
    }

    @Test
    fun proId_unchanged() {
        assertEquals("deepseek-v4-pro", DeepSeekModel.V4_PRO)
    }
}
