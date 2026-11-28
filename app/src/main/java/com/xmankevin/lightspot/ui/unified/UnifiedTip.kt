package com.xmankevin.lightspot.ui.unified
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.xmankevin.lightspot.ui.unified.display.displayCopyForUi
import com.xmankevin.lightspot.util.display.DisplayTextKind
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import com.xmankevin.lightspot.ui.unified.chrome.GradientCardChromeFrostedBackground
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeGlowReleaseMs
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeHost
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeOverlays
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeProfile
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeState
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeTouchOverlay
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedTipChromeTuning
import com.xmankevin.lightspot.ui.unified.chrome.gradientCardFrostedScrimAlpha
import com.xmankevin.lightspot.ui.unified.chrome.rememberUnifiedInteractiveChromeLayout
import com.xmankevin.lightspot.ui.unified.chrome.rememberUnifiedInteractiveChromeState
import com.xmankevin.lightspot.ui.unified.chrome.resolveSpec
import com.xmankevin.lightspot.ui.unified.chrome.trackUnifiedInteractiveChromeLayout
import com.xmankevin.lightspot.ui.unified.observe.unifiedHitIf
/**
 * 统一提示条右侧区域：由 [UnifiedTip] 单点渲染，禁止各调用方自维护 Close/Arrow/Loading 分支样式。
 */
sealed interface UnifiedTipTrailing {
    /** 无右侧控件（信息态常驻提示等）。 */
    data object None : UnifiedTipTrailing

    /** 可跳转提示：右侧导航箭头。 */
    data object NavigateArrow : UnifiedTipTrailing

    /** 进行中：右侧转圈。 */
    data object Loading : UnifiedTipTrailing

    /** 独立右侧操作（如「执行」），与整行 [UnifiedTip.onClick] 并存。 */
    data class IconAction(
        val icon: ImageVector,
        val contentDescription: String,
        val onClick: () -> Unit,
        val cliId: String? = null,
    ) : UnifiedTipTrailing

    /**
     * 状态指示（Loading / 展开箭头等）+ 关闭：可 dismiss 的 tip。
     * [status] 仅允许 [None] / [Loading] / [IconAction] / [NavigateArrow]，禁止再嵌套本类型。
     */
    data class StatusAndDismiss(
        val status: UnifiedTipTrailing = None,
        val onDismiss: () -> Unit,
        val dismissContentDescription: String = "关闭",
        val dismissCliId: String? = null,
    ) : UnifiedTipTrailing
}

/**
 * [UnifiedTip] 视觉外观：默认列表态 vs 渐变摘要/分流卡 frosted（与按钮/标签同链）。
 */
enum class UnifiedTipAppearance {
    /**
     * 列表/设置/内容页：相对页面背景高对比实色 tip（不透毛玻璃采页底）。
     * 亮色用偏暗 surfaceDim；暗色抬到明显浅灰；描边用 onSurface / 白半透明。
     */
    Default,

    /**
     * AI 摘要/分流渐变卡：方案 C 材质 frosted 底 + 白字，
     * 与 [rememberGradientCardButtonChrome] / [UnifiedSelectableTagAppearance.GradientCardFrosted] 对齐。
     * 视觉独立，不跟 Default 对比度调整。
     */
    GradientCardFrosted,
}

private val TipShape = RoundedCornerShape(12.dp)

/**
 * 可展开 tip：从按压形变态切入展开面板时，短时保留 OuterTransform，
 * 与面板 [UnifiedEnterTransition] 并行；光晕消散另跟 [UnifiedInteractiveChromeGlowReleaseMs]。
 */
private const val UnifiedTipExpandChromeSettleMs: Int = 360

/** 可展开 tip：收起后面板 [UnifiedExitTransition] 后再恢复 tip 缘光，避免壳背景硬闪。 */
private val UnifiedTipCollapseChromeRestoreMs: Int = UnifiedContentFadeDurationMs

/** 可展开 tip 的 chrome 门控（系统级；业务只传 [UnifiedTip.contentExpanded]）。 */
private data class UnifiedTipExpandableChromeGates(
    val touchActive: Boolean,
    val transformActive: Boolean,
    val overlayActive: Boolean,
    val hostActive: Boolean,
)

/**
 * 可展开 tip 收起↔展开的统一 chrome 门控：
 * - **收起（tip）**：可按压形变 / 光效；
 * - **展开（面板）**：关 tip 按压；光晕须在已展开区域内播完消散；
 * - **收起恢复**：等面板退出后再开 tip 缘光。
 */
@Composable
private fun rememberUnifiedTipExpandableChromeGates(
    clickable: Boolean,
    contentExpanded: Boolean,
    pressState: UnifiedInteractiveChromeState,
): UnifiedTipExpandableChromeGates {
    var transformLatched by remember { mutableStateOf(true) }
    var tipChromeVisual by remember { mutableStateOf(true) }
    LaunchedEffect(contentExpanded) {
        if (contentExpanded) {
            tipChromeVisual = true
            delay(UnifiedTipExpandChromeSettleMs.toLong())
            transformLatched = false
            withTimeoutOrNull(UnifiedInteractiveChromeGlowReleaseMs.toLong() + 120L) {
                while (pressState.releaseAnimProgress >= 0f) {
                    delay(16)
                }
            }
            tipChromeVisual = false
        } else {
            transformLatched = false
            tipChromeVisual = false
            delay(UnifiedTipCollapseChromeRestoreMs.toLong())
            transformLatched = true
            tipChromeVisual = true
        }
    }
    val releaseGlowActive = pressState.releaseAnimProgress >= 0f
    val touchActive = clickable && !contentExpanded
    val transformActive = clickable && transformLatched
    val overlayActive = transformActive || tipChromeVisual || releaseGlowActive
    return UnifiedTipExpandableChromeGates(
        touchActive = touchActive,
        transformActive = transformActive,
        overlayActive = overlayActive,
        hostActive = touchActive || overlayActive,
    )
}

/**
 * 统一提示条（系统级）。
 *
 * ## 两种形态
 * - **横幅 tip**：仅标题行；[onClick] 非空时走 [UnifiedInteractiveChromeHost] 按压形变/光效。
 * - **可展开 tip**（通用能力）：提供 [belowContent] + 由调用方同步的 [contentExpanded]。
 *   收起=可按压 tip；展开=同壳面板（无 tip 按压）。收起↔展开的 transform 回弹、光晕消散、scrim
 *   过渡均由本组件统一处理——**业务方只喂文案/槽位/expanded 布尔，勿再自管 chrome settle**。
 *
 * ## 可展开用法（业务示例）
 * ```
 * var expanded by remember { mutableStateOf(false) }
 * UnifiedTip(
 *   text = title,
 *   onClick = { expanded = !expanded },
 *   contentExpanded = expanded,
 *   belowContent = {
 *     UnifiedAnimatedVisibility(visible = expanded) { /* 同壳详情 */ }
 *   },
 * )
 * ```
 */
@Composable
fun UnifiedTip(
    text: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
    icon: ImageVector? = Icons.Default.Schedule,
    trailing: UnifiedTipTrailing = if (onClick != null) {
        UnifiedTipTrailing.NavigateArrow
    } else {
        UnifiedTipTrailing.None
    },
    /** 文案最大行数；长文案可传 2。 */
    maxLines: Int = Int.MAX_VALUE,
    appearance: UnifiedTipAppearance = UnifiedTipAppearance.Default,
    /**
     * 可展开 tip：标题行下方同壳内容。调用方用 [UnifiedAnimatedVisibility] 与 [contentExpanded] 同步显隐。
     */
    belowContent: (@Composable ColumnScope.() -> Unit)? = null,
    /**
     * 可展开 tip：`false`=收起 tip 态（可按压 chrome）；`true`=已展开面板态（关 tip 按压，保留同壳详情）。
     * 须与 [belowContent] 内显隐一致；过渡动画由本组件统一驱动。
     */
    contentExpanded: Boolean = false,
    cliId: String? = null,
) {
    val clickable = onClick != null
    val scheme = MaterialTheme.colorScheme
    val onGradient = appearance == UnifiedTipAppearance.GradientCardFrosted
    // Default：强制实色 + 相对页底拉开明度（毛玻璃会采页底导致「几乎看不见」）。
    // GradientCardFrosted（含 AI 分流卡异常提醒）保持白字 + frosted，不改。
    val contentColor = if (onGradient) Color.White else scheme.onSurface
    val accentTint = if (onGradient) Color.White else scheme.primary
    val darkTheme = isSystemInDarkTheme()
    val tipSurface = if (onGradient) {
        scheme.surfaceContainerHigh
    } else if (darkTheme) {
        // 页底 #000 → tip 明显浅灰，避免再落在 24–2C 的弱台阶上。
        TipDefaultDarkSurface
    } else {
        // 页底 #F0F1F2 → tip 用 surfaceDim (#DDDEE0)，比白底/Highest 更易从灰底里分出。
        scheme.surfaceDim
    }
    val tipOutline = if (onGradient) {
        scheme.outlineVariant
    } else if (darkTheme) {
        Color.White.copy(alpha = 0.22f)
    } else {
        scheme.onSurface.copy(alpha = 0.16f)
    }
    val tipBorderWidth = if (onGradient) 1.dp else TipDefaultBorderWidth
    val resolvedClickLabel = onClickLabel ?: "打开"
    val independentTrailing = trailing.hasIndependentActions()
    val inlineTrailing = if (independentTrailing) UnifiedTipTrailing.None else trailing
    val reserveTrailing = if (independentTrailing) trailing else inlineTrailing

    val tipChromeTuning = remember {
        UnifiedTipChromeTuning.copy(disabledAlpha = 1f)
    }
    val tipSpec = remember(onGradient) {
        UnifiedInteractiveChromeProfile.MenuRow.resolveSpec(tipChromeTuning)
    }
    val pressState = rememberUnifiedInteractiveChromeState()
    val chromeLayout = rememberUnifiedInteractiveChromeLayout()
    val expandableChrome = rememberUnifiedTipExpandableChromeGates(
        clickable = clickable,
        contentExpanded = contentExpanded,
        pressState = pressState,
    )
    val tipTouchActive = expandableChrome.touchActive
    val tipTransformActive = expandableChrome.transformActive
    val tipOverlayActive = expandableChrome.overlayActive
    val tipHostActive = expandableChrome.hostActive

    val header: @Composable () -> Unit = {
        UnifiedTipHeaderRow(
            text = text,
            icon = icon,
            trailing = inlineTrailing,
            trailingReserve = reserveTrailing.trailingReserveWidth(),
            maxLines = maxLines,
            contentColor = contentColor,
            accentTint = accentTint,
        )
    }

    val enterScale = remember { androidx.compose.animation.core.Animatable(0.96f) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        enterScale.animateTo(
            1f,
            androidx.compose.animation.core.spring(
                dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy,
                stiffness = androidx.compose.animation.core.Spring.StiffnessMedium,
            ),
        )
    }
    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = enterScale.value
                scaleY = enterScale.value
            }
            .unifiedHitIf(cliId)
            .fillMaxWidth()
            .graphicsLayer { clip = false }
            .semantics {
                contentDescription = text
                if (clickable) {
                    onClick(label = resolvedClickLabel) {
                        onClick.invoke()
                        true
                    }
                }
            },
    ) {
        when {
            clickable || belowContent != null -> {
                UnifiedInteractiveChromeHost(
                    profile = UnifiedInteractiveChromeProfile.MenuRow,
                    enabled = tipHostActive,
                    onClick = { if (tipTouchActive) onClick?.invoke() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer { clip = false }
                        .trackUnifiedInteractiveChromeLayout(chromeLayout),
                    shape = TipShape,
                    onGradientChrome = onGradient,
                    tuning = tipChromeTuning,
                    state = pressState,
                    spec = tipSpec,
                    transformEnabled = tipTransformActive,
                    overlays = {
                        UnifiedInteractiveChromeOverlays(
                            state = pressState,
                            shape = TipShape,
                            spec = tipSpec,
                            enabled = tipOverlayActive,
                            onGradientChrome = onGradient,
                        )
                    },
                    touchOverlay = {
                        if (tipTouchActive) {
                            UnifiedInteractiveChromeTouchOverlay(
                                state = pressState,
                                spec = tipSpec,
                                enabled = true,
                                onClick = { onClick?.invoke() },
                                layout = chromeLayout,
                            )
                        }
                    },
                ) {
                    UnifiedTipChromeBackground(
                        onGradient = onGradient,
                        schemeSurface = tipSurface,
                        schemeOutline = tipOutline,
                        borderWidth = tipBorderWidth,
                        contentExpanded = contentExpanded,
                    )
                    Column(modifier = Modifier.fillMaxWidth()) {
                        if (contentExpanded && clickable) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(
                                        indication = null,
                                        interactionSource = remember { MutableInteractionSource() },
                                        onClick = onClick,
                                    ),
                            ) {
                                header()
                            }
                        } else {
                            header()
                        }
                        belowContent?.invoke(this)
                    }
                }
            }
            else -> {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .unifiedAntiAliasedClip(TipShape),
                ) {
                    UnifiedTipChromeBackground(
                        onGradient = onGradient,
                        schemeSurface = tipSurface,
                        schemeOutline = tipOutline,
                        borderWidth = tipBorderWidth,
                        contentExpanded = false,
                    )
                }
                header()
            }
        }
        if (independentTrailing) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .zIndex(8f)
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                UnifiedTipTrailingContent(
                    trailing = trailing,
                    contentColor = contentColor,
                    accentTint = accentTint,
                )
            }
        }
    }
}

@Composable
private fun BoxScope.UnifiedTipChromeBackground(
    onGradient: Boolean,
    schemeSurface: Color,
    schemeOutline: Color,
    borderWidth: Dp,
    contentExpanded: Boolean,
) {
    // GradientCardFrosted：仍走 frosted，展开略抬 scrim。
    // Default：强制不透明实色，禁止 UnifiedChromeGlass 采页底（否则与背景糊成一片）。
    if (onGradient) {
        val tipScrim = gradientCardFrostedScrimAlpha()
        val expandedScrim = (tipScrim + 0.06f).coerceAtMost(0.34f)
        val scrimTarget = if (contentExpanded) expandedScrim else tipScrim
        val scrim by animateFloatAsState(
            targetValue = scrimTarget,
            animationSpec = tween(
                durationMillis = UnifiedContentFadeDurationMs,
                easing = FastOutSlowInEasing,
            ),
            label = "unifiedTipScrim",
        )
        GradientCardChromeFrostedBackground(
            shape = TipShape,
            modifier = Modifier.matchParentSize(),
            scrimAlpha = scrim,
        )
    } else {
        Box(
            modifier = Modifier
                .matchParentSize()
                .unifiedAntiAliasedClipAndBorder(TipShape, borderWidth, schemeOutline)
                .background(schemeSurface, TipShape),
        )
    }
}

/** Default tip 暗色底：明显高于页底黑，且高于 surfaceContainerHighest (#2C2C2C)。 */
private val TipDefaultDarkSurface = Color(0xFF3D3D3D)

private val TipDefaultBorderWidth = 1.5.dp


@Composable
private fun UnifiedTipHeaderRow(
    text: String,
    icon: ImageVector?,
    trailing: UnifiedTipTrailing,
    trailingReserve: Dp,
    maxLines: Int,
    contentColor: Color,
    accentTint: Color,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f, fill = false),
        ) {
            icon?.let { img ->
                Icon(
                    imageVector = img,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = accentTint,
                )
            }
            Text(
                text = displayCopyForUi(text, DisplayTextKind.Description),
                style = MaterialTheme.typography.bodyMedium,
                color = contentColor,
                maxLines = maxLines,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (trailing != UnifiedTipTrailing.None) {
            UnifiedTipTrailingContent(
                trailing = trailing,
                contentColor = contentColor,
                accentTint = accentTint,
            )
        } else if (trailingReserve > 0.dp) {
            Spacer(Modifier.width(trailingReserve))
        }
    }
}

/** 条件显隐 + [UnifiedTip]；用于列表项内常驻/自动消失的信息或操作提示。 */
@Composable
fun UnifiedTipBanner(
    visible: Boolean,
    text: String,
    modifier: Modifier = Modifier,
    bottomSpacing: Dp = 0.dp,
    onClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
    icon: ImageVector? = Icons.Default.Schedule,
    trailing: UnifiedTipTrailing = if (onClick != null) {
        UnifiedTipTrailing.NavigateArrow
    } else {
        UnifiedTipTrailing.None
    },
    appearance: UnifiedTipAppearance = UnifiedTipAppearance.Default,
    cliId: String? = null,
) {
    UnifiedAnimatedVisibility(visible = visible) {
        Column(modifier = modifier.fillMaxWidth()) {
            UnifiedTip(
                text = text,
                onClick = onClick,
                onClickLabel = onClickLabel,
                icon = icon,
                trailing = trailing,
                appearance = appearance,
                cliId = cliId,
            )
            if (bottomSpacing > 0.dp) {
                Spacer(Modifier.height(bottomSpacing))
            }
        }
    }
}
