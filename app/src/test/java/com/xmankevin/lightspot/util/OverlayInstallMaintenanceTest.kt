package com.xmankevin.lightspot.util

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

import com.xmankevin.lightspot.util.platform.OverlayInstallMaintenance
/**
 * A4 覆盖安装标记的幂等性：
 * - 未写标记时消费返回 false。
 * - 写标记后首次消费返回 true，并清除标记。
 * - 同一标记不会被消费两次（避免重复强制裁剪逻辑被误判已触发）。
 */
@RunWith(RobolectricTestRunner::class)
class OverlayInstallMaintenanceTest {

    private fun ctx(): Context = ApplicationProvider.getApplicationContext()

    @Test
    fun `consume returns false when no flag set`() {
        assertFalse(OverlayInstallMaintenance.consumePendingForcedPrune(ctx()))
    }

    @Test
    fun `mark then consume returns true once and clears flag`() {
        val c = ctx()
        OverlayInstallMaintenance.markPackageReplaced(c)

        assertTrue("首次消费应返回 true", OverlayInstallMaintenance.consumePendingForcedPrune(c))
        assertFalse("标记应已清除，二次消费返回 false", OverlayInstallMaintenance.consumePendingForcedPrune(c))
    }

    @Test
    fun `repeated mark stays a single pending flag`() {
        val c = ctx()
        OverlayInstallMaintenance.markPackageReplaced(c)
        OverlayInstallMaintenance.markPackageReplaced(c)

        assertTrue(OverlayInstallMaintenance.consumePendingForcedPrune(c))
        assertFalse(OverlayInstallMaintenance.consumePendingForcedPrune(c))
    }
}
