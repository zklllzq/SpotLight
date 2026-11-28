package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.test.guard.hasCode
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 资讯回顶走 portal 时，按钮内容在 [LayerBackdropFloatingChromeHost] 里组合。
 * 显隐若只靠内容闭包捕获，冷启动后 Host 一直停在 visible=false（真机 2026-11-29：
 * 回顶层已 visible=true 且已登记，按钮从未进场）。显隐与点击必须经 State 读。
 */
class BackToTopPortalStateReadGuardTest {

    @Test
    fun backToTopContainer_readsVisibleFromStateInsidePortalBody() {
        val source = SourceGuard.readFamily("ui/unified/UnifiedBackToTop.kt")
        val container = KotlinAst.functionTail(source, "BackToTopContainer")
        assertTrue(
            "BackToTopContainer 须 rememberUpdatedState(visible)，body 内读 visibleState.value",
            container.hasCode("rememberUpdatedState(visible)") &&
                container.hasCode("visibleState.value"),
        )
        assertFalse(
            "portal body 禁止直接用捕获的 visible 驱动 AnimatedVisibility",
            container.hasCode("visible = visible,"),
        )
        assertTrue(
            "点击回调同样经 State 读",
            container.hasCode("rememberUpdatedState(onClick)") &&
                container.hasCode("onClickState.value()"),
        )
    }
}
