package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import android.os.Build
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.ui.unified.glass.UnifiedGlassSurface
import com.xmankevin.lightspot.ui.unified.glass.rememberUnifiedPanelSheetShape
/**
 * v14810 bug7/优化8：系统屏幕圆角公共组件。
 * 四角读取、API≤30 回落 24dp（用户已决统一兜底）、直角屏（半径 0）跟随系统变直角。
 */
class SystemDisplayCornersTest {

    @Test
    fun `api30 and below falls back to 24dp`() {
        assertEquals(24f, resolveDisplayCornerRadiusDp(30, 48, 2f, 24.dp).value, 0f)
        assertEquals(24f, resolveDisplayCornerRadiusDp(29, null, 2f, 24.dp).value, 0f)
    }

    @Test
    fun `api31 converts px to dp`() {
        assertEquals(
            24f,
            resolveDisplayCornerRadiusDp(Build.VERSION_CODES.S, 48, 2f, 24.dp).value,
            0.001f,
        )
    }

    @Test
    fun `api31 positive radius is capped at 36dp`() {
        // 100px / density 2 = 50dp → 封顶 36
        assertEquals(
            36f,
            resolveDisplayCornerRadiusDp(Build.VERSION_CODES.S, 100, 2f, 24.dp).value,
            0.001f,
        )
        // 恰好 36 不截断
        assertEquals(
            36f,
            resolveDisplayCornerRadiusDp(Build.VERSION_CODES.S, 72, 2f, 24.dp).value,
            0.001f,
        )
    }

    @Test
    fun `api31 zero px follows system square corner without cap side effect`() {
        assertEquals(0f, resolveDisplayCornerRadiusDp(Build.VERSION_CODES.S, 0, 2f, 24.dp).value, 0f)
    }

    @Test
    fun `api31 null px falls back`() {
        assertEquals(24f, resolveDisplayCornerRadiusDp(Build.VERSION_CODES.S, null, 2f, 24.dp).value, 0f)
    }

    @Test
    fun `corner radii assemble into shape`() {
        val radii = SystemDisplayCornerRadii(
            topStart = 10.dp, topEnd = 12.dp, bottomStart = 20.dp, bottomEnd = 22.dp,
        )
        val rounded = systemDisplayCornerShape(radii)
        val size = Size(100f, 100f)
        val density = Density(1f)
        assertEquals(10f, rounded.topStart.toPx(size, density), 0.001f)
        assertEquals(12f, rounded.topEnd.toPx(size, density), 0.001f)
        assertEquals(20f, rounded.bottomStart.toPx(size, density), 0.001f)
        assertEquals(22f, rounded.bottomEnd.toPx(size, density), 0.001f)
    }

    @Test
    fun `panel top corners come from system not hardcoded`() {
        val panelSrc = SourceGuard.read("ui/unified/glass/UnifiedPanelSheetGlass.kt")
        val shapeFn = panelSrc.substringAfter("fun rememberUnifiedPanelSheetShape")
        assertTrue(
            "面板 shape 须接系统圆角公共组件 rememberSystemDisplayCornerRadii",
            shapeFn.hasCode("rememberSystemDisplayCornerRadii"),
        )
        val cornersSrc = SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/unified/SystemDisplayCorners.kt")
            .takeIf { it.isFile }
            ?: SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/unified/SystemDisplayCorners.kt")
        val cornersText = cornersSrc.readCode()
        assertTrue(
            "公共组件须读四角（含 POSITION_TOP_LEFT/RIGHT）",
            cornersText.hasCode("POSITION_TOP_LEFT") && cornersText.hasCode("POSITION_TOP_RIGHT") &&
                cornersText.hasCode("POSITION_BOTTOM_LEFT") && cornersText.hasCode("POSITION_BOTTOM_RIGHT"),
        )
        assertTrue(
            "弹窗/面板系统圆角须有 36dp 上限常量",
            cornersText.hasCode("SystemDisplayCornerMaxDp") && cornersText.hasCode("36.dp"),
        )
        assertTrue(
            "resolveDisplayCornerRadiusDp 须 coerceAtMost 封顶",
            cornersText.hasCode("coerceAtMost(max)"),
        )
    }

    @Test
    fun `dialog card corners come from system component`() {
        val src = SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/unified/UnifiedDialog.kt")
            .takeIf { it.isFile }
            ?: SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/unified/UnifiedDialog.kt")
        val text = src.readCode()
        assertTrue(
            "弹窗背板圆角须接系统圆角公共组件",
            text.hasCode("rememberSystemDisplayCornerRadii") || text.hasCode("systemDisplayCornerShape"),
        )
    }
}
