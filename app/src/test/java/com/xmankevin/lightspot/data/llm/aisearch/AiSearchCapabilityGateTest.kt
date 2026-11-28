package com.xmankevin.lightspot.data.llm.aisearch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiSearchCapabilityGateTest {

    @Test
    fun embedding_requires_embed_only() {
        assertTrue(canSelectOnDeviceAiSearch(AiSearchSetting.EMBEDDING, embedDeployed = true, mainDeployed = false).allowed)
        val blocked = canSelectOnDeviceAiSearch(AiSearchSetting.EMBEDDING, embedDeployed = false, mainDeployed = true)
        assertFalse(blocked.allowed)
        assertEquals("需要导入 Embedding 模型", blocked.toast)
    }

    @Test
    fun embedding_plus_main_requires_both() {
        assertTrue(
            canSelectOnDeviceAiSearch(
                AiSearchSetting.EMBEDDING_PLUS_MAIN,
                embedDeployed = true,
                mainDeployed = true,
            ).allowed,
        )
        assertFalse(
            canSelectOnDeviceAiSearch(
                AiSearchSetting.EMBEDDING_PLUS_MAIN,
                embedDeployed = true,
                mainDeployed = false,
            ).allowed,
        )
    }

    @Test
    fun undeploy_forces_cloud() {
        assertTrue(
            downgradeOnDeviceAfterUndeploy(
                currentOnDevice = true,
                variant = AiSearchSetting.EMBEDDING,
                embedDeployed = false,
                mainDeployed = true,
            ),
        )
        assertFalse(
            downgradeOnDeviceAfterUndeploy(
                currentOnDevice = true,
                variant = AiSearchSetting.EMBEDDING,
                embedDeployed = true,
                mainDeployed = false,
            ),
        )
    }
}
