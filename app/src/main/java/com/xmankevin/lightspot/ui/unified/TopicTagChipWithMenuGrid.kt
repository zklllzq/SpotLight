package com.xmankevin.lightspot.ui.unified
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeClipEscapeHost
import com.xmankevin.lightspot.ui.unified.chrome.performUnifiedMenuOpenHaptic
@Composable
internal fun TagChipWithMenu(
    tag: String,
    isSelected: Boolean,
    trailingCount: Int?,
    isLongPressed: Boolean,
    onToggle: () -> Unit,
    onLongClick: () -> Unit,
    onDismissMenu: () -> Unit,
    onHideTag: () -> Unit,
    onRenameTag: () -> Unit,
    onReassignTag: () -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    Box {
        UnifiedSelectableLargeTag(
            text = tag,
            selected = isSelected,
            trailingCount = trailingCount,
            onClick = onToggle,
            onLongClick = {
                performUnifiedMenuOpenHaptic(context)
                onLongClick()
            },
            cliId = "settings.topic.tags.$tag",
        )
        // 仅长按态组合菜单：密集网格常驻 N 份 UnifiedMenu 会在进场/横滑时拖垮帧预算。
        // UnifiedMenu 仍以非零 anchor 才 publish，首帧 zero 不会丢长按。
        if (shouldComposeTagChipMenu(isLongPressed)) {
            UnifiedMenu(
                expanded = true,
                onDismissRequest = onDismissMenu,
            ) {
                UnifiedMenuItem(
                    text = { DisplayText("隐藏标签") },
                    cliId = "settings.topic.hidden.add.$tag",
                    leadingIcon = {
                        Icon(
                            Icons.Default.VisibilityOff,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = LocalContentColor.current,
                        )
                    },
                    onClick = onHideTag,
                )
                UnifiedMenuItem(
                    text = { DisplayText("重命名") },
                    cliId = "settings.topic.rename.$tag",
                    leadingIcon = {
                        Icon(
                            Icons.Default.Edit,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = LocalContentColor.current,
                        )
                    },
                    onClick = onRenameTag,
                )
                UnifiedMenuItem(
                    text = { DisplayText("修改归属主题") },
                    cliId = "settings.topic.merge.$tag",
                    leadingIcon = {
                        Icon(
                            Icons.Default.SwapHoriz,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = LocalContentColor.current,
                        )
                    },
                    onClick = onReassignTag,
                )
            }
        }
    }
}

/**
 * 关注主题页标签区：按行分页 [FlowRow] + [TagChipWithMenu]，与添加标签面板分页逻辑一致。
 * 自身不做高度动画：宿主须包 [UnifiedAnimateUnclippedContentHeight]（横滑跟高当帧到位、其余变化过渡），
 * 内外各套一层会互相追赶、拖慢过渡。
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun TopicTagChipWithMenuGrid(
    tags: List<String>,
    selectedTags: Set<String>,
    tagMentionCounts: Map<String, Int>,
    longPressedTag: String?,
    modifier: Modifier = Modifier,
    /** 分页横滑导致高度跟手时为 true，供下方资讯卡关掉 placement 弹簧。 */
    onPageHeightMotion: (Boolean) -> Unit = {},
    onTagToggle: (String) -> Unit,
    onTagLongClick: (String) -> Unit,
    onDismissMenu: () -> Unit,
    onHideTag: (String) -> Unit,
    onRenameTag: (String) -> Unit,
    onReassignTag: (String) -> Unit,
) {
    if (tags.isEmpty()) return
    val density = LocalDensity.current
    UnifiedInteractiveChromeClipEscapeHost(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer { clip = false },
    ) {
    ProvideDenseTagAppearMotionHold {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val labelStyle = MaterialTheme.typography.labelLarge
        val trailingStyle = MaterialTheme.typography.bodySmall
        val contentWidthPx = (constraints.maxWidth - with(density) { 32.dp.roundToPx() }).toFloat().coerceAtLeast(0f)
        val tagPages = remember(tags, contentWidthPx) {
            paginateTagsByMaxRows(
                tags = tags,
                containerWidthPx = contentWidthPx,
                density = density,
                maxRows = 5,
                trailingTextProvider = { tag ->
                    tagMentionCounts[tag]?.takeIf { it > 0 }?.let { " +$it" }
                },
            )
        }
        SideEffect {
            TagPaginationStore.referenceContentWidthPx = contentWidthPx
            TagPaginationStore.cachedPages = tagPages
            TagPaginationStore.cachedTags = tags
        }
        val tagPagerState = rememberPagerState(pageCount = { tagPages.size })
        val currentOnPageHeightMotion by rememberUpdatedState(onPageHeightMotion)
        LaunchedEffect(tagPagerState) {
            try {
                snapshotFlow { tagPagerState.unifiedPagerHeightInMotion() }
                    .collect { currentOnPageHeightMotion(it) }
            } finally {
                currentOnPageHeightMotion(false)
            }
        }
        val safeCurrentPage = tagPagerState.currentPage.coerceIn(
            0,
            (tagPages.size - 1).coerceAtLeast(0),
        )
        LaunchedEffect(tagPages.size) {
            val lastIndex = (tagPages.size - 1).coerceAtLeast(0)
            if (tagPagerState.currentPage > lastIndex) {
                tagPagerState.scrollToPage(lastIndex)
            }
        }
        if (tagPages.size > 1) {
            Column(modifier = Modifier.fillMaxWidth()) {
                UnifiedHorizontalPager(
                    state = tagPagerState,
                    modifier = Modifier.fillMaxWidth().graphicsLayer { clip = false },
                    parentHorizontalPadding = 0.dp,
                    beyondViewportPageCount = DenseTagPagerBeyondViewportPageCount,
                    // 与首页摘要分页同一套：高度按当前页插值，指示器与下方列表同一帧位移。
                    heightFollowsCurrentPage = true,
                    followHeightClipVerticalOverflow = DenseTagPagerShadowClipOverflow,
                ) { pageIndex ->
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer { clip = false }
                            .denseTagFlowContentSize(paged = true),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        tagPages.getOrElse(pageIndex) { emptyList() }.forEach { tag ->
                            key(tag) {
                                DenseTagItemHost {
                                    TagChipWithMenu(
                                        tag = tag,
                                        isSelected = selectedTags.contains(tag),
                                        trailingCount = tagMentionCounts[tag]?.takeIf { it > 0 },
                                        isLongPressed = longPressedTag == tag,
                                        onToggle = { onTagToggle(tag) },
                                        onLongClick = { onTagLongClick(tag) },
                                        onDismissMenu = onDismissMenu,
                                        onHideTag = { onHideTag(tag) },
                                        onRenameTag = { onRenameTag(tag) },
                                        onReassignTag = { onReassignTag(tag) },
                                    )
                                }
                            }
                        }
                    }
                }
                UnifiedPagerIndicator(
                    pageCount = tagPages.size,
                    currentPage = safeCurrentPage,
                    pagerState = tagPagerState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 24.dp, bottom = 8.dp),
                )
            }
        } else {
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .graphicsLayer { clip = false },
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                tags.forEach { tag ->
                    key(tag) {
                        DenseTagItemHost {
                            TagChipWithMenu(
                                tag = tag,
                                isSelected = selectedTags.contains(tag),
                                trailingCount = tagMentionCounts[tag]?.takeIf { it > 0 },
                                isLongPressed = longPressedTag == tag,
                                onToggle = { onTagToggle(tag) },
                                onLongClick = { onTagLongClick(tag) },
                                onDismissMenu = onDismissMenu,
                                onHideTag = { onHideTag(tag) },
                                onRenameTag = { onRenameTag(tag) },
                                onReassignTag = { onReassignTag(tag) },
                            )
                        }
                    }
                }
            }
        }
    }
    }
    }
}
