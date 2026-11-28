package com.xmankevin.lightspot.ui.unified.chrome

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt

/**
 * 弹窗滚动视口内把整颗输入栏（光晕、胶囊、文字、光标圆环）抬到同层内容之上。
 * 宿主必须放在滚动内容里：标题和上下渐隐是视口外的层，上滑后由它们盖住输入栏。
 * 只单独抬光晕会和输入栏错位，圆环也会对不齐光标。
 */
internal val LocalDialogFieldOverflowStore =
    staticCompositionLocalOf<DialogFieldOverflowStore?> { null }

/** 本弹窗里登记的输入栏，按登记先后画在宿主顶层。 */
@Stable
internal class DialogFieldOverflowStore {
    var hostCoordinates: LayoutCoordinates? = null
    val fields = mutableStateListOf<DialogFieldAnchorStore>()

    fun register(field: DialogFieldAnchorStore) {
        if (fields.none { it === field }) fields.add(field)
    }

    fun unregister(field: DialogFieldAnchorStore) {
        fields.removeAll { it === field }
    }
}

/** 一颗输入栏在弹窗里的占位锚点，以及要画到宿主顶层的整颗输入栏。 */
internal class DialogFieldAnchorStore {
    var fieldCoordinates: LayoutCoordinates? = null
    var fieldPosition by mutableStateOf(IntOffset.Zero)
    var fieldWidth by mutableIntStateOf(0)
    var fieldHeight by mutableIntStateOf(0)
    var placed by mutableStateOf(false)
    var portaled: (@Composable () -> Unit)? = null

    fun syncAnchor(host: LayoutCoordinates?) {
        val field = fieldCoordinates ?: return
        val root = host ?: return
        val pos = root.localPositionOfOrNull(field) ?: return
        val next = IntOffset(pos.x.roundToInt(), pos.y.roundToInt())
        if (fieldPosition != next) fieldPosition = next
        if (fieldWidth != field.size.width) fieldWidth = field.size.width
        if (!placed) placed = true
    }
}

@Composable
fun DialogFieldOverflowHost(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val store = remember { DialogFieldOverflowStore() }
    // 统一卡片也套这一层：没有输入栏登记时不挂图层和位置回调，资讯流滚动不为它付帧。
    val active = store.fields.isNotEmpty()
    CompositionLocalProvider(LocalDialogFieldOverflowStore provides store) {
        Box(
            if (active) {
                modifier
                    .graphicsLayer { clip = false }
                    .onGloballyPositioned { coords ->
                        store.hostCoordinates = coords
                        store.fields.forEach { it.syncAnchor(coords) }
                    }
            } else {
                modifier
            },
        ) {
            content()
            store.fields.forEach { sink ->
                val portaled = sink.portaled
                if (!sink.placed || sink.fieldWidth <= 0 || portaled == null) return@forEach
                Box(
                    Modifier
                        .zIndex(UnifiedInteractiveChromeElevatedZIndex)
                        .offset { sink.fieldPosition }
                        .width(with(LocalDensity.current) { sink.fieldWidth.toDp() })
                        .wrapContentHeight(unbounded = true)
                        .graphicsLayer { clip = false },
                ) {
                    portaled()
                }
            }
        }
    }
}
