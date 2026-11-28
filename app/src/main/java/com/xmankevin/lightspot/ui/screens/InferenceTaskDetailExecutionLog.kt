package com.xmankevin.lightspot.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.ui.adaptive.RotationPageStatePreserver
import com.xmankevin.lightspot.ui.unified.DisplayText
import com.xmankevin.lightspot.ui.unified.ExpandableContentMotion
import com.xmankevin.lightspot.ui.unified.UnifiedCircleButton
import com.xmankevin.lightspot.util.display.DisplayTextKind

/**
 * 执行日志单一内容框：收起显示摘要，展开显示元数据 + 硬件环境 + log 正文；
 * 高度动画与圆形展开/收起按钮对齐 [ExpandableContentMotion] / 资讯摘要卡。
 */
@Composable
internal fun InferenceExecutionLogExpandable(
    summaryText: String,
    detailText: String,
    expandedStateKey: String,
    modifier: Modifier = Modifier,
) {
    // 竖屏 overlay / 横屏右栏互斥 remount：须走进程级 Preserver，禁止只靠 rememberSaveable
    val logPreserveKey = remember(expandedStateKey) { "exec_log:$expandedStateKey" }
    val logPageState = remember(logPreserveKey) {
        RotationPageStatePreserver.stateFor(logPreserveKey)
    }
    var expanded by remember(logPreserveKey) { mutableStateOf(logPageState.expanded) }
    LaunchedEffect(logPreserveKey) {
        expanded = logPageState.expanded
    }
    val setLogExpanded: (Boolean) -> Unit = { next ->
        expanded = next
        logPageState.expanded = next
    }
    val canExpand = detailText.isNotBlank()
    val density = LocalDensity.current
    var collapsedHeightPx by remember { mutableIntStateOf(0) }
    var expandedHeightPx by remember { mutableIntStateOf(0) }
    var heightAnimationEnabled by remember(logPreserveKey) { mutableStateOf(false) }
    val targetHeightPx = if (expanded) {
        expandedHeightPx.coerceAtLeast(collapsedHeightPx)
    } else {
        collapsedHeightPx.coerceAtLeast(1)
    }
    val animatedHeightPx by animateIntAsState(
        targetValue = targetHeightPx,
        animationSpec = if (heightAnimationEnabled) {
            ExpandableContentMotion.heightSpec
        } else {
            tween(durationMillis = 0)
        },
        label = "inferenceLogHeight",
    )
    val expandButtonAlpha by animateFloatAsState(
        targetValue = if (!expanded && canExpand) 1f else 0f,
        animationSpec = if (heightAnimationEnabled) {
            tween(
                ExpandableContentMotion.expandButtonFadeDurationMillis,
                easing = ExpandableContentMotion.expandEasing,
            )
        } else {
            tween(durationMillis = 0)
        },
        label = "inferenceLogExpandButtonAlpha",
    )
    val borderColor = if (expanded) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    }
    val surfaceColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.1f)
    val buttonContainer = ExpandableContentMotion.expandButtonContainerColor()
    val buttonBorder = ExpandableContentMotion.expandButtonBorderColor()
    val iconTint = MaterialTheme.colorScheme.onSurface
    val buttonAvoidPadding = ExpandableContentMotion.expandButtonAvoidEndPadding

    SubcomposeLayout(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer { clip = true },
    ) { constraints ->
        val collapsedPlaceable = subcompose("collapsedMeasure") {
            InferenceExecutionLogContentBox(
                summaryText = summaryText,
                detailText = detailText,
                isExpanded = false,
                canExpand = canExpand,
                onExpandedChange = { setLogExpanded(it) },
                expandButtonAlpha = 1f,
                borderColor = borderColor,
                surfaceColor = surfaceColor,
                buttonContainer = buttonContainer,
                buttonBorder = buttonBorder,
                iconTint = iconTint,
                buttonAvoidPadding = buttonAvoidPadding,
            )
        }.first().measure(constraints.copy(maxHeight = Int.MAX_VALUE))
        if (collapsedPlaceable.height != collapsedHeightPx) {
            collapsedHeightPx = collapsedPlaceable.height
        }
        val collapsedPx = collapsedHeightPx
        val expandedPlaceable = subcompose("expanded") {
            InferenceExecutionLogContentBox(
                summaryText = summaryText,
                detailText = detailText,
                isExpanded = true,
                canExpand = canExpand,
                onExpandedChange = { setLogExpanded(it) },
                expandButtonAlpha = 1f,
                borderColor = borderColor,
                surfaceColor = surfaceColor,
                buttonContainer = buttonContainer,
                buttonBorder = buttonBorder,
                iconTint = iconTint,
                buttonAvoidPadding = buttonAvoidPadding,
            )
        }.first().measure(constraints.copy(maxHeight = Int.MAX_VALUE))
        if (expandedPlaceable.height != expandedHeightPx) {
            expandedHeightPx = expandedPlaceable.height.coerceAtLeast(collapsedPx)
        }
        val mainPlaceable = subcompose("main") {
            InferenceExecutionLogContentBox(
                summaryText = summaryText,
                detailText = detailText,
                isExpanded = expanded,
                canExpand = canExpand,
                onExpandedChange = { next ->
                    heightAnimationEnabled = true
                    setLogExpanded(next)
                },
                expandButtonAlpha = expandButtonAlpha,
                borderColor = borderColor,
                surfaceColor = surfaceColor,
                buttonContainer = buttonContainer,
                buttonBorder = buttonBorder,
                iconTint = iconTint,
                buttonAvoidPadding = buttonAvoidPadding,
            )
        }.first().measure(constraints.copy(maxHeight = Int.MAX_VALUE))
        // remount 首帧 animated 目标可能仍为 0（state 高度未写入），须直接用 placeable 高度，否则展开态被 clip 成「收起」
        val layoutHeight = if (heightAnimationEnabled) {
            animatedHeightPx.coerceAtLeast(1)
        } else if (expanded) {
            expandedPlaceable.height.coerceAtLeast(1)
        } else {
            collapsedPlaceable.height.coerceAtLeast(1)
        }
        layout(constraints.maxWidth, layoutHeight) {
            mainPlaceable.place(0, 0)
        }
    }
}

@Composable
private fun InferenceExecutionLogContentBox(
    summaryText: String,
    detailText: String,
    isExpanded: Boolean,
    canExpand: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    expandButtonAlpha: Float,
    borderColor: androidx.compose.ui.graphics.Color,
    surfaceColor: androidx.compose.ui.graphics.Color,
    buttonContainer: androidx.compose.ui.graphics.Color,
    buttonBorder: androidx.compose.ui.graphics.Color,
    iconTint: androidx.compose.ui.graphics.Color,
    buttonAvoidPadding: androidx.compose.ui.unit.Dp,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .wrapContentHeight()
            .clip(RoundedCornerShape(12.dp))
            .background(surfaceColor)
            .border(1.dp, borderColor, RoundedCornerShape(12.dp))
            .padding(8.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (!isExpanded) {
                DisplayText(
                    text = summaryText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (canExpand) Modifier.padding(end = buttonAvoidPadding) else Modifier,
                        ),
                )
            } else {
                DisplayText(
                    text = detailText,
                    kind = DisplayTextKind.Raw,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace,
                        lineHeight = MaterialTheme.typography.bodySmall.lineHeight,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            end = ExpandableContentMotion.expandButtonInset,
                            bottom = ExpandableContentMotion.expandButtonInset,
                        ),
                    horizontalArrangement = Arrangement.End,
                ) {
                    UnifiedCircleButton(
                        onClick = { onExpandedChange(false) },
                        icon = Icons.Default.ExpandMore,
                        contentDescription = "收起",
                        containerColor = buttonContainer,
                        borderColor = buttonBorder,
                        iconTint = iconTint,
                        iconRotationZ = 180f,
                        useShadow = false,
                        cliId = "settings.inference.collapse",
                    )
                }
            }
        }
        if (!isExpanded && canExpand) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(),
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(
                            top = ExpandableContentMotion.expandButtonInset,
                            end = ExpandableContentMotion.expandButtonInset,
                        )
                        .graphicsLayer { alpha = expandButtonAlpha },
                ) {
                    UnifiedCircleButton(
                        onClick = { onExpandedChange(true) },
                        icon = Icons.Default.ExpandMore,
                        contentDescription = "展开",
                        containerColor = buttonContainer,
                        borderColor = buttonBorder,
                        iconTint = iconTint,
                        useShadow = false,
                        cliId = "settings.inference.expand",
                    )
                }
            }
        }
    }
}
