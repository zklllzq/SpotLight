package com.xmankevin.lightspot.ui.article

import android.view.View
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.TextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.min

/**
 * 正文跨段落选区文档高于视口。默认 [BringIntoViewSpec] 会把「未完全落入视口的选区/获焦块」
 * 滚到 leading edge，长按弹出系统选择器时整页上移。
 * 已与视口相交时不滚；仅当请求区域完全在视口外时做最小滚入。
 */
internal object ArticleBodyBringIntoViewSpec : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
        if (!containerSize.isFinite() || containerSize <= 0f) return 0f
        if (!offset.isFinite() || !size.isFinite()) return 0f
        val trailing = offset + size
        if (offset >= containerSize) {
            return offset - containerSize + min(size, containerSize * 0.2f)
        }
        if (trailing <= 0f) {
            return offset
        }
        return 0f
    }
}

/** 系统浮动工具条锚点高度上限，避免 ColorOS 按整篇选区矩形做成近全屏 Popup 吞掉空白点击。 */
internal val ArticleTextToolbarMaxAnchorHeight = 96.dp

internal fun clampArticleTextToolbarRect(
    rect: Rect,
    viewportLeft: Float,
    viewportTop: Float,
    viewportRight: Float,
    viewportBottom: Float,
    maxHeight: Float,
): Rect {
    val visLeft = max(rect.left, viewportLeft)
    val visTop = max(rect.top, viewportTop)
    val visRight = min(rect.right, viewportRight)
    val visBottom = min(rect.bottom, viewportBottom)
    if (visRight <= visLeft || visBottom <= visTop) {
        val fallbackTop = viewportTop.coerceIn(viewportTop, max(viewportTop, viewportBottom - 1f))
        val fallbackBottom = min(fallbackTop + maxHeight.coerceAtLeast(1f), viewportBottom)
        return Rect(viewportLeft, fallbackTop, viewportRight, fallbackBottom)
    }
    val height = min(visBottom - visTop, maxHeight.coerceAtLeast(1f))
    return Rect(visLeft, visTop, visRight, visTop + height)
}

@Composable
internal fun rememberClampedArticleTextToolbar(): TextToolbar {
    val delegate = LocalTextToolbar.current
    val view = LocalView.current
    val maxHeightPx = with(LocalDensity.current) { ArticleTextToolbarMaxAnchorHeight.toPx() }
    return remember(delegate, view, maxHeightPx) {
        ClampedArticleTextToolbar(delegate, view, maxHeightPx)
    }
}

private class ClampedArticleTextToolbar(
    private val delegate: TextToolbar,
    private val view: View,
    private val maxHeightPx: Float,
) : TextToolbar {
    override val status: TextToolbarStatus
        get() = delegate.status

    override fun hide() = delegate.hide()

    override fun showMenu(
        rect: Rect,
        onCopyRequested: (() -> Unit)?,
        onPasteRequested: (() -> Unit)?,
        onCutRequested: (() -> Unit)?,
        onSelectAllRequested: (() -> Unit)?,
        onAutofillRequested: (() -> Unit)?,
    ) {
        delegate.showMenu(
            rect = clampForView(rect),
            onCopyRequested = onCopyRequested,
            onPasteRequested = onPasteRequested,
            onCutRequested = onCutRequested,
            onSelectAllRequested = onSelectAllRequested,
            onAutofillRequested = onAutofillRequested,
        )
    }

    override fun showMenu(
        rect: Rect,
        onCopyRequested: (() -> Unit)?,
        onPasteRequested: (() -> Unit)?,
        onCutRequested: (() -> Unit)?,
        onSelectAllRequested: (() -> Unit)?,
    ) {
        delegate.showMenu(
            rect = clampForView(rect),
            onCopyRequested = onCopyRequested,
            onPasteRequested = onPasteRequested,
            onCutRequested = onCutRequested,
            onSelectAllRequested = onSelectAllRequested,
        )
    }

    private fun clampForView(rect: Rect): Rect {
        val w = view.width.toFloat().coerceAtLeast(1f)
        val h = view.height.toFloat().coerceAtLeast(1f)
        return clampArticleTextToolbarRect(
            rect = rect,
            viewportLeft = 0f,
            viewportTop = 0f,
            viewportRight = w,
            viewportBottom = h,
            maxHeight = maxHeightPx,
        )
    }
}

/**
 * 点空白取消选中：SelectionContainer 在手柄 Popup / 超大系统工具条吃掉点击时不会 [FocusManager.clearFocus]。
 * 短按且未滑出 slop 时清焦，从而释放选区；长按划选（超过 longPressTimeout）不清。
 */
@Composable
internal fun Modifier.articleDismissSelectionOnTap(): Modifier {
    val focusManager = LocalFocusManager.current
    val clearFocus = rememberUpdatedState(focusManager)
    return pointerInput(Unit) {
        val slop = viewConfiguration.touchSlop
        val longPressTimeout = viewConfiguration.longPressTimeoutMillis
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val downTime = down.uptimeMillis
            val downPos = down.position
            var moved = false
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if ((change.position - downPos).getDistance() > slop) {
                    moved = true
                }
                if (change.changedToUpIgnoreConsumed()) {
                    val duration = change.uptimeMillis - downTime
                    if (!moved && duration < longPressTimeout) {
                        clearFocus.value.clearFocus()
                    }
                    break
                }
                if (!change.pressed) break
            }
        }
    }
}
