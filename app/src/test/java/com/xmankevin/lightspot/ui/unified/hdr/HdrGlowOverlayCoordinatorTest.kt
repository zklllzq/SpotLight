package com.xmankevin.lightspot.ui.unified.hdr

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard

import androidx.compose.runtime.snapshots.Snapshot
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class HdrGlowOverlayCoordinatorTest {

    @Before
    @After
    fun resetPrepare() {
        HdrGlowGlPrepare.resetForTest()
        HdrGlowOverlayActiveRegistry.resetNavigationCoverForTest()
    }

    private fun point(alpha: Float = 1f, x: Float = 100f, y: Float = 100f) = GlowPointParams(
        colorR = 1f, colorG = 1f, colorB = 1f, colorA = alpha,
        centerX = x, centerY = y,
        radiusPx = 50f, peak = 4f, featherMul = 1f, cornerRadiusPx = 0f,
        componentLeft = 0f, componentTop = 0f, componentWidth = 200f, componentHeight = 200f,
    )

    @Test
    fun register_addsPoint() {
        val c = HdrGlowOverlayCoordinator()
        assertFalse(c.isActive())
        c.register("a", point())
        assertTrue(c.isActive())
        assertEquals(1, c.glowPoints.size)
        assertEquals(100f, c.glowPoints["a"]?.centerX)
    }

    @Test
    fun register_sameId_overwrites() {
        val c = HdrGlowOverlayCoordinator()
        c.register("a", point(alpha = 0.5f))
        c.register("a", point(alpha = 0.9f))
        assertEquals(1, c.glowPoints.size)
        assertEquals(0.9f, c.glowPoints["a"]?.colorA)
    }

    @Test
    fun update_existingId_replaces() {
        val c = HdrGlowOverlayCoordinator()
        c.register("a", point(x = 10f))
        c.update("a", point(x = 200f))
        assertEquals(200f, c.glowPoints["a"]?.centerX)
    }

    @Test
    fun update_unknownId_isNoop() {
        val c = HdrGlowOverlayCoordinator()
        c.update("ghost", point())
        assertNull(c.glowPoints["ghost"])
        assertFalse(c.isActive())
    }

    @Test
    fun unregister_existing_removes() {
        val c = HdrGlowOverlayCoordinator()
        c.register("a", point())
        c.unregister("a")
        assertNull(c.glowPoints["a"])
        assertFalse(c.isActive())
    }

    @Test
    fun unregister_unknown_isIdempotent() {
        val c = HdrGlowOverlayCoordinator()
        c.unregister("ghost") // should not throw
        assertFalse(c.isActive())
    }

    @Test
    fun unregister_unknown_writesNothingToSnapshot() {
        // 门关期 PressGlow 的 composition 体每次重组都会调一次 unregister（滚动一屏每帧几十次）。
        // 键不存在时必须在进 SnapshotStateMap 写路径**之前**短路：`remove` 即使键不存在也会进 writable{}
        // 拿全局快照锁，锁竞争会抬高中位帧耗时。
        val c = HdrGlowOverlayCoordinator()
        c.register("kept", point())

        val before = Snapshot.current.snapshotId
        repeat(200) { c.unregister("ghost-$it") }
        assertEquals("摘不存在的光点不得产生快照写", before, Snapshot.current.snapshotId)

        // 已存在的仍须真删
        c.unregister("kept")
        assertNull(c.glowPoints["kept"])
        assertFalse(c.isActive())
    }

    @Test
    fun neighborhoodDefaultsToNullSoTheCommonPathAllocatesNothingExtra() {
        // design D19：静止且无邻居是最常见路径，须为同一 null 引用而非新对象
        val a = point()
        val b = point(x = 999f)
        assertNull(a.neighborhood)
        assertNull(b.neighborhood)
        assertSame(a.neighborhood, b.neighborhood)
    }

    @Test
    fun multiplePoints_coexist() {
        val c = HdrGlowOverlayCoordinator()
        c.register("a", point(x = 10f))
        c.register("b", point(x = 20f))
        c.register("c", point(x = 30f))
        assertEquals(3, c.glowPoints.size)
        assertTrue(c.isActive())
        c.unregister("b")
        assertEquals(2, c.glowPoints.size)
        assertTrue(c.isActive())
        c.unregister("a")
        c.unregister("c")
        assertFalse(c.isActive())
    }

    @Test
    fun register_sameId_writesNothingToSnapshot() {
        val c = HdrGlowOverlayCoordinator()
        c.register("a", point(x = 1f))
        val seen = mutableListOf<Float>()
        c.onPointsChanged = { pts -> seen += pts.first().centerX }
        seen.clear()
        val before = Snapshot.current.snapshotId
        repeat(40) { i -> c.register("a", point(x = 10f + i)) }
        assertEquals("已存在光点的跟手更新不得写 Snapshot", before, Snapshot.current.snapshotId)
        assertEquals(49f, c.glowPoints["a"]?.centerX)
        assertEquals(40, seen.size)
    }

    @Test
    fun overlayRootPushesPointsWithoutSubscribingGlowMap() {
        val overlay = SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/unified/hdr/HdrGlowOverlayRoot.kt")
            .takeIf { it.isFile }
            ?: SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/unified/hdr/HdrGlowOverlayRoot.kt")
        val text = overlay.readCode()
        assertTrue("须订阅 isActive 开关 Surface", text.hasCode("coordinator.isActive()"))
        assertTrue("跟手须走 onPointsChanged 直推", text.hasCode("onPointsChanged"))
        assertFalse(
            "禁止再读 glowPoints.isNotEmpty()：会每帧重组 AndroidView",
            text.hasCode("glowPoints.isNotEmpty()"),
        )
    }

    @Test
    fun register_defersUntilPipelineReady_withoutActivating() {
        HdrGlowGlPrepare.arm(hdrOverlayEnabled = true)
        val c = HdrGlowOverlayCoordinator()
        var prepareCalls = 0
        c.requestIdlePrepare = { prepareCalls++ }
        c.register("a", point())
        assertEquals(1, prepareCalls)
        assertFalse(c.isActive())
        assertTrue(c.glowPoints.isEmpty())

        c.update("a", point(x = 333f))
        c.flushPendingAfterPipelineReady()
        assertTrue(c.isActive())
        assertEquals(333f, c.glowPoints["a"]?.centerX)
    }

    @Test
    fun unregister_clearsPendingBeforeFlush() {
        HdrGlowGlPrepare.arm(hdrOverlayEnabled = true)
        val c = HdrGlowOverlayCoordinator()
        c.register("a", point())
        c.unregister("a")
        c.flushPendingAfterPipelineReady()
        assertFalse(c.isActive())
        assertTrue(c.glowPoints.isEmpty())
    }

    @Test
    fun isActive_falseWhenEmpty_trueWhenAny() {
        val c = HdrGlowOverlayCoordinator()
        assertFalse(c.isActive())
        c.register("a", point())
        assertTrue(c.isActive())
        c.unregister("a")
        assertFalse(c.isActive())
    }

    @Test
    fun clearForNavigationCover_emptiesAndDeactivates() {
        val c = HdrGlowOverlayCoordinator()
        c.register("a", point())
        c.clearForNavigationCover()
        assertTrue(c.glowPoints.isEmpty())
        assertFalse(c.isActive())
    }

    @Test
    fun beginNavigationCover_keepsPointsUnderComposeUntilEnded() {
        val c = HdrGlowOverlayCoordinator()
        HdrGlowOverlayActiveRegistry.attach(c)
        try {
            c.register("a", point())
            HdrGlowOverlayActiveRegistry.beginNavigationCover(clearAfterMs = 60_000L, suppressMs = 0L)
            assertFalse(c.glowPoints.isEmpty())
            assertTrue(HdrGlowOverlayActiveRegistry.isComposeCoverActive())
            // 同一 id 续推消散不得抬层清点
            c.register("a", point())
            assertFalse(c.glowPoints.isEmpty())
            HdrGlowOverlayActiveRegistry.endComposeCover(clear = true)
            assertTrue(c.glowPoints.isEmpty())
            assertFalse(HdrGlowOverlayActiveRegistry.isComposeCoverActive())
        } finally {
            HdrGlowOverlayActiveRegistry.detach(c)
            HdrGlowOverlayActiveRegistry.resetNavigationCoverForTest()
        }
    }

    @Test
    fun newRegisterDuringComposeCover_liftsAndClearsResidual() {
        val c = HdrGlowOverlayCoordinator()
        HdrGlowOverlayActiveRegistry.attach(c)
        try {
            c.register("nav", point())
            HdrGlowOverlayActiveRegistry.beginNavigationCover(clearAfterMs = 60_000L)
            assertTrue(HdrGlowOverlayActiveRegistry.isComposeCoverActive())
            c.register("l3", point())
            assertFalse(HdrGlowOverlayActiveRegistry.isComposeCoverActive())
            assertFalse(c.glowPoints.containsKey("nav"))
            assertTrue(c.glowPoints.containsKey("l3"))
        } finally {
            HdrGlowOverlayActiveRegistry.detach(c)
            HdrGlowOverlayActiveRegistry.resetNavigationCoverForTest()
        }
    }
}
