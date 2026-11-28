package com.xmankevin.lightspot.data.prefs

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class DebugAiCapabilityResetPolicyTest {

    @Test
    fun debugFirstLaunchTo14715Resets() {
        assertTrue(DebugAiCapabilityResetPolicy.shouldReset(true, 14715, alreadyMigrated = false))
    }

    @Test
    fun alreadyMigratedDoesNotReset() {
        assertFalse(DebugAiCapabilityResetPolicy.shouldReset(true, 14715, alreadyMigrated = true))
    }

    @Test
    fun releaseNeverResets() {
        assertFalse(DebugAiCapabilityResetPolicy.shouldReset(false, 14715, alreadyMigrated = false))
    }

    @Test
    fun targetIsDisabledAndUpgradeManagerUsesLifecycle() {
        assertEquals(ModelChoice.DISABLED, DebugAiCapabilityResetPolicy.targetChoice())
        val src = locate("LightSpotMigrationFactory.kt")
        assertTrue(src.hasCode("DebugAiCapabilityResetPolicy"))
        assertTrue(src.hasCode("setModelChoiceForCapability"))
        assertFalse(src.hasCode("userStopRequested"))
    }

    private fun locate(name: String): String = listOf(
        SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/core/migration/$name"),
        File("../app/src/main/java/com/xmankevin/lightspot/core/migration/$name"),
    ).firstOrNull { it.isFile }?.readCode() ?: error("找不到 $name")
}
