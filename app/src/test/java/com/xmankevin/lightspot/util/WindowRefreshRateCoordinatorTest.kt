package com.xmankevin.lightspot.util

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.util.perf.NavigationPerfBooster
import com.xmankevin.lightspot.util.perf.WindowRefreshRateCoordinator
/**
 * 窗口刷新率：启动即钉屏幕最高档；分割线拖动 acquireHigh 为幂等。
 */
class WindowRefreshRateCoordinatorTest {

    @Test
    fun shouldPinHighRefresh_onlyWhenHoldCountPositive() {
        assertFalse(WindowRefreshRateCoordinator.shouldPinHighRefresh(0))
        assertFalse(WindowRefreshRateCoordinator.shouldPinHighRefresh(-1))
        assertTrue(WindowRefreshRateCoordinator.shouldPinHighRefresh(1))
        assertTrue(WindowRefreshRateCoordinator.shouldPinHighRefresh(2))
    }

    @Test
    fun mainActivity_pinsHighRefreshViaCoordinatorOnCreate() {
        val src = readMain("MainActivity.kt")
        assertFalse(src.hasCode("setPreferredFrameRate120"))
        assertTrue(src.hasCode("WindowRefreshRateCoordinator.attach("))
        val coordinator = readMain("util/perf/WindowRefreshRateCoordinator.kt")
        assertTrue(coordinator.hasCode("fun attach("))
        assertTrue(coordinator.hasCode("applyHigh()"))
        assertFalse(
            "禁止默认 setFrameRate(0) 把竖屏从 120 卸掉",
            coordinator.hasCode("setFrameRate(window, display, 0f"),
        )
    }

    @Test
    fun articleNavigation_doesNotAcquireHighRefresh() {
        val booster = readMain("util/perf/NavigationPerfBooster.kt")
        assertFalse(booster.hasCode("WindowRefreshRateCoordinator"))
        assertFalse(booster.hasCode("acquireHigh"))
        val coordinator = SourceGuard.readRaw("util/perf/WindowRefreshRateCoordinator.kt")
        assertTrue(coordinator.contains("资讯进出场不另拉高刷"))
    }

    @Test
    fun paneDividerDrag_acquiresAndReleasesHighRefresh() {
        val layers = readMain("ui/LightSpotHomeTabPagerLayers.kt")
        assertTrue(layers.hasCode("WindowRefreshRateCoordinator.acquireHigh()"))
        assertTrue(layers.hasCode("WindowRefreshRateCoordinator.releaseHigh()"))
        assertTrue(layers.hasCode("if (dragging)"))
    }

    private fun readMain(relative: String): String = SourceGuard.readFamily(relative)

}
