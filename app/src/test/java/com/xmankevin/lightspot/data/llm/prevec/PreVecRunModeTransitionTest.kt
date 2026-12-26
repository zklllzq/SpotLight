package com.xmankevin.lightspot.data.llm.prevec

import com.xmankevin.lightspot.data.llm.inference.InferenceThermalGovernor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * L1 门控三态转移纯函数单测：固化 2026-06-11 真机（OPD2515）验证过的时序语义。
 * 对应产品目标：
 * - 目标 2：前台可见且开关关 → PAUSED；开关开 → CONCESSION 低占用继续；
 * - 目标 3：后台或锁屏（亮屏锁屏/息屏均算）→ FULL 全速。
 */
class PreVecRunModeTransitionTest {

    // ── computePreVecUiInteractive ──

    @Test
    fun uiInteractive_processStartedWithoutActivity_notInteractive() {
        // ProcessLifecycle STARTED + 亮屏但 Activity 已停：1px overlay / OEM ON_START 误报，不得拆 Live Update。
        assertFalse(computePreVecUiInteractive(appForeground = true, screenInteractive = true, activityResumed = false))
    }

    @Test
    fun uiInteractive_oemKeyguardLag_activityResumedCompensates() {
        // 真机实测：ColorOS Keyguard 滞后导致 screenInteractive=false，Activity Resumed 补偿判可交互。
        assertTrue(computePreVecUiInteractive(appForeground = true, screenInteractive = false, activityResumed = true))
    }

    @Test
    fun uiInteractive_backgroundNeverInteractive() {
        assertFalse(computePreVecUiInteractive(appForeground = false, screenInteractive = true, activityResumed = false))
        assertFalse(computePreVecUiInteractive(appForeground = false, screenInteractive = false, activityResumed = false))
    }

    @Test
    fun uiInteractive_foregroundButScreenLockedAndNotResumed() {
        // 前台进程 + 锁屏（亮屏锁屏或息屏）且 Activity 未 Resume → 非交互（FULL 放行，目标 3）。
        assertFalse(computePreVecUiInteractive(appForeground = true, screenInteractive = false, activityResumed = false))
    }

    @Test
    fun uiInteractive_keepAliveOverlayMustNotCountAsUserVisible() {
        // 1px overlay 把 ProcessLifecycle 拉回 STARTED：亮屏未锁也不得算用户回应用。
        assertFalse(
            computePreVecUiInteractive(
                appForeground = true,
                screenInteractive = true,
                activityResumed = false,
                keepAliveOverlayShowing = true,
            ),
        )
        assertTrue(
            computePreVecUiInteractive(
                appForeground = true,
                screenInteractive = true,
                activityResumed = true,
                keepAliveOverlayShowing = true,
            ),
        )
    }

    // ── computePreVecRunMode ──

    @Test
    fun mode_interactiveSwitchOff_paused() {
        assertEquals(
            PreVecRunMode.PAUSED_INTERACTIVE,
            computePreVecRunMode(uiInteractive = true, foregroundConcessionAllowed = false),
        )
    }

    @Test
    fun mode_interactiveSwitchOn_concession() {
        assertEquals(
            PreVecRunMode.RUNNING_CONCESSION,
            computePreVecRunMode(uiInteractive = true, foregroundConcessionAllowed = true),
        )
    }

    @Test
    fun mode_nonInteractive_alwaysFull_regardlessOfSwitch() {
        assertEquals(
            PreVecRunMode.RUNNING_FULL,
            computePreVecRunMode(uiInteractive = false, foregroundConcessionAllowed = false),
        )
        assertEquals(
            PreVecRunMode.RUNNING_FULL,
            computePreVecRunMode(uiInteractive = false, foregroundConcessionAllowed = true),
        )
    }

    // ── resolvePreVecModeTransition（编排事件） ──

    @Test
    fun transition_sameMode_noEvent() {
        PreVecRunMode.entries.forEach { mode ->
            assertEquals(PreVecModeTransitionEvent.NONE, resolvePreVecModeTransition(prev = mode, now = mode))
        }
    }

    @Test
    fun transition_fullToPaused_onForegroundReturn() {
        // 真机场景 3：跑动中回前台 → 立即 ENTER_PAUSED（stopEncode + 车道 Paused）。
        assertEquals(
            PreVecModeTransitionEvent.ENTER_PAUSED,
            resolvePreVecModeTransition(prev = PreVecRunMode.RUNNING_FULL, now = PreVecRunMode.PAUSED_INTERACTIVE),
        )
    }

    @Test
    fun transition_pausedToFull_onBackgroundOrScreenOff() {
        // 真机场景 2：按 HOME 退后台 / 前台息屏锁屏 → ENTER_FULL（恢复车道 + 全速）。
        assertEquals(
            PreVecModeTransitionEvent.ENTER_FULL,
            resolvePreVecModeTransition(prev = PreVecRunMode.PAUSED_INTERACTIVE, now = PreVecRunMode.RUNNING_FULL),
        )
    }

    @Test
    fun transition_pausedToConcession_onSwitchEnabled() {
        // 真机场景 4：前台打开开关 → ENTER_CONCESSION（不取消进行中的批，唤醒主循环）。
        assertEquals(
            PreVecModeTransitionEvent.ENTER_CONCESSION,
            resolvePreVecModeTransition(prev = PreVecRunMode.PAUSED_INTERACTIVE, now = PreVecRunMode.RUNNING_CONCESSION),
        )
    }

    @Test
    fun transition_fullToConcession_onUnlockReturnWithSwitchOn() {
        // 真机实测：息屏 FULL → 解锁回前台（开关开）→ ENTER_CONCESSION，保活服务须随之退出。
        assertEquals(
            PreVecModeTransitionEvent.ENTER_CONCESSION,
            resolvePreVecModeTransition(prev = PreVecRunMode.RUNNING_FULL, now = PreVecRunMode.RUNNING_CONCESSION),
        )
    }

    @Test
    fun transition_concessionToFull_onScreenOffOrBackground() {
        assertEquals(
            PreVecModeTransitionEvent.ENTER_FULL,
            resolvePreVecModeTransition(prev = PreVecRunMode.RUNNING_CONCESSION, now = PreVecRunMode.RUNNING_FULL),
        )
    }

    @Test
    fun executionProfile_runningFullAlwaysUsesFullRegardlessOfScreen() {
        assertEquals(
            PreVecExecutionProfile.FULL,
            resolvePreVecExecutionProfile(
                mode = PreVecRunMode.RUNNING_FULL,
                screenInteractive = true,
            ),
        )
        assertEquals(
            PreVecExecutionProfile.FULL,
            resolvePreVecExecutionProfile(
                mode = PreVecRunMode.RUNNING_FULL,
                screenInteractive = false,
            ),
        )
        assertEquals(
            PreVecExecutionProfile.CONCESSION,
            resolvePreVecExecutionProfile(
                mode = PreVecRunMode.RUNNING_CONCESSION,
                screenInteractive = false,
            ),
        )
    }

    @Test
    fun executionProfile_hexagonSkipsConcessionHostProfile() {
        assertEquals(
            PreVecExecutionProfile.FULL,
            resolvePreVecExecutionProfile(
                mode = PreVecRunMode.RUNNING_CONCESSION,
                embeddingOnHexagon = true,
            ),
        )
        assertTrue(embeddingUsesHexagonHostProfile("mnn_hexagon", "cpu"))
        assertFalse(embeddingUsesHexagonHostProfile("mnn_opencl", EmbeddingBackendPlan.BACKEND_HEXAGON))
        assertTrue(embeddingUsesHexagonHostProfile("", EmbeddingBackendPlan.BACKEND_HEXAGON))
        assertFalse(embeddingUsesHexagonHostProfile("", EmbeddingBackendPlan.BACKEND_CPU))
    }

    @Test
    fun hexagonCooldown_usesFullBaseAndForegroundThermalMultiplier() {
        val base = PreVecTimeouts.cooldownBaseMs(PreVecRunMode.RUNNING_CONCESSION, embeddingOnHexagon = true)
        assertEquals(PreVecTimeouts.COOLDOWN_FULL_MS, base)
        val hotMs = (base * InferenceThermalGovernor.multiplierFor(
            InferenceThermalGovernor.Tier.HOT,
            backgroundTask = false,
        )).toLong()
        assertEquals(3_000L, hotMs)
        val cpuBase = PreVecTimeouts.cooldownBaseMs(PreVecRunMode.RUNNING_CONCESSION, embeddingOnHexagon = false)
        val cpuHotMs = (cpuBase * InferenceThermalGovernor.multiplierFor(
            InferenceThermalGovernor.Tier.HOT,
            backgroundTask = true,
        )).toLong()
        assertEquals(25_000L, cpuHotMs)
        assertTrue(
            "未加载且计划第一档是 Hexagon 时，冷却须按 Hexagon 主机档，不得按后台 CPU 乘 5",
            embeddingUsesHexagonHostProfile("", EmbeddingBackendPlan.BACKEND_HEXAGON),
        )
        val unloadedHexagonBase = PreVecTimeouts.cooldownBaseMs(
            PreVecRunMode.RUNNING_CONCESSION,
            embeddingOnHexagon = embeddingUsesHexagonHostProfile("", EmbeddingBackendPlan.BACKEND_HEXAGON),
        )
        val unloadedHexagonHotMs = (
            unloadedHexagonBase * InferenceThermalGovernor.multiplierFor(
                InferenceThermalGovernor.Tier.HOT,
                backgroundTask = false,
            )
            ).toLong()
        assertEquals(3_000L, unloadedHexagonHotMs)
    }

    @Test
    fun batchLimit_runningFullAlwaysUsesFullBatch() {
        assertEquals(
            PreVecTimeouts.BATCH_LIMIT_FULL,
            resolvePreVecBatchLimit(
                mode = PreVecRunMode.RUNNING_FULL,
                screenInteractive = true,
                uiPerformanceProtected = false,
            ),
        )
        assertEquals(
            PreVecTimeouts.BATCH_LIMIT_FULL,
            resolvePreVecBatchLimit(
                mode = PreVecRunMode.RUNNING_FULL,
                screenInteractive = false,
                uiPerformanceProtected = false,
            ),
        )
    }

    // ── 信号组合 → 模式（端到端纯函数链，覆盖产品目标 2/3 的全部场景矩阵） ──

    private fun modeFor(
        appForeground: Boolean,
        screenInteractive: Boolean,
        activityResumed: Boolean,
        concessionAllowed: Boolean,
    ): PreVecRunMode = computePreVecRunMode(
        uiInteractive = computePreVecUiInteractive(appForeground, screenInteractive, activityResumed),
        foregroundConcessionAllowed = concessionAllowed,
    )

    @Test
    fun matrix_coldStartForegroundVisible_paused() {
        // 目标 2：冷启动进入前台（任何来源场景）→ 必须暂停。
        assertEquals(
            PreVecRunMode.PAUSED_INTERACTIVE,
            modeFor(appForeground = true, screenInteractive = true, activityResumed = true, concessionAllowed = false),
        )
    }

    @Test
    fun matrix_screenOffWhileForeground_full() {
        // 目标 3：应用在前台但系统息屏/锁屏 → 必须执行。
        assertEquals(
            PreVecRunMode.RUNNING_FULL,
            modeFor(appForeground = true, screenInteractive = false, activityResumed = false, concessionAllowed = false),
        )
    }

    @Test
    fun matrix_backgroundScreenOnLocked_full() {
        // 目标 3：后台 + 亮屏锁屏 → 必须执行。
        assertEquals(
            PreVecRunMode.RUNNING_FULL,
            modeFor(appForeground = false, screenInteractive = false, activityResumed = false, concessionAllowed = true),
        )
    }

    @Test
    fun matrix_overlayStartedProcessStaysFull() {
        assertEquals(
            PreVecRunMode.RUNNING_FULL,
            computePreVecRunMode(
                uiInteractive = computePreVecUiInteractive(
                    appForeground = true,
                    screenInteractive = true,
                    activityResumed = false,
                    keepAliveOverlayShowing = true,
                ),
                foregroundConcessionAllowed = false,
            ),
        )
    }

    @Test
    fun matrix_foregroundVisibleSwitchOn_concession() {
        // 目标 2 开关语义：前台可见 + 开关开 → 低占用继续而非暂停。
        assertEquals(
            PreVecRunMode.RUNNING_CONCESSION,
            modeFor(appForeground = true, screenInteractive = true, activityResumed = true, concessionAllowed = true),
        )
    }
}
