package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.test.guard.KotlinAst
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 取窗口 / 根坐标一律逐层换算（[com.xmankevin.lightspot.ui.unified.field.localToWindowByCoordinateChain]）。
 * Compose 1.12 的 `localToWindow` / `positionInWindow` / `localToRoot` / `positionInRoot` 读「到根偏移」缓存，
 * 横屏列表伸进侧栏带的 `place(-侧栏宽)` 不进缓存，会多算一个侧栏宽（播客子栏收回父栏卡片右偏 245px）。
 */
class WindowPositionByCoordinateChainGuardTest {
    private val cachedCalls = setOf(
        "localToWindow",
        "positionInWindow",
        "localToRoot",
        "positionInRoot",
        "localToScreen",
        "positionOnScreen",
    )

    /** 逐层换算的实现本身。 */
    private val helper = "ui/unified/field/InteractiveChromeWindowQuad.kt"

    /**
     * 挂在根上、上方没有任何负偏移布局的层。只许删，不许加。
     * - HdrGlowOverlayRoot：单一 HDR 光晕层，根级 Surface。
     * - ResizablePaneDividerOverlay：分割线覆盖层，与栏目行并列，不在伸进侧栏的列表之下。
     */
    private val rootLevelAllowlist = mapOf(
        "ui/unified/hdr/HdrGlowOverlayRoot.kt" to 1,
        "ui/ResizablePaneDividerOverlay.kt" to 4,
    )

    @Test
    fun windowPositions_walkCoordinateChain() {
        val offenders = mutableListOf<String>()
        val allowedSeen = mutableMapOf<String, Int>()
        for ((path, file) in KotlinAst.mainFiles()) {
            if (path.endsWith(helper)) continue
            val count = cachedCalls.sumOf { KotlinAst.callCount(file, it) }
            if (count == 0) continue
            val allowKey = rootLevelAllowlist.keys.firstOrNull { path.endsWith(it) }
            if (allowKey != null) {
                allowedSeen[allowKey] = count
            } else {
                offenders += "$path ×$count"
            }
        }
        assertTrue("改用 localToWindowByCoordinateChain / positionInWindowByCoordinateChain：$offenders", offenders.isEmpty())
        for ((key, max) in rootLevelAllowlist) {
            val seen = allowedSeen[key] ?: 0
            assertTrue("$key 直接调用增加到 $seen（上限 $max）", seen <= max)
        }
    }
}
