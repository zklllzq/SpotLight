package com.xmankevin.lightspot.util

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

import com.xmankevin.lightspot.util.platform.LiveUpdatePermissionHelper
/**
 * v14810 bug4：Live Update（实时活动/promoted）权限双轨——
 * 状态以系统真实可提升能力（canPostPromotedNotifications）为准，而非运行时权限位；
 * 弹窗回调必须触发刷新；未授权引导先直达 OEM 流体云设置、失败回落应用通知设置。
 */
@RunWith(RobolectricTestRunner::class)
class LiveUpdatePermissionHelperTest {

    @Test
    fun `promoted granted follows canPost not permission bit`() {
        // ColorOS：弹窗授了权限位但 OEM 流体云开关未开 → 仍应显示未授权
        assertFalse(LiveUpdatePermissionHelper.resolvePromotedGranted(canPost = false, permGranted = true))
        // 系统确认可提升 → 已授权
        assertTrue(LiveUpdatePermissionHelper.resolvePromotedGranted(canPost = true, permGranted = false))
        assertTrue(LiveUpdatePermissionHelper.resolvePromotedGranted(canPost = true, permGranted = true))
        assertFalse(LiveUpdatePermissionHelper.resolvePromotedGranted(canPost = false, permGranted = false))
    }

    @Test
    fun `main activity permission launcher callback triggers refresh`() {
        val src = SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/MainActivity.kt")
            .takeIf { it.isFile }
            ?: SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/MainActivity.kt")
        val text = src.readCode()
        val launcherBlock = text.substringAfter("notificationPermissionLauncher")
        assertTrue(
            "权限弹窗回调必须调用 notifyPermissionRequestFinished 触发状态刷新",
            launcherBlock.substringBefore("override fun onCreate").hasCode("notifyPermissionRequestFinished"),
        )
    }

    @Test
    fun `permission check screen live update row uses oem deep link first`() {
        val src = SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/screens/PermissionCheckScreen.kt")
            .takeIf { it.isFile }
            ?: SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/screens/PermissionCheckScreen.kt")
        val text = src.readCode()
        assertTrue(
            "Live Update 行未授权时须先尝试 OEM 流体云直达（openPromotedNotificationSettings）",
            text.hasCode("openPromotedNotificationSettings"),
        )
    }

    @Test
    fun `promoted settings intents end with app notification settings fallback`() {
        val intents = LiveUpdatePermissionHelper.buildPromotedSettingsIntents("com.xmankevin.lightspot.debug")
        assertTrue(intents.isNotEmpty())
        assertEquals(
            android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS,
            intents.last().action,
        )
    }
}
