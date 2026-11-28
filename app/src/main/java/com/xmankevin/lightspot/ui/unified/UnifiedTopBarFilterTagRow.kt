package com.xmankevin.lightspot.ui.unified
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.xmankevin.lightspot.ui.adaptive.LocalListExtendsUnderNavigationRail
import com.xmankevin.lightspot.ui.adaptive.extendListViewportUnderNavigationRail
import com.xmankevin.lightspot.ui.adaptive.listUnderNavigationRailStartPadding
import com.xmankevin.lightspot.ui.unified.chrome.LocalUnifiedInteractiveChromeRowElevate
import com.xmankevin.lightspot.ui.unified.chrome.TopBarChipRowContentPaddingHorizontal
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeClipEscapeHost
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeElevateHost
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeElevatedZIndex
import com.xmankevin.lightspot.ui.unified.fade.TopicTagRowWithFadeAndBlur
/**
 * 顶栏横滑 Tag 筛选行（模式 B）：[TopicTagRowWithFadeAndBlur] + [LazyRow] + [UnifiedTag] Large。
 *
 * **禁止** Material3 `FilterChip` / `AssistChip` / `SuggestionChip`；
 * 须用 [UnifiedTag]（[UnifiedTagSize.Large]；选中 `primary` / 未选 `primaryContainer.copy(alpha = 0.9f)`）。
 */
data class UnifiedFilterTagItem(
    val key: String,
    val label: String,
    val selected: Boolean,
    val trailingCount: Int? = null,
    val leadingIcon: ImageVector? = null,
    val onClick: () -> Unit,
    val onLongClick: (() -> Unit)? = null,
    val cliId: String? = null,
)

/**
 * 统一顶栏 Tag 筛选行：内部固定 [TopBarFilterChipSpacing]、[TopBarChipRowContentPaddingHorizontal]、左右渐隐。
 * 布局结构须保持 [TopicTagRowWithFadeAndBlur] + [LazyRow]；每项 [UnifiedInteractiveChromeElevateHost]。
 * 整行外包 [UnifiedInteractiveChromeClipEscapeHost]，按压时抬 zIndex，形变才能穿出标题栏和内容区，不被行高裁切。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun UnifiedTopBarFilterTagRow(
    items: List<UnifiedFilterTagItem>,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    itemPlacementModifier: LazyItemScope.(key: String) -> Modifier = { Modifier },
    itemOverlay: @Composable (UnifiedFilterTagItem) -> Unit = {},
    enableContentSizeAnimation: Boolean = true,
) {
    val parentElevate = LocalUnifiedInteractiveChromeRowElevate.current
    var rowElevated by remember { mutableStateOf(false) }
    val underRail = LocalListExtendsUnderNavigationRail.current
    val rowStartPadding = TopBarChipRowContentPaddingHorizontal +
        listUnderNavigationRailStartPadding(underRail)
    CompositionLocalProvider(
        LocalUnifiedInteractiveChromeRowElevate provides { next ->
            rowElevated = next
            parentElevate?.invoke(next)
        },
    ) {
        UnifiedInteractiveChromeClipEscapeHost(
            modifier = modifier
                .fillMaxWidth()
                .graphicsLayer { clip = false }
                .zIndex(if (rowElevated) UnifiedInteractiveChromeElevatedZIndex else 0f),
        ) {
                TopicTagRowWithFadeAndBlur(
                    state = listState,
                    modifier = Modifier.fillMaxWidth(),
                ) { state, rowModifier ->
                    UnifiedAnimateTagRowHeight(
                        enabled = enableContentSizeAnimation,
                        modifier = rowModifier.fillMaxWidth(),
                    ) {
                    LazyRow(
                        state = state,
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer { clip = false }
                            .extendListViewportUnderNavigationRail(underRail),
                        horizontalArrangement = Arrangement.spacedBy(TopBarFilterChipSpacing),
                        verticalAlignment = Alignment.Bottom,
                        contentPadding = PaddingValues(
                            start = rowStartPadding,
                            end = TopBarChipRowContentPaddingHorizontal,
                        ),
                    ) {
                        items(
                            items = items,
                            key = { it.key },
                        ) { item ->
                            UnifiedInteractiveChromeElevateHost(
                                modifier = itemPlacementModifier(item.key)
                                    .graphicsLayer { clip = false },
                            ) {
                                UnifiedTagWithVisibilityAnimation(key = item.key) {
                                    Box(Modifier.graphicsLayer { clip = false }) {
                                        UnifiedTag(
                                            text = item.label,
                                            // 与筛选 Capsule(40) 同高，顶栏底边距一致
                                            modifier = Modifier.height(TopBarHomeSearchRowHeight),
                                            size = UnifiedTagSize.Large,
                                            selected = item.selected,
                                            trailingCount = item.trailingCount,
                                            leadingIcon = item.leadingIcon,
                                            onClick = item.onClick,
                                            onLongClick = item.onLongClick,
                                            cliId = item.cliId,
                                        )
                                        itemOverlay(item)
                                    }
                                }
                            }
                        }
                    }
                    }
                }
        }
    }
}

/**
 * 横滑标签行的高度过渡。不用 [Modifier.animateContentSize]：它固定先裁到自身尺寸，
 * 行高等于标签高时会切掉标签上下阴影。行宽撑满不变，只有高度会动，交给不裁切的高度过渡。
 */
@Composable
internal fun UnifiedAnimateTagRowHeight(
    enabled: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    if (!enabled) {
        Box(modifier.graphicsLayer { clip = false }) { content() }
        return
    }
    UnifiedAnimateUnclippedContentHeight(
        modifier = modifier,
        animationSpec = tween(TagFlowContentSizeAnimMs, easing = FastOutSlowInEasing),
        content = content,
    )
}
