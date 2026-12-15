package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.test.guard.hasCode
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 播客卡进度条拖完松手页面按竖直位移瞬移：滑块漏消费原地不动的移动事件，外层列表把整段位移一次接走。
 * 滑块拖动期间每个事件都得消费，不得回到 foundation `drag`。
 */
class SliderDragOwnershipGuardTest {

    @Test
    fun sliderDrag_consumesEveryEventOfItsPointer() {
        val body = KotlinAst.functionTail(SourceGuard.read("ui/unified/UnifiedSlider.kt"), "LiquidSlider")
        assertTrue(body.hasCode("dragOwningEveryEvent(down.id)"))
        assertFalse("foundation drag 会漏消费原地移动事件", body.hasCode("drag(down.id)"))

        val owner = KotlinAst.functionTail(SourceGuard.read("ui/unified/OwnedPointerDrag.kt"), "dragOwningEveryEvent")
        assertTrue(owner.hasCode("event.changes.fastForEach { it.consume() }"))
        assertTrue(owner.hasCode("if (change.positionChangedIgnoreConsumed()) onDrag(change)"))
    }
}
