package com.xmankevin.lightspot.ui.unified

import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.positionChangedIgnoreConsumed
import androidx.compose.ui.util.fastFirstOrNull
import androidx.compose.ui.util.fastForEach

/**
 * 控件拿下手势后，这根手指的每个事件都消费，包括没挪位置的移动和抬起。
 * 外层可滚列表在子级消费后会等着接手：只要出现一个没人消费、手指还按着的事件，
 * 它就把按下以来的整段位移一次接走，松手时页面按竖直位移瞬移。
 * foundation 的 `drag` 会跳过位置没变的移动事件不消费，所以拖动类控件不得用它。
 */
internal suspend fun AwaitPointerEventScope.dragOwningEveryEvent(
    pointerId: PointerId,
    onDrag: (PointerInputChange) -> Unit,
) {
    var pointer = pointerId
    while (true) {
        val event = awaitPointerEvent()
        val change = event.changes.fastFirstOrNull { it.id == pointer } ?: return
        event.changes.fastForEach { it.consume() }
        if (change.changedToUpIgnoreConsumed()) {
            pointer = event.changes.fastFirstOrNull { it.pressed }?.id ?: return
            continue
        }
        if (change.positionChangedIgnoreConsumed()) onDrag(change)
    }
}
