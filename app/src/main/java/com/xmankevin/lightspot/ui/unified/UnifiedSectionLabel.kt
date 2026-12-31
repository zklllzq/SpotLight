package com.xmankevin.lightspot.ui.unified
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import com.xmankevin.lightspot.ui.unified.display.DisplayAnnotatedText
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import com.xmankevin.lightspot.ui.unified.display.displayCopyForUi
import com.xmankevin.lightspot.util.display.DisplayTextKind
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xmankevin.lightspot.ui.unified.observe.screenControl
import com.xmankevin.lightspot.ui.unified.observe.unifiedHitIf

/** 组标签与组内第一张卡片之间的垂直间距，与规范一致。 */
internal val SectionLabelSpacingBelow = 6.dp

/**
 * 卡片组之间的标准间距：上一个卡片组底部到下一个组标签顶部 padding 之间的距离。
 * 仅在 Column / ScrollColumn 等非 Lazy 布局中使用；LazyColumn 中由 [UnifiedSectionLabelSpacerItem] 承担组间距。
 */
val SectionGroupGap = 16.dp

/**
 * 统一卡片组标签：字体 titleSmall、加粗，颜色与卡片内描述文字一致（onSurfaceVariant）。
 * 与卡片左对齐时多 8dp 间距；与组内第一张卡片的垂直间距为 [SectionLabelSpacingBelow]（6.dp），由组件内 bottom 保证。
 *
 * **组间距规范**（非 Lazy 布局）：
 * - [isFirstSection] = true（默认）：顶部仅保留 8dp 内间距，适用于页面第一个组标签或 LazyColumn 场景（由 [UnifiedSectionLabelSpacerItem] 控制组间距）。
 * - [isFirstSection] = false：顶部自动包含 [SectionGroupGap]（16dp）+ 8dp 内间距 = 24dp，替代手动 Spacer，
 *   确保所有卡片组之间间距统一。调用方无需在组标签前手动添加 Spacer。
 */
@Composable
fun UnifiedSectionLabel(
    text: String,
    modifier: Modifier = Modifier,
    isFirstSection: Boolean = true
) {
    val topPad = if (isFirstSection) 8.dp else SectionGroupGap + 8.dp
    DisplayText(
        text = text,
        kind = DisplayTextKind.Subtitle,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(top = topPad, bottom = SectionLabelSpacingBelow),
    )
}

/** 组标签与组内第一张卡片之间的分隔在列表中的标准高度，与 [UnifiedSectionLabelSpacerItem] 一致。 */
internal val SectionLabelSpacerHeightInList = 12.dp

/**
 * Lazy 列表中的统一组标签项：使用 [UnifiedSectionLabel] 的样式与间距。
 * 在 LazyColumn/LazyVerticalGrid 的 `item { }` 内调用时，必须传入
 * `Modifier.fillMaxWidth().animateItem(placementSpec = ListItemPlacementAnimationSpec)`，以纳入列表位移动画。
 *
 * @param trailingText 可选；右侧文字按钮文案（如「刷新」），与组标签同字号/字重，右侧与屏幕间距与组标签左侧间距一致（8.dp）
 * @param trailingIcon 可选；[trailingText] 非空且非 [showTrailingLoading] 时显示在文字左侧的表意图标，缩小尺寸以避免撑高组标签
 * @param onTrailingClick 可选；[trailingText] 非空且非 [showTrailingLoading] 时点击右侧文字触发的回调
 * @param showTrailingLoading 为 true 时右侧显示动态 loading 图标 + [trailingText]（如「搜索中...」），不响应点击
 * @param onTitleClick 可选；点击组标题（及 [titleCliId]）
 * @param leadingIcon 可选；标题文字左侧图标（如异常块提示），不改组标签 start 8.dp
 * @param leadingIconContentDescription 可选；[leadingIcon] 无障碍说明
 * @param leadingIconTint 可选；[leadingIcon] 颜色，缺省跟随组标签字色
 * @param countText 可选；标题旁篇数等说明，不是按钮。有值时与标题、跳转箭头同一段左对齐，中间用「 · 」分隔；禁止当成右侧 trailing
 * @param titleShowsJumpAffordance 为 true 时在标题文字后（同一段内）显示跳转箭头，示意标题可点
 * @param trailingMenuLoading 为 true 时右侧显示转动的刷新图标 + [trailingMenuLabel]，不打开菜单
 * 右侧文案切换（如「刷新」↔「搜索中...」）使用 [TrailingLabelTextTransitionDurationMs] 淡入淡出过渡，纳入统一组件标准。
 */
@Composable
fun UnifiedSectionLabelItem(
    text: String,
    modifier: Modifier = Modifier,
    trailingText: String? = null,
    trailingIcon: ImageVector? = null,
    onTrailingClick: (() -> Unit)? = null,
    showTrailingLoading: Boolean = false,
    onTitleClick: (() -> Unit)? = null,
    titleCliId: String? = null,
    extraTitleCliId: String? = null,
    leadingIcon: ImageVector? = null,
    leadingIconContentDescription: String? = null,
    leadingIconTint: Color? = null,
    countText: String? = null,
    titleShowsJumpAffordance: Boolean = false,
    trailingCliId: String? = null,
    trailingEnabled: Boolean = true,
    secondaryTrailingText: String? = null,
    secondaryTrailingIcon: ImageVector? = null,
    onSecondaryTrailingClick: (() -> Unit)? = null,
    secondaryTrailingCliId: String? = null,
    tertiaryTrailingText: String? = null,
    tertiaryTrailingIcon: ImageVector? = null,
    onTertiaryTrailingClick: (() -> Unit)? = null,
    tertiaryTrailingCliId: String? = null,
    trailingMenuLabel: String? = null,
    trailingMenuItems: List<UnifiedSectionLabelMenuItem> = emptyList(),
    trailingMenuSelectedId: String? = null,
    onTrailingMenuSelect: ((String) -> Unit)? = null,
    trailingMenuExpanded: Boolean? = null,
    onTrailingMenuExpandedChange: ((Boolean) -> Unit)? = null,
    trailingMenuCliId: String? = null,
    trailingMenuLoading: Boolean = false,
) {
    val titleTrigger = rememberDialogTriggerCenterHolder()
    val labelStyle = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val showTrailing = trailingText != null &&
        (onTrailingClick != null || showTrailingLoading || !trailingEnabled)
    val showSecondary = !secondaryTrailingText.isNullOrBlank() && onSecondaryTrailingClick != null
    val showTertiary = !tertiaryTrailingText.isNullOrBlank() && onTertiaryTrailingClick != null
    val showMenu = !trailingMenuLabel.isNullOrBlank() && trailingMenuItems.isNotEmpty() && onTrailingMenuSelect != null
    val showCount = !countText.isNullOrBlank()
    val useRow = showTrailing || showSecondary || showTertiary || showMenu || showCount || onTitleClick != null || leadingIcon != null
    if (!useRow) {
        UnifiedSectionLabel(text = text, modifier = modifier.padding(start = 8.dp))
        return
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = SectionLabelSpacingBelow),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .padding(start = 8.dp)
                .unifiedHitIf(titleCliId)
                .unifiedHitIf(extraTitleCliId)
                .then(
                    if (onTitleClick != null) {
                        Modifier
                            .trackDialogTriggerCenter(titleTrigger)
                            .clickable {
                                titleTrigger.captureForDialog()
                                onTitleClick()
                            }
                    } else {
                        Modifier
                    },
                ),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = leadingIconContentDescription,
                    tint = leadingIconTint ?: labelColor,
                    modifier = Modifier
                        .padding(end = 4.dp)
                        .size(16.dp),
                )
            }
            SectionLabelTitleCluster(
                text = text,
                countText = if (showCount) countText else null,
                showJumpAffordance = titleShowsJumpAffordance && onTitleClick != null,
                style = labelStyle,
                color = labelColor,
            )
        }
        if (showTrailing || showSecondary || showTertiary || showMenu) {
            Row(
                modifier = Modifier.padding(end = 8.dp),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                onTrailingMenuSelect?.let { selectMenu ->
                    if (showMenu) {
                        UnifiedSectionLabelMenuTrailing(
                            label = trailingMenuLabel.orEmpty(),
                            items = trailingMenuItems,
                            selectedId = trailingMenuSelectedId,
                            onSelect = selectMenu,
                            expanded = trailingMenuExpanded,
                            onExpandedChange = onTrailingMenuExpandedChange,
                            cliId = trailingMenuCliId,
                            loading = trailingMenuLoading,
                        )
                    }
                }
                if (showTertiary) {
                    UnifiedTextActionButton(
                        text = tertiaryTrailingText.orEmpty(),
                        onClick = { onTertiaryTrailingClick.invoke() },
                        icon = tertiaryTrailingIcon,
                        cliId = tertiaryTrailingCliId,
                    )
                }
                if (showSecondary) {
                    UnifiedTextActionButton(
                        text = secondaryTrailingText.orEmpty(),
                        onClick = { onSecondaryTrailingClick.invoke() },
                        icon = secondaryTrailingIcon,
                        cliId = secondaryTrailingCliId,
                    )
                }
                if (showTrailing) {
                    AnimatedContent(
                        targetState = Pair(trailingText, showTrailingLoading),
                        transitionSpec = {
                            (fadeIn(animationSpec = tween(TrailingLabelTextTransitionDurationMs, easing = FastOutSlowInEasing)) togetherWith
                                fadeOut(animationSpec = tween(TrailingLabelTextTransitionDurationMs, easing = FastOutSlowInEasing)))
                        },
                        label = "UnifiedSectionLabelItem_trailing"
                    ) { (currentText, loading) ->
                        UnifiedTextActionButton(
                            text = currentText.orEmpty(),
                            onClick = if (loading) { {} } else { { onTrailingClick?.invoke() } },
                            icon = trailingIcon,
                            enabled = trailingEnabled && !loading,
                            showLoading = loading,
                            cliId = trailingCliId,
                        )
                    }
                }
            }
        }
    }
}

data class UnifiedSectionLabelMenuItem(
    val id: String,
    val label: String,
    val cliId: String? = null,
)

@Composable
private fun UnifiedSectionLabelMenuTrailing(
    label: String,
    items: List<UnifiedSectionLabelMenuItem>,
    selectedId: String?,
    onSelect: (String) -> Unit,
    expanded: Boolean?,
    onExpandedChange: ((Boolean) -> Unit)?,
    cliId: String?,
    loading: Boolean,
) {
    var internalExpanded by remember { mutableStateOf(false) }
    val menuExpanded = expanded ?: internalExpanded
    fun setExpanded(next: Boolean) {
        if (expanded == null) internalExpanded = next
        onExpandedChange?.invoke(next)
    }
    if (loading) {
        val spin by rememberPullRefreshSpinDegrees()
        val color = MaterialTheme.colorScheme.primary
        Row(
            modifier = Modifier
                .screenControl(cliId, label, label)
                .unifiedHitIf(cliId)
                .padding(start = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = Icons.Default.Refresh,
                contentDescription = null,
                tint = color,
                modifier = Modifier
                    .size(16.dp)
                    .graphicsLayer { rotationZ = spin },
            )
            DisplayText(
                text = label,
                kind = DisplayTextKind.Button,
                style = MaterialTheme.typography.labelMedium,
                color = color,
            )
        }
        return
    }
    Box {
        UnifiedTextActionButton(
            text = label,
            onClick = { setExpanded(true) },
            icon = Icons.Default.FilterList,
            cliId = cliId,
        )
        UnifiedMenu(
            expanded = menuExpanded,
            onDismissRequest = { setExpanded(false) },
        ) {
            items.forEach { item ->
                UnifiedMenuItem(
                    text = {
                        DisplayText(
                            text = item.label,
                            kind = DisplayTextKind.Body,
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    },
                    onClick = {
                        onSelect(item.id)
                        setExpanded(false)
                    },
                    selected = item.id == selectedId,
                    cliId = item.cliId,
                )
            }
        }
    }
}

private const val SectionLabelJumpArrowId = "sectionLabelJump"

/**
 * 组名、篇数、跳转箭头同一段左对齐。标题可换行时篇数和箭头跟在最后一字后面，不得被 Row weight 顶到行尾。
 */
@Composable
private fun SectionLabelTitleCluster(
    text: String,
    countText: String?,
    showJumpAffordance: Boolean,
    style: TextStyle,
    color: Color,
) {
    val titleDisplay = displayCopyForUi(text, DisplayTextKind.Subtitle)
    val countDisplay = countText?.takeIf { it.isNotBlank() }?.let {
        displayCopyForUi(it, DisplayTextKind.Description)
    }
    val annotated = remember(titleDisplay, countDisplay, showJumpAffordance) {
        buildAnnotatedString {
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                append(titleDisplay)
            }
            if (countDisplay != null) {
                append(" · ")
                append(countDisplay)
            }
            if (showJumpAffordance) {
                append("\u2009")
                appendInlineContent(SectionLabelJumpArrowId, "\uFFFC")
            }
        }
    }
    val arrowSlot = 16.sp
    val inline = remember(showJumpAffordance, color, arrowSlot) {
        if (!showJumpAffordance) {
            emptyMap()
        } else {
            mapOf(
                SectionLabelJumpArrowId to InlineTextContent(
                    Placeholder(
                        width = arrowSlot,
                        height = arrowSlot,
                        placeholderVerticalAlign = PlaceholderVerticalAlign.Center,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = color,
                        modifier = Modifier.fillMaxSize(),
                    )
                },
            )
        }
    }
    DisplayAnnotatedText(
        text = annotated,
        inlineContent = inline,
        style = style.copy(fontWeight = FontWeight.Normal),
        color = color,
    )
}

/**
 * Lazy 列表中组与组之间的分隔项：与 [UnifiedSectionLabelItem] 配套使用。
 * 在 `item { }` 内调用时，必须传入
 * `Modifier.fillMaxWidth().animateItem(placementSpec = ListItemPlacementAnimationSpec)`，以纳入列表位移动画。
 */
@Composable
fun UnifiedSectionLabelSpacerItem(modifier: Modifier = Modifier) {
    Box(modifier = modifier) {
        Spacer(Modifier.height(SectionLabelSpacerHeightInList))
    }
}
