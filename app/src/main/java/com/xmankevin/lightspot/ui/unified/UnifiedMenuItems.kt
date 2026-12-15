package com.xmankevin.lightspot.ui.unified
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons

import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.ui.unified.menu.menuTopLeftFor
import com.xmankevin.lightspot.ui.unified.menu.resolveMenuCornerAlignment
import androidx.compose.material3.LocalContentColor

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.graphicsLayer
import com.xmankevin.lightspot.ui.unified.chrome.unifiedInteractiveChromeHitZonePreviewed
import com.xmankevin.lightspot.ui.unified.glass.GlassReadableForeground
import com.xmankevin.lightspot.ui.unified.hdr.LocalHdrGlassSampleSlotRegistry
import com.xmankevin.lightspot.ui.unified.chrome.unifiedInteractiveChromePanelHitZone
import com.xmankevin.lightspot.ui.unified.observe.screenControl
import com.xmankevin.lightspot.ui.unified.observe.unifiedHitIf
@Composable
fun UnifiedMenuItem(
    text: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    selected: Boolean? = null,
    useMultiSelectIcon: Boolean = false,
    /** v14810 bug8：多选场景点击不收起菜单（点外部/返回键收起）；useMultiSelectIcon=true 时自动 keepOpen。 */
    keepOpenOnClick: Boolean = false,
    enabled: Boolean = true,
    cliId: String? = null,
) {
    val isSelectionItem = selected != null || useMultiSelectIcon
    val isSelected = selected == true
    val keepOpen = keepOpenOnClick || useMultiSelectIcon
    val contentAlpha = if (enabled) 1f else 0.38f
    val itemContentColor = MaterialTheme.colorScheme.onSurface
    val hitZoneKey = remember(onClick) { Any() }
    val isPreviewed = unifiedInteractiveChromeHitZonePreviewed(hitZoneKey) && !isSelected
    val previewContentColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.62f)
    val effectiveContentColor = when {
        isPreviewed -> previewContentColor
        else -> itemContentColor
    }
    val effectiveTrailing = when {
        isSelected -> null
        else -> trailingIcon
    }
    val selectionIcon = when {
        isSelected && useMultiSelectIcon -> Icons.Default.Check
        isSelected -> Icons.Default.Circle
        else -> null
    }
    val itemActivation = LocalUnifiedMenuItemActivation.current
    val staggerSlot = LocalMenuItemStagger.current
    val staggerIndex = remember { staggerSlot?.let { slot -> slot[0]++ } ?: 0 }
    val enterAlpha = remember { Animatable(if (staggerSlot == null) 1f else 0f) }
    LaunchedEffect(staggerIndex) {
        if (staggerSlot != null) {
            enterAlpha.animateTo(
                1f,
                tween(durationMillis = 180, delayMillis = staggerIndex * MenuItemStaggerMs),
            )
        }
    }
    val dialogTriggerCenter = rememberDialogTriggerCenterHolder()
    val fallbackScreenId = remember { "menu.${hitZoneKey.hashCode()}" }
    val updatedOnClick by rememberUpdatedState(onClick)
    val activateClick: () -> Unit = {
        dialogTriggerCenter.captureForDialog()
        val activation = itemActivation
        if (activation != null && !keepOpen) {
            activation.activate { updatedOnClick() }
        } else {
            updatedOnClick()
        }
    }
    CompositionLocalProvider(LocalContentColor provides effectiveContentColor) {
        Row(
            modifier = modifier
                .then(
                    if (cliId.isNullOrBlank()) {
                        Modifier.screenControl(fallbackScreenId, "菜单项")
                    } else {
                        Modifier
                    },
                )
                .unifiedHitIf(cliId)
                .trackDialogTriggerCenter(dialogTriggerCenter)
                .fillMaxWidth()
                .heightIn(min = MenuItemMinHeight)
                .padding(horizontal = MenuItemHorizontalPadding, vertical = MenuItemVerticalPadding)
                .graphicsLayer { alpha = contentAlpha * enterAlpha.value }
                .unifiedInteractiveChromePanelHitZone(
                    key = hitZoneKey,
                    enabled = enabled,
                    onActivate = activateClick,
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Start,
        ) {
            if (isSelectionItem) {
                Box(
                    modifier = Modifier.size(GlassReadableForeground.MenuSelectionIconSizeDp.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (selectionIcon != null) {
                        Icon(
                            selectionIcon,
                            contentDescription = null,
                            modifier = Modifier.size(GlassReadableForeground.MenuSelectionIconSizeDp.dp),
                            tint = GlassReadableForeground.boost(
                                MaterialTheme.colorScheme.primary,
                                MaterialTheme.colorScheme.onSurface,
                            ),
                        )
                    }
                }
                Spacer(Modifier.size(MenuItemIconSpacing))
            }
            leadingIcon?.let { icon ->
                Box(
                    modifier = Modifier.size(24.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    icon()
                }
                Spacer(Modifier.size(MenuItemIconSpacing))
            }
            text()
            if (effectiveTrailing != null) {
                Spacer(Modifier.size(MenuItemIconSpacing))
                effectiveTrailing()
            }
        }
    }
}

internal fun shouldResetCallerSubmenuExpanded(
    primaryExpanded: Boolean,
    submenuExpanded: Boolean,
): Boolean = !primaryExpanded && submenuExpanded

/** 二级菜单 anchor 跟手更新时不应重播 enter；仅尚未可见时播放入场。 */
internal fun shouldPlaySubmenuEnterAnimation(
    submenuExpanded: Boolean,
    submenuContentVisible: Boolean,
): Boolean = submenuExpanded && !submenuContentVisible

/**
 * 带二级菜单的菜单项：二级面板由 [UnifiedMenuOverlayLayer] 与一级菜单同层绘制，
 * 经 [LocalUnifiedMenuSubmenuController] 注册，无嵌套 Popup / 无按页面分叉。
 */
@Composable
fun UnifiedMenuItemWithSubmenu(
    text: @Composable () -> Unit,
    onClick: () -> Unit,
    submenuExpanded: Boolean,
    onDismissSubmenu: () -> Unit,
    submenuContent: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    enabled: Boolean = true,
    cliId: String? = null,
) {
    val submenuController = LocalUnifiedMenuSubmenuController.current
    val overlayState = LocalUnifiedMenuOverlayState.current
    val primaryExpanded = overlayState?.entry?.expanded == true
    val updatedSubmenuContent by rememberUpdatedState(submenuContent)
    val updatedOnDismissSubmenu by rememberUpdatedState(onDismissSubmenu)
    // 同一级菜单：禁止 movableContentOf（MenuSample 源内 → overlay 采同源 = SIGSEGV）
    var anchorInWindow by remember { mutableStateOf<IntRect?>(null) }
    LaunchedEffect(primaryExpanded, submenuExpanded) {
        if (shouldResetCallerSubmenuExpanded(primaryExpanded, submenuExpanded)) {
            updatedOnDismissSubmenu()
        }
    }
    LaunchedEffect(submenuExpanded, primaryExpanded, submenuController) {
        val controller = submenuController ?: return@LaunchedEffect
        if (!submenuExpanded || !primaryExpanded) {
            controller.closeSubmenu()
        }
    }
    LaunchedEffect(submenuExpanded, primaryExpanded, anchorInWindow, submenuController) {
        val controller = submenuController ?: return@LaunchedEffect
        if (!submenuExpanded || !primaryExpanded) return@LaunchedEffect
        val anchor = anchorInWindow ?: return@LaunchedEffect
        controller.openSubmenu(anchor, { updatedOnDismissSubmenu() }) { updatedSubmenuContent() }
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .onGloballyPositioned { coordinates ->
                val anchor = coordinates.boundsInWindow().toIntRect()
                if (anchor.width <= 0 || anchor.height <= 0) return@onGloballyPositioned
                anchorInWindow = anchor
                if (submenuExpanded && overlayState?.submenuSlot?.anchor != anchor) {
                    submenuController?.updateSubmenuAnchor(anchor)
                }
            },
    ) {
        CompositionLocalProvider(
            // 一级带子项：点击只展开二级，禁止走 closeMenuThen 先收一级（否则二级永远弹不出）。
            LocalUnifiedMenuItemActivation provides UnifiedMenuItemActivation { action -> action() },
        ) {
            UnifiedMenuItem(
                text = text,
                onClick = onClick,
                leadingIcon = leadingIcon,
                trailingIcon = trailingIcon,
                enabled = enabled,
                cliId = cliId,
            )
        }
    }
}

/**
 * 统一弹出菜单：向 [UnifiedMenuOverlayState] 注册锚点与内容，由 [UnifiedMenuOverlayLayer] 统一绘制。
 * 所有页面（顶栏、文章页、播客全屏等）均使用本 API，无按挂载位置分叉的渲染路径。
 */
@Composable
fun UnifiedMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    maxHeightDp: Int = 400,
    /**
     * 在自动象限落点之上的**额外**微调偏移；默认零。
     *
     * 对齐角与「菜单↔按钮 4dp 间距」由 [resolveMenuCornerAlignment] 与 [menuTopLeftFor] 统一决定
     * （design D7），call site **不再**需要（也不得）用它表达「按钮高度 + 间距」。
     */
    popupOffset: IntOffset = IntOffset.Zero,
    contentMaxWidthDp: Int? = null,
    contentHorizontalPadding: Dp = 6.dp,
    /** 菜单底部与屏幕底边缘的最小间距（dp），避免菜单超出屏幕；0 表示不约束。 */
    bottomMarginDp: Dp = 0.dp,
    content: @Composable () -> Unit
) {
    val overlayState = LocalUnifiedMenuOverlayState.current
    var parentAnchorInWindow by remember { mutableStateOf(IntRect.Zero) }
    val owner = remember { Any() }

    // 菜单展开时拦截返回键/系统手势返回：先收起菜单并播退场动效，不直接退出当前页面。
    // UnifiedMenu 位于触发控件所在的页面子树内，BackHandler 注册晚于页面根级返回处理器，优先级更高。
    UnifiedBackHandler(enabled = expanded) {
        onDismissRequest()
    }

    if (overlayState == null) return

    // 在调用方上下文（pane 内，CompositionLocalProvider 作用域）捕获实际分割线位置，
    // 写入 overlayState 供顶层 overlay host 渲染二级菜单时定位同 pane（overlay 在 CompositionLocalProvider 外）。
    val paneSplitPxCapture = LocalLeftPaneSplitPx.current
    val splitPaneRowOriginCapture = LocalSplitPaneRowOriginWindowX.current
    val pageChromeBackdrop = resolveMenuPageBackdropCapture()
    val updatedPageChromeBackdrop by rememberUpdatedState(pageChromeBackdrop)
    val updatedHdrSlotRegistry by rememberUpdatedState(LocalHdrGlassSampleSlotRegistry.current)
    val updatedOnDismiss by rememberUpdatedState(onDismissRequest)
    val updatedContent by rememberUpdatedState(content)
    val updatedExpanded by rememberUpdatedState(expanded)
    val updatedPopupOffset by rememberUpdatedState(popupOffset)
    val updatedContainerColor by rememberUpdatedState(containerColor)
    val updatedMaxHeightDp by rememberUpdatedState(maxHeightDp)
    val updatedContentMaxWidthDp by rememberUpdatedState(contentMaxWidthDp)
    val updatedContentHorizontalPadding by rememberUpdatedState(contentHorizontalPadding)
    val updatedBottomMarginDp by rememberUpdatedState(bottomMarginDp)
    // 禁止 movableContentOf：内容若带着源内节点身份迁到根级 overlay 再采同一全页源
    // → RenderThread prepareTree 栈溢出 SIGSEGV。仅在 overlay 组合内容 lambda。

    fun publishIfReady(anchor: IntRect, allowTakeover: Boolean = false) {
        if (!shouldUnifiedMenuPublish(updatedExpanded, anchor)) {
            if (overlayState.entry?.owner === owner) {
                if (UnifiedHostHookStore.debugDiagnostics) {
                    Log.d(
                        "UniMenuFix",
                        "markExpanded(false) owner=$owner anchorZero=${anchor.width <= 0}",
                    )
                }
                overlayState.markExpanded(false)
            }
            return
        }
        val activeEntry = overlayState.entry
        if (activeEntry != null && activeEntry.owner !== owner && activeEntry.expanded && !allowTakeover) {
            return
        }
        overlayState.paneSplitPx = paneSplitPxCapture
        overlayState.splitPaneRowOriginWindowX = splitPaneRowOriginCapture
        val latchedSplitPaneSide = overlayState.entry
            ?.takeIf { it.owner === owner && it.menuSplitPaneSide != null }
            ?.menuSplitPaneSide
            ?: resolveMenuSplitPaneSide(
                anchorInWindow = anchor,
                leftPaneWidthPx = paneSplitPxCapture,
                rowOriginWindowX = splitPaneRowOriginCapture,
            )
        overlayState.menuSplitPaneSide = latchedSplitPaneSide
        val nextEntry = UnifiedMenuOverlayEntry(
            owner = owner,
            anchorBoundsInWindow = anchor,
            expanded = true,
            onDismissRequest = { updatedOnDismiss() },
            popupOffset = updatedPopupOffset,
            containerColor = updatedContainerColor,
            maxHeightDp = updatedMaxHeightDp,
            contentMaxWidthDp = updatedContentMaxWidthDp,
            contentHorizontalPadding = updatedContentHorizontalPadding,
            bottomMarginDp = updatedBottomMarginDp,
            modifier = modifier,
            chromeBackdrop = updatedPageChromeBackdrop,
            hdrSlotRegistry = updatedHdrSlotRegistry,
            menuSplitPaneSide = latchedSplitPaneSide,
            content = { updatedContent() },
        )
        if (shouldSkipRedundantUnifiedMenuPublish(overlayState.entry, nextEntry)) return
        if (UnifiedHostHookStore.debugDiagnostics) {
            Log.d(
                "UniMenuFix",
                "publish owner=$owner anchor=$anchor " +
                    "chromeBackdrop=${updatedPageChromeBackdrop != null}",
            )
        }
        overlayState.publish(nextEntry)
    }

    Box(
        Modifier.onGloballyPositioned { coordinates ->
            val anchor = parentAnchorBoundsInWindow(coordinates.parentLayoutCoordinates)
            parentAnchorInWindow = anchor
            // 首帧 SideEffect 时 anchor 常为 Zero；测量就绪后立即 publish，避免长按菜单丢弹。
            publishIfReady(anchor)
        },
    )

    DisposableEffect(owner) {
        overlayState.registerOwnerDismiss(owner) { updatedOnDismiss() }
        onDispose {
            overlayState.unregisterOwnerDismiss(owner)
            if (overlayState.entry?.owner === owner) {
                overlayState.markExpanded(false)
                overlayState.clear(owner)
            }
        }
    }

    var lastExpandedSnapshot by remember { mutableStateOf(false) }

    androidx.compose.runtime.SideEffect {
        val risingEdge = updatedExpanded && !lastExpandedSnapshot
        lastExpandedSnapshot = updatedExpanded
        if (!updatedExpanded) {
            if (overlayState.entry?.owner === owner) {
                overlayState.markExpanded(false)
            }
            return@SideEffect
        }
        val activeEntry = overlayState.entry
        if (activeEntry != null && activeEntry.owner !== owner && activeEntry.expanded && !risingEdge) {
            return@SideEffect
        }
        publishIfReady(parentAnchorInWindow, allowTakeover = risingEdge)
    }
}
