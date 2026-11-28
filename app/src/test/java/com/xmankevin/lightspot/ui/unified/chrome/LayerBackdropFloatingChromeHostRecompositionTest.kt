package com.xmankevin.lightspot.ui.unified.chrome

import android.app.Application
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.AbstractApplier
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Composition
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 回顶显隐必须真实传到 Host：Portal 每次重组重新登记同一 token 和同一槽位，Host 要跟着重组。
 * 结构照抄 [LayerBackdropFloatingChromePortal] + BackToTopContainer：显隐经 rememberUpdatedState 在内容里读，
 * 槽位经 rememberUpdatedState 读最新内容。
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class LayerBackdropFloatingChromeHostRecompositionTest {

    @Test
    fun host_followsVisibleChange_whenPortalReregistersSameSlot() = runTest(UnconfinedTestDispatcher()) {
        val clock = BroadcastFrameClock()
        val recomposer = Recomposer(coroutineContext)
        val runner = launch(clock) { recomposer.runRecomposeAndApplyChanges() }
        val coordinator = LayerBackdropFloatingChromeCoordinator()
        val visible = mutableStateOf(false)
        val hostSaw = mutableListOf<Boolean>()
        val composition = Composition(NoNodeApplier(), recomposer)
        composition.setContent {
            CallerShape(coordinator, visible) { hostSaw += it }
            HostShape(coordinator)
        }
        settle(clock)
        assertEquals(false, hostSaw.lastOrNull())

        visible.value = true
        settle(clock)
        assertEquals("上划过半屏后 Host 必须看到 visible=true", true, hostSaw.lastOrNull())

        visible.value = false
        settle(clock)
        assertEquals("回到顶部后 Host 必须看到 visible=false", false, hostSaw.lastOrNull())

        composition.dispose()
        recomposer.cancel()
        runner.cancel()
    }

    /** 资讯页在子组合里（Lazy / SubcomposeLayout），Host 在外壳组合：内容跨组合调用也必须跟上显隐。 */
    @Test
    fun host_followsVisibleChange_whenCallerLivesInAnotherComposition() = runTest(UnconfinedTestDispatcher()) {
        val clock = BroadcastFrameClock()
        val recomposer = Recomposer(coroutineContext)
        val runner = launch(clock) { recomposer.runRecomposeAndApplyChanges() }
        val coordinator = LayerBackdropFloatingChromeCoordinator()
        val visible = mutableStateOf(false)
        val hostSaw = mutableListOf<Boolean>()
        val hostComposition = Composition(NoNodeApplier(), recomposer)
        hostComposition.setContent { HostShape(coordinator) }
        val callerComposition = Composition(NoNodeApplier(), recomposer)
        callerComposition.setContent { CallerShape(coordinator, visible) { hostSaw += it } }
        settle(clock)
        assertEquals(false, hostSaw.lastOrNull())

        visible.value = true
        settle(clock)
        assertEquals("上划过半屏后 Host 必须看到 visible=true", true, hostSaw.lastOrNull())

        visible.value = false
        settle(clock)
        assertEquals("回到顶部后 Host 必须看到 visible=false", false, hostSaw.lastOrNull())

        callerComposition.dispose()
        hostComposition.dispose()
        recomposer.cancel()
        runner.cancel()
    }

    private suspend fun kotlinx.coroutines.test.TestScope.settle(clock: BroadcastFrameClock) {
        repeat(4) {
            Snapshot.sendApplyNotifications()
            clock.sendFrame(0L)
            advanceUntilIdle()
        }
    }

    /** 显隐只在调用方自己的作用域里读（同 UnifiedBackToTop 的 derivedStateOf），Host 在另一棵子树。 */
    @Composable
    private fun CallerShape(
        coordinator: LayerBackdropFloatingChromeCoordinator,
        visible: androidx.compose.runtime.State<Boolean>,
        record: (Boolean) -> Unit,
    ) {
        PortalShape(coordinator, visible.value, record)
    }

    @Composable
    private fun HostShape(coordinator: LayerBackdropFloatingChromeCoordinator) {
        with(coordinator) { NoLayoutBoxScope.Render() }
    }

    @Composable
    private fun PortalShape(
        coordinator: LayerBackdropFloatingChromeCoordinator,
        show: Boolean,
        record: (Boolean) -> Unit,
    ) {
        val showState = rememberUpdatedState(show)
        val body: @Composable () -> Unit = { record(showState.value) }
        SlotShape(coordinator) { body() }
    }

    @Composable
    private fun SlotShape(
        coordinator: LayerBackdropFloatingChromeCoordinator,
        content: @Composable BoxScope.() -> Unit,
    ) {
        val token = remember { Any() }
        val latest = rememberUpdatedState(content)
        val slot: @Composable BoxScope.() -> Unit = remember(token) { { latest.value.invoke(this) } }
        SideEffect { coordinator.set(LayerBackdropFloatingChromeKeyBackToTop, token, slot) }
    }

    private object NoLayoutBoxScope : BoxScope {
        override fun Modifier.align(alignment: Alignment): Modifier = this
        override fun Modifier.matchParentSize(): Modifier = this
    }

    private class NoNodeApplier : AbstractApplier<Unit>(Unit) {
        override fun insertTopDown(index: Int, instance: Unit) = Unit
        override fun insertBottomUp(index: Int, instance: Unit) = Unit
        override fun remove(index: Int, count: Int) = Unit
        override fun move(from: Int, to: Int, count: Int) = Unit
        override fun onClear() = Unit
    }
}
