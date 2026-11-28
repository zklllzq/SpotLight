package com.xmankevin.lightspot.ui.business.panel

import android.annotation.SuppressLint
import com.xmankevin.lightspot.ui.unified.icon.UnifiedIcon
import com.xmankevin.lightspot.ui.unified.icon.UnifiedIconSize
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.cli.cliHit
import com.xmankevin.lightspot.data.insight.store.ArticleInsight
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.ui.components.FollowTagSelectChipGrid
import com.xmankevin.lightspot.ui.components.PagedFlowTagLayout
import com.xmankevin.lightspot.ui.components.UnifiedPanelBody
import com.xmankevin.lightspot.ui.components.UnifiedPanelHeaderBar
import com.xmankevin.lightspot.ui.components.UnifiedPanelScrollMetrics
import com.xmankevin.lightspot.ui.components.rememberUnifiedPanelScrollableMaxHeight
import com.xmankevin.lightspot.ui.panel.HomeHeapIndexEntry
import com.xmankevin.lightspot.ui.business.feed.FeedCard
import com.xmankevin.lightspot.ui.screens.buildFollowTopicDisplayCounts
import com.xmankevin.lightspot.ui.screens.buildFollowTopicsOrdered
import com.xmankevin.lightspot.ui.screens.buildTagsForFollowTopic
import com.xmankevin.lightspot.ui.business.feed.rememberFeedSidecarDisplayCopy
import com.xmankevin.lightspot.ui.theme.LocalCardPanelBackground
import com.xmankevin.lightspot.ui.unified.DisplayText
import com.xmankevin.lightspot.ui.unified.ListItemPlacementAnimationSpec
import com.xmankevin.lightspot.ui.unified.LocalUnifiedCardElevatedShadow
import com.xmankevin.lightspot.ui.unified.DenseTagItemHost
import com.xmankevin.lightspot.ui.unified.ProvideDenseTagAppearMotionHold
import com.xmankevin.lightspot.ui.unified.UnifiedTag
import com.xmankevin.lightspot.ui.unified.UnifiedTagSize
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedChromeProfile
import com.xmankevin.lightspot.ui.unified.UnifiedCapsuleButton
import com.xmankevin.lightspot.ui.unified.UnifiedCard
import com.xmankevin.lightspot.ui.unified.UnifiedCardRow
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeClipEscapeHost
import com.xmankevin.lightspot.ui.unified.UnifiedMenu
import com.xmankevin.lightspot.ui.unified.UnifiedMenuItem
import com.xmankevin.lightspot.ui.unified.fade.UnifiedPanelLazyColumnWithFadeEdge
import com.xmankevin.lightspot.ui.unified.fade.UnifiedPanelScrollWithFadeEdge
import com.xmankevin.lightspot.ui.unified.UnifiedSectionLabel
import com.xmankevin.lightspot.ui.unified.UnifiedSelectableLargeTag
import com.xmankevin.lightspot.ui.unified.denseTagFlowContentSize
import com.xmankevin.lightspot.ui.unified.groupPositionOf
import com.xmankevin.lightspot.ui.unified.chrome.performUnifiedMenuOpenHaptic
import com.xmankevin.lightspot.ui.unified.shouldComposeTagChipMenu
import com.xmankevin.lightspot.util.display.DisplayTextKind
// ── 全局面板宿主：选择标签 / 选择资讯 / 已隐藏标签 统一入口 ─────────────────────────────────────

/** 已隐藏标签面板：数据由 [PanelCoordinatorViewModel] 提供；空集时展示「暂无隐藏的标签」，不自动收起。 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun HiddenTagsPanelContent(
    hiddenTags: Set<String>?,
    onUnhideTag: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var longPressedTag by remember { mutableStateOf<String?>(null) }
    val scrollableMaxHeight = rememberUnifiedPanelScrollableMaxHeight(
        UnifiedPanelScrollMetrics.hiddenTagsHeaderFixedHeight(),
    )
    val tagScrollState = rememberScrollState()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 16.dp),
    ) {
        UnifiedPanelHeaderBar(
            title = "已隐藏的标签",
            leftAction = {
                UnifiedCapsuleButton(
                    onClick = onClose,
                    icon = Icons.Default.Close,
                    text = "关闭",
                    cliId = "panel.hidden_tags.close",
                )
            },
        )
        UnifiedPanelBody {
        Spacer(Modifier.height(8.dp))
        Text(
            text = "长按标签选择「取消隐藏」。单击不会恢复，避免误触。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        Spacer(Modifier.height(16.dp))
        val tagsSnapshot = hiddenTags
        when {
            tagsSnapshot == null -> {
                Text(
                    text = "加载中⋯",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
            tagsSnapshot.isEmpty() -> {
                Text(
                    text = "暂无隐藏的标签",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
            else -> {
                // Host 必须在 clipToBounds 的 Scroll 渐隐区之外，与「选择主题或标签」一致，避免长按形变被左右裁切
                UnifiedInteractiveChromeClipEscapeHost(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer { clip = false },
                ) {
                ProvideDenseTagAppearMotionHold {
                UnifiedPanelScrollWithFadeEdge(
                    scrollState = tagScrollState,
                    scrollableMaxHeight = scrollableMaxHeight,
                ) {
                    val context = androidx.compose.ui.platform.LocalContext.current
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .graphicsLayer { clip = false }
                            .denseTagFlowContentSize(paged = false),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        tagsSnapshot.sorted().forEach { tag ->
                        key(tag) {
                            DenseTagItemHost {
                            Box {
                                UnifiedTag(
                                    text = tag,
                                    size = UnifiedTagSize.Large,
                                    containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                                    chromeProfile = UnifiedChromeProfile.DenseTag,
                                    cliId = "panel.hidden_tags.item.$tag",
                                    onLongClick = {
                                        performUnifiedMenuOpenHaptic(context)
                                        longPressedTag = tag
                                    },
                                )
                                if (shouldComposeTagChipMenu(longPressedTag == tag)) {
                                    UnifiedMenu(
                                        expanded = true,
                                        onDismissRequest = { longPressedTag = null },
                                    ) {
                                        UnifiedMenuItem(
                                            text = { DisplayText("取消隐藏") },
                                            cliId = "panel.hidden_tags.unhide.$tag",
                                            leadingIcon = {
                                                UnifiedIcon(
                                                    Icons.Default.VisibilityOff,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onSurface,
                                                    size = UnifiedIconSize.Dp20,
                                                )
                                            },
                                            // UnifiedMenuItem 会先 dismiss 再延后执行：勿在此同步改列表
                                            onClick = { onUnhideTag(tag) },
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
                }
            }
        }
        }
    }
}
