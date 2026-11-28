package com.xmankevin.lightspot.ui.unified

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import com.xmankevin.lightspot.ui.unified.field.localToWindowByCoordinateChain

/**
 * 手势仍打在岛上（不抢未选中 TAB 点击），但用 [LayoutCoordinates.localToWindow]
 * 取手指窗口 X，避免局部 [PointerInputChange.positionChange] 被自身 translationX 抵消。
 */
internal fun Modifier.bottomCapsuleIslandFollowFingerPointer(
    animation: DampedDragAnimation,
    session: BottomCapsuleIslandDragSession,
    slotWidthPx: Float,
    maxIndex: Float,
    currentDragIndex: () -> Float,
    trackVertical: Boolean = false,
    onFollow: (
        follow: BottomCapsuleIslandFollowFinger,
        fingerDeltaX: Float,
        localPosition: Offset,
    ) -> Unit,
): Modifier = onGloballyPositioned { session.layout = it }
    .pointerInput(animation, slotWidthPx, maxIndex, trackVertical) {
        inspectDragGestures(
            onDragStart = { down ->
                val fingerWindow = session.layout
                    ?.takeIf { it.isAttached }
                    ?.localToWindowByCoordinateChain(down.position)
                val fingerX = if (trackVertical) fingerWindow?.y else fingerWindow?.x
                session.hasAnchor = fingerX != null
                if (fingerX != null) {
                    session.startFingerX = fingerX
                    session.lastFingerX = fingerX
                    session.startDragIndex = currentDragIndex()
                }
                with(animation) { onDragStarted(down.position) }
                animation.press()
            },
            onDragEnd = {
                session.hasAnchor = false
                with(animation) { onDragStopped() }
                animation.release()
            },
            onDragCancel = {
                session.hasAnchor = false
                with(animation) { onDragStopped() }
                animation.release()
            },
        ) { change, _ ->
            if (!session.hasAnchor) return@inspectDragGestures
            val coords = session.layout?.takeIf { it.isAttached } ?: return@inspectDragGestures
            val fingerWindow = coords.localToWindowByCoordinateChain(change.position)
            val fingerX = if (trackVertical) fingerWindow.y else fingerWindow.x
            val follow = bottomCapsuleIslandFollowFinger(
                startDragIndex = session.startDragIndex,
                startFingerX = session.startFingerX,
                fingerX = fingerX,
                slotWidthPx = slotWidthPx,
                maxIndex = maxIndex,
            )
            val fingerDeltaX = fingerX - session.lastFingerX
            session.lastFingerX = fingerX
            onFollow(follow, fingerDeltaX, change.position)
        }
    }
