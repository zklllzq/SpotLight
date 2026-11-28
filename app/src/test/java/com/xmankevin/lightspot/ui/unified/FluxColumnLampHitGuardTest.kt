package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.test.guard.hasCode
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 横屏三个栏目叠在同一块区域。空右栏不接点击时，事件会落到下面那个栏目的子栏上。
 */
class FluxColumnLampHitGuardTest {

    @Test
    fun emptyPane_consumesPointerSoItCannotFallThrough() {
        val source = SourceGuard.read("ui/unified/FluxColumnLamp.kt")
        assertTrue(source.hasCode("pointerInput(Unit)"))
        assertTrue(source.hasCode("it.consume()"))
    }
}
