package com.xmankevin.lightspot.util

import android.util.Log
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowLog

import com.xmankevin.lightspot.util.perf.NavigationPerfBooster
import com.xmankevin.lightspot.util.power.PowerThermalTelemetry
/**
 * §3 NavigationPerfBooster 超时 End 单测。
 *
 * 注：超时自动 End 行为依赖 [org.robolectric.shadows.ShadowLooper.idleMainLooper] 推进时间，
 * 但 idleMainLooper 会触发 media3 MediaController service binding 副作用 NPE（与本 change 无关），
 * 故超时行为靠真机遥测验证（sustainedBoost 475ms 回落）。本单测覆盖同步 emit 路径。
 */
@RunWith(RobolectricTestRunner::class)
class NavigationPerfBoosterTimeoutTest {

    @Before
    fun setUp() {
        PowerThermalTelemetry.init(ApplicationProvider.getApplicationContext())
        PowerThermalTelemetry.resetForTest()
        ShadowLog.reset()
    }

    private fun powerLogs() = ShadowLog.getLogsForTag(PowerThermalTelemetry.TAG)
        .filter { it.type == Log.INFO }

    @Test
    fun nonArticleStart_emitsSustainedBoostTrueImmediately() {
        NavigationPerfBooster.onNavigationStart(boostDurationMs = 1200, articleContentTransition = false)
        assertTrue(powerLogs().any { it.msg.contains("sustainedBoost=true") })
    }

    @Test
    fun articleStart_emitsSustainedBoostTrueImmediately() {
        NavigationPerfBooster.onNavigationStart(boostDurationMs = 2000, articleContentTransition = true)
        assertTrue(powerLogs().any { it.msg.contains("sustainedBoost=true") })
    }

    @Test
    fun onNavigationEnd_emitsSustainedBoostFalse() {
        NavigationPerfBooster.onNavigationStart(boostDurationMs = 1200, articleContentTransition = false)
        ShadowLog.reset()
        NavigationPerfBooster.onNavigationEnd()
        assertTrue(powerLogs().any { it.msg.contains("sustainedBoost=false") })
    }

    @Test
    fun explicitEnd_afterStart_emitsBothTrueThenFalse() {
        NavigationPerfBooster.onNavigationStart(boostDurationMs = 1200, articleContentTransition = false)
        val trueEmitted = powerLogs().any { it.msg.contains("sustainedBoost=true") }
        NavigationPerfBooster.onNavigationEnd()
        val falseEmitted = powerLogs().any { it.msg.contains("sustainedBoost=false") }
        assertTrue("start should emit true", trueEmitted)
        assertTrue("end should emit false", falseEmitted)
    }
}
