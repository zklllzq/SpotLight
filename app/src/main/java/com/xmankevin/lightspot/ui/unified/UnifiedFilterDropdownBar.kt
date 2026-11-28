package com.xmankevin.lightspot.ui.unified
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex

import com.xmankevin.lightspot.ui.unified.chrome.LocalUnifiedInteractiveChromeRowElevate
import com.xmankevin.lightspot.ui.unified.chrome.TopBarChipRowContentPaddingHorizontal
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeElevatedZIndex
import com.xmankevin.lightspot.ui.unified.fade.HorizontalScrollWithFadeEdge
import com.xmankevin.lightspot.ui.unified.fade.rememberPressOverflowScrollState
import com.xmankevin.lightspot.ui.unified.glass.topBarChipEdgeFadeBackgroundColor
import com.xmankevin.lightspot.ui.unified.fade.pressOverflowHorizontalScroll
/**
 * 顶栏下拉筛选栏（模式 A）：横滑 [UnifiedCapsuleButton] + [UnifiedMenu]。
 *
 * **禁止**直接使用 Material3 `Button` / `FilterChip` / `AssistChip` 作为筛选触发器或选项；
 * 触发器须用 [UnifiedCapsuleButton]（`heightDp = 40`），菜单须用 [UnifiedMenu] + [UnifiedMenuItem]。
 */
data class FilterDropdownColumnSpec(
    val icon: ImageVector,
    val buttonText: String,
    val buttonIcon: ImageVector = icon,
    val maxMenuHeightDp: Int = 240,
    val cliId: String? = null,
    val menuContent: @Composable ColumnScope.(dismiss: () -> Unit) -> Unit,
)

/**
 * 统一顶栏下拉筛选行：内部固定 `Row(horizontalScroll)`、水平 [TopBarChipRowContentPaddingHorizontal]（16.dp）、
 * [TopBarFilterChipSpacing]、菜单对齐由 `resolveMenuCornerAlignment` 自动解算、打开前 `clearFocus()`；每列独立 expanded。
 */
@Composable
fun UnifiedFilterDropdownBar(
    columns: List<FilterDropdownColumnSpec>,
    modifier: Modifier = Modifier,
    leading: (@Composable RowScope.() -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    val focusManager = LocalFocusManager.current
    val filterScrollState = rememberPressOverflowScrollState()
    var expandedColumnIndex by remember { mutableIntStateOf(-1) }
    val edgeFadeBackgroundColor = topBarChipEdgeFadeBackgroundColor()

    HorizontalScrollWithFadeEdge(
        scrollState = filterScrollState,
        backgroundColor = edgeFadeBackgroundColor,
        modifier = modifier
            .fillMaxWidth()
            .wrapContentHeight()
            .pressOverflowHorizontalScroll(filterScrollState),
        fadeHeight = TopBarHomeSearchRowHeight,
    ) {
        Row(
            modifier = Modifier
                .graphicsLayer { clip = false }
                // 与 VerticalScrollWithFadeEdge 的 wrapContentHeight(unbounded) 对称：
                // 父级 fillMaxWidth 时若按 maxWidth 测宽，contentWidth==viewport → maxValue=0，胶囊筛选项无法横滑。
                // align=Start：默认 CenterHorizontally 会在内容超宽时把整行居中，负向偏移吃掉左侧 16dp。
                .wrapContentWidth(align = Alignment.Start, unbounded = true)
                .wrapContentHeight()
                .onSizeChanged { filterScrollState.contentWidthPx = it.width }
                .offset { IntOffset(-filterScrollState.value, 0) }
                .padding(
                    start = TopBarChipRowContentPaddingHorizontal,
                    end = TopBarChipRowContentPaddingHorizontal,
                ),
            horizontalArrangement = Arrangement.spacedBy(TopBarFilterChipSpacing),
        ) {
            leading?.invoke(this)
            columns.forEachIndexed { index, column ->
                val expanded = expandedColumnIndex == index
                val dismiss = { expandedColumnIndex = -1 }
                // 列 wrapper 抬升：盖住右侧兄弟（仅抬 Capsule 内层不够）
                var columnElevated by remember { mutableStateOf(false) }
                CompositionLocalProvider(
                    LocalUnifiedInteractiveChromeRowElevate provides { columnElevated = it },
                ) {
                    Box(
                        modifier = Modifier
                            .graphicsLayer { clip = false }
                            .zIndex(
                                if (columnElevated) UnifiedInteractiveChromeElevatedZIndex else 0f,
                            ),
                    ) {
                        UnifiedCapsuleButton(
                            onClick = {
                                focusManager.clearFocus()
                                expandedColumnIndex = index
                            },
                            icon = column.buttonIcon,
                            text = column.buttonText,
                            fullHeightLabelSwap = true,
                            cliId = column.cliId,
                        )
                        UnifiedMenu(
                            expanded = expanded,
                            onDismissRequest = dismiss,
                            maxHeightDp = column.maxMenuHeightDp,
                        ) {
                            Column {
                                column.menuContent(this, dismiss)
                            }
                        }
                    }
                }
            }
            trailing?.invoke(this)
        }
    }
}
