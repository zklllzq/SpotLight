package com.xmankevin.lightspot.test.guard

import org.junit.Assert.assertTrue
import org.junit.Test

/** 14903 端侧必须真拆 `on_device_llm_runtime` 并逐键迁移，禁止只复用 applyEngineOwnedMigrations。 */
class OnDeviceLlmRuntimeSplitGuardTest {

    @Test
    fun settingsAndRuntimeAreSeparateDatastoresWithKeyCopy() {
        val settings = SourceGuard.read("data/prefs/OnDeviceLlmDataStore.kt")
        val runtime = SourceGuard.read("data/prefs/OnDeviceLlmRuntimeStateStore.kt")
        val step = SourceGuard.read("core/migration/LightSpotV14903Migration.kt")
        assertTrue(runtime.hasCode("name = \"on_device_llm_runtime\""))
        assertTrue(runtime.hasCode("fun isRuntimeKeyName"))
        assertTrue(runtime.hasCode("fun importRuntimeKeysFrom"))
        assertTrue(settings.hasCode("splitRuntimeIfNeededUnlocked"))
        assertTrue(settings.hasCode("runtimeState.importRuntimeKeysFrom"))
        assertTrue(step.hasText("on_device_llm_runtime"))
        assertTrue(step.hasCode("ON_DEVICE_SPLIT_STEP_ID"))
    }
}
