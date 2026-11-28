package com.xmankevin.lightspot.ui.adaptive

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class AdaptivePaneWidthStoreTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("adaptive_layout_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    private fun createSyncStore(): AdaptivePaneWidthStore {
        return AdaptivePaneWidthStore(
            context = context,
            scope = CoroutineScope(Dispatchers.Unconfined),
            saveDelayMs = 0L
        )
    }

    /**
     * persistWidth 的 overshoot 回弹动画需 [androidx.compose.runtime.MonotonicFrameClock]。
     * 提供带 [BroadcastFrameClock] 的 Unconfined scope：不发帧时 animateTo 仅挂起等待（不抛异常、不泄漏），
     * 调用方断言完同步设定的 widthDp 后 cancel 即可清理。
     */
    private fun newFrameClockScope(): CoroutineScope =
        CoroutineScope(Dispatchers.Unconfined + BroadcastFrameClock())

    @Test
    fun readWidthDp_returnsDefaultWhenUnset() {
        val store = createSyncStore()
        assertEquals(380f, store.readWidthDp(380f))
    }

    @Test
    fun saveWidthDp_persistsAcrossStoreInstances() {
        val store = createSyncStore()
        store.saveWidthDp(342f)
        val reloaded = createSyncStore()
        assertEquals(342f, reloaded.readWidthDp(380f))
    }

    @Test
    fun holder_addWidthDelta_accumulatesDragOffsetAndMergesOnPersist() = runTest {
        val store = createSyncStore()
        val holder = AdaptivePaneWidthHolder(store, 420.dp)
        holder.updateMaxPaneWidth(600.dp)

        holder.addWidthDelta(20.dp)
        assertEquals(420.dp, holder.widthDp)
        assertEquals(20.dp, holder.dragOffsetDp)

        holder.addWidthDelta(15.dp)
        assertEquals(420.dp, holder.widthDp)
        assertEquals(35.dp, holder.dragOffsetDp)

        holder.persistWidth(this)
        runCurrent()
        assertEquals(455.dp, holder.widthDp)
        assertEquals(0.dp, holder.dragOffsetDp)
        assertEquals(455f, store.readWidthDp(420f))
    }

    @Test
    fun holder_addWidthDelta_clampsTotalWidthDuringDragging() {
        // persistWidth 在 overshoot≠0 时会 launch 一个 Animatable.animateTo 回弹 dragOffset，
        // 该动画需 MonotonicFrameClock；裸 Dispatchers.Unconfined 缺帧时钟会抛异常并泄漏到下个 runTest。
        // 生产中 scope 来自 Compose（含帧时钟），此处用 BroadcastFrameClock 还原该上下文，仅断言同步设定的 widthDp。
        val scope = newFrameClockScope()
        val store = createSyncStore()
        val holder = AdaptivePaneWidthHolder(store, 420.dp)
        holder.updateMaxPaneWidth(600.dp)

        holder.addWidthDelta(180.dp)
        holder.persistWidth(scope)
        assertEquals(600.dp, holder.widthDp)

        holder.addWidthDelta(-210.dp)
        holder.persistWidth(scope)
        assertEquals(AdaptiveLayoutTokens.AdaptiveListPaneMinWidth, holder.widthDp)
        scope.cancel()
    }

    @Test
    fun dragEndPattern_inMemoryChangeWithoutSave_doesNotPersist() {
        val store = createSyncStore()
        store.saveWidthDp(400f)
        // 模拟拖拽过程：仅内存变更，不调用 saveWidthDp
        assertEquals(400f, store.readWidthDp(380f))
        assertEquals(400f, createSyncStore().readWidthDp(380f))
        // drag-end 后持久化
        store.saveWidthDp(320f)
        assertEquals(320f, createSyncStore().readWidthDp(380f))
    }

    @Test
    fun saveWidthDp_withDebounce_onlySavesLastValueAfterSilence() = runTest {
        // 创建带有 500ms 真实/虚拟时间延迟的 store
        val store = AdaptivePaneWidthStore(
            context = context,
            scope = this, // 传入 runTest 的 TestScope
            saveDelayMs = 500L
        )

        // 连续快速调用 saveWidthDp
        store.saveWidthDp(300f)
        advanceTimeBy(200) // 推进 200ms
        // 验证尚未持久化（在 200ms 时）
        val check1 = createSyncStore()
        assertEquals(-1f, check1.readWidthDp(-1f))

        store.saveWidthDp(310f)
        advanceTimeBy(200) // 再推进 200ms
        // 再次验证尚未持久化（因为被 310f 覆盖，计时重置，总时间从 310f 起过了 200ms）
        val check2 = createSyncStore()
        assertEquals(-1f, check2.readWidthDp(-1f))

        store.saveWidthDp(320f)
        advanceTimeBy(499) // 差 1ms 到 500ms
        val check3 = createSyncStore()
        assertEquals(-1f, check3.readWidthDp(-1f))

        advanceTimeBy(1) // 满 500ms
        runCurrent()
        // 此时应该持久化，且值为最后的 320f
        val check4 = createSyncStore()
        assertEquals(320f, check4.readWidthDp(-1f))
    }

    @Test
    fun holder_updateMaxPaneWidth_withExtremeNarrowScreen_preventsEmptyRangeCoerceCrash() {
        val store = createSyncStore()
        val holder = AdaptivePaneWidthHolder(store, 420.dp)

        // 旋转首帧等场景：maxPaneWidth 可能暂时小于 minWidth（375 < 390）。
        // 实现会忽略该帧约束，避免 widthDp 闪到极小值后再跳回记忆值；不应崩溃。
        holder.updateMaxPaneWidth(375.dp)
        assertEquals(420.dp, holder.widthDp)

        // 合法 max 到达后仍正常裁剪
        holder.updateMaxPaneWidth(400.dp)
        assertEquals(400.dp, holder.widthDp)
    }

    @Test
    fun holder_whenMaxBelowMin_coerceInUsesMaxAsSafeBoundsWithoutCrash() {
        val store = createSyncStore()
        // 同上：persistWidth 的回弹动画需帧时钟，裸 Unconfined 会抛异常泄漏；用含 BroadcastFrameClock 的 scope。
        val scope = newFrameClockScope()
        // 初始宽度即小于 minWidth 时，maxPaneWidth 与 widthDp 同为 375，safeMin 应回落到 max 而非崩溃
        val holder = AdaptivePaneWidthHolder(store, 375.dp)

        holder.addWidthDelta(50.dp)
        holder.persistWidth(scope)
        assertEquals(375.dp, holder.widthDp)

        holder.addWidthDelta(-50.dp)
        holder.persistWidth(scope)
        assertEquals(375.dp, holder.widthDp)
        scope.cancel()
    }

    @Test
    fun saveAndReadWidthDp_withDifferentCategories_storesIndependently() {
        val store = createSyncStore()
        
        // 1. 默认分类
        store.saveWidthDp(AdaptivePaneLayoutCategory.DEFAULT, 380f)
        // 2. 平板横屏分类
        store.saveWidthDp(AdaptivePaneLayoutCategory.TABLET_LANDSCAPE, 340f)
        // 3. 折叠屏展开分类
        store.saveWidthDp(AdaptivePaneLayoutCategory.FOLDABLE_EXPANDED, 440f)
        
        val reloaded = createSyncStore()
        assertEquals(380f, reloaded.readWidthDp(AdaptivePaneLayoutCategory.DEFAULT, 400f))
        assertEquals(340f, reloaded.readWidthDp(AdaptivePaneLayoutCategory.TABLET_LANDSCAPE, 400f))
        assertEquals(440f, reloaded.readWidthDp(AdaptivePaneLayoutCategory.FOLDABLE_EXPANDED, 400f))
    }

    @Test
    fun holder_persistWidth_withCategory_savesToCorrectKey() = runTest {
        val store = createSyncStore()
        val holder = AdaptivePaneWidthHolder(store, 400.dp, AdaptivePaneLayoutCategory.TABLET_LANDSCAPE)
        holder.updateMaxPaneWidth(600.dp)
        
        holder.addWidthDelta(40.dp)
        holder.persistWidth(this)
        runCurrent()
        
        val reloaded = createSyncStore()
        // Tablet landscape has been updated (400.dp + 40.dp = 440.dp)
        assertEquals(440f, reloaded.readWidthDp(AdaptivePaneLayoutCategory.TABLET_LANDSCAPE, 400f))
        // Default category remains unchanged
        assertEquals(400f, reloaded.readWidthDp(AdaptivePaneLayoutCategory.DEFAULT, 400f))
    }

    @Test
    fun pastMin_overlayAndLayoutShareRubberWidth_notRawFinger() {
        val store = createSyncStore()
        val holder = AdaptivePaneWidthHolder(store, 420.dp)
        holder.updateMaxPaneWidth(600.dp)
        holder.setAbsoluteDragWidth(200.dp)

        val expected = dampedAdaptivePaneWidth(
            rawWidth = 200.dp,
            safeMin = AdaptiveLayoutTokens.AdaptiveListPaneMinWidth,
            maxPaneWidth = 600.dp,
        )
        assertEquals(expected, holder.visualWidthDp())
        assertTrue(holder.visualWidthDp() > 200.dp)
        assertTrue(holder.visualWidthDp() < AdaptiveLayoutTokens.AdaptiveListPaneMinWidth)
        val minOvershoot = AdaptiveLayoutTokens.AdaptiveListPaneMinWidth - holder.visualWidthDp()
        assertTrue(minOvershoot < AdaptivePaneOvershootDampLimitDp.dp)
    }

    @Test
    fun pastMax_overlayAndLayoutShareRubberWidth_notRawFinger() {
        val store = createSyncStore()
        val holder = AdaptivePaneWidthHolder(store, 420.dp)
        holder.updateMaxPaneWidth(600.dp)
        holder.setAbsoluteDragWidth(800.dp)

        val expected = dampedAdaptivePaneWidth(
            rawWidth = 800.dp,
            safeMin = AdaptiveLayoutTokens.AdaptiveListPaneMinWidth,
            maxPaneWidth = 600.dp,
        )
        assertEquals(expected, holder.visualWidthDp())
        assertTrue(holder.visualWidthDp() < 800.dp)
        assertTrue(holder.visualWidthDp() > 600.dp)
        val maxOvershoot = holder.visualWidthDp() - 600.dp
        assertTrue(maxOvershoot < AdaptivePaneOvershootDampLimitDp.dp)
    }

    @Test
    fun withinLimits_visualWidthMatchesRaw() {
        val store = createSyncStore()
        val holder = AdaptivePaneWidthHolder(store, 420.dp)
        holder.updateMaxPaneWidth(600.dp)
        holder.setAbsoluteDragWidth(450.dp)
        assertEquals(450.dp, holder.visualWidthDp())
    }
}
