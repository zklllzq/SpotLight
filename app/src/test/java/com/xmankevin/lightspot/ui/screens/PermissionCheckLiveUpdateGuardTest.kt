package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.test.guard.hasText
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PermissionCheckLiveUpdateGuardTest {

    @Test
    fun permissionPage_guidesLiveUpdate_withoutAutoRequest() {
        val page = locate("ui/screens/PermissionCheckScreen.kt")
        assertTrue(page.hasText("Live Update"))
        assertTrue(page.hasCode("LiveUpdatePermissionHelper"))
        assertTrue(page.hasText("前往设置"))
        assertFalse(page.hasCode("RequestMultiplePermissions"))
        assertFalse(page.hasCode("permissionLauncher.launch"))
        val helper = locate("util/platform/LiveUpdatePermissionHelper.kt")
        assertTrue(helper.hasCode("POST_PROMOTED_NOTIFICATIONS"))
        assertTrue(helper.hasCode("canPostPromotedNotifications"))
        assertTrue(helper.hasCode("POST_NOTIFICATIONS"))
        assertTrue(helper.hasCode("takeStartupPromptSlot"))
        val main = locate("MainActivity.kt")
        assertTrue(main.hasCode("RequestMultiplePermissions"))
        assertTrue(main.hasCode("runtimePermissionsToRequest"))
        assertTrue(main.hasCode("takeStartupPromptSlot"))
        assertTrue(main.hasCode("maybeRequestStartupNotificationPermissions"))
    }

    private fun locate(relative: String): String {
        val candidates = listOf(
            SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/$relative"),
            SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/$relative"),
        )
        return candidates.firstOrNull { it.isFile }?.readCode()
            ?: error("找不到 $relative")
    }
}
