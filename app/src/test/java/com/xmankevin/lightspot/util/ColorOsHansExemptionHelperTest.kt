package com.xmankevin.lightspot.util

import com.xmankevin.lightspot.test.guard.hasText
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

import com.xmankevin.lightspot.util.platform.ColorOsHansExemptionHelper
class ColorOsHansExemptionHelperTest {

    @Test
    fun helper_usesPublicSettingsSearch_notOemLockedPages() {
        val src = readMain("util/platform/ColorOsHansExemptionHelper.kt")
        assertTrue(src.hasText("com.android.settings.action.SETTINGS_SEARCH"))
        assertTrue(src.hasCode("ACTION_APP_SEARCH_SETTINGS"))
        assertTrue(src.hasCode("ACTION_APPLICATION_DETAILS_SETTINGS"))
        assertTrue(src.hasCode("\"自启动\""))
        assertTrue(src.hasCode("\"关联启动\""))
        assertTrue(src.hasCode("ClipboardManager"))
        assertTrue(src.hasCode("setPrimaryClip"))
        assertTrue(!src.hasCode("StartupAppListActivity"))
        assertTrue(!src.hasCode("AssociateStartActivity"))
        assertTrue(!src.hasCode("PowerConsumptionActivity"))
        assertTrue(!src.hasCode("OPLUS_COMPONENT_SAFE"))
        assertTrue(!src.hasCode("MediaSession"))
        assertTrue(!src.hasCode("mediaPlayback"))
    }

    @Test
    fun permissionPage_addsColorOsStartupRow_withoutSilentMedia() {
        val src = readMain("ui/screens/PermissionCheckScreen.kt")
        assertTrue(src.hasCode("ColorOsHansExemptionHelper"))
        assertTrue(src.hasText("ColorOS 应用启动"))
        assertTrue(src.hasText("设置搜索"))
        assertTrue(src.hasText("搜索自启动"))
        assertTrue(src.hasText("耗电管理"))
        assertTrue(src.hasCode("FlowRow"))
        assertTrue(src.hasCode("UnifiedCapsuleButton"))
        assertTrue(!src.hasCode("Arrangement.SpaceBetween"))
        assertTrue(!src.hasCode("MediaSession"))
    }

    private fun readMain(relative: String): String = SourceGuard.read(relative)

}
