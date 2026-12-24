package com.xmankevin.lightspot.ui.unified
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.geometry.Offset
import com.xmankevin.lightspot.ui.adaptive.extendStartUnderNavigationRail
import androidx.compose.ui.layout.onGloballyPositioned
import com.xmankevin.lightspot.ui.unified.field.positionInWindowByCoordinateChain
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.xmankevin.lightspot.ui.theme.FilterBottomSpacing
import com.xmankevin.lightspot.ui.theme.contentAreaBackground
import com.xmankevin.lightspot.ui.unified.display.displayCopyForUi
import com.xmankevin.lightspot.util.display.DisplayTextKind
import com.xmankevin.lightspot.ui.unified.chrome.FrostedBarBackgroundLayer
import com.xmankevin.lightspot.ui.unified.chrome.FrostedChromeBlurRadius
import com.xmankevin.lightspot.ui.unified.chrome.LocalUnifiedInteractiveChromeRowElevate
import com.xmankevin.lightspot.ui.unified.chrome.TopBarChipRowContentPaddingHorizontal
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeClipEscapeHost
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeElevatedZIndex
import com.xmankevin.lightspot.ui.unified.chrome.topBarButtonFrostedScrimAlpha
import com.xmankevin.lightspot.ui.unified.chrome.topBarUniformScrimAlpha
import com.xmankevin.lightspot.ui.unified.glass.LiquidGlassDispatch
import com.xmankevin.lightspot.ui.unified.glass.LiquidGlassRenderMode
import com.xmankevin.lightspot.ui.unified.glass.LiquidGlassSolutionCStyle
import com.xmankevin.lightspot.ui.unified.glass.LocalPageContentBackdrop
import com.xmankevin.lightspot.ui.unified.glass.LocalTopBarBackdrop
import com.xmankevin.lightspot.ui.unified.glass.LocalTopBarButtonFrostedScrim
import com.xmankevin.lightspot.ui.unified.glass.LocalTopBarChipEdgeFadeColor
import com.xmankevin.lightspot.ui.unified.fade.LocalHideTopBarFilterStartFade
import com.xmankevin.lightspot.ui.unified.glass.TopBarSecondaryRowHazeCapture
import com.xmankevin.lightspot.ui.unified.observe.unifiedHit
/** 顶栏主题色区域底边至内部最下方内容（返回钮、搜索框、筛选 pill 行底）的统一内边距。 */
val TopBarInnerBottomPadding = FilterBottomSpacing

/** 工具栏主行（搜索/返回/更多）距 statusBar 占位区下沿的上内边距，HOME / ARTICLE / SETTINGS 共用。 */
internal val TopBarToolbarTopPadding = 4.dp

/**
 * HOME / ARTICLE / SETTINGS 主工具行：固定 [TopBarHomeSearchRowHeight]，垂直居中排布（禁止 Top/CenterStart 混用）。
 */
@Composable
private fun UnifiedTopBarPrimaryToolbarRow(
    toolbarRowStartPadding: Dp,
    toolbarBottomPadding: Dp,
    growForSubtitle: Boolean = false,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = toolbarRowStartPadding,
                top = TopBarToolbarTopPadding,
                end = TopBarToolbarEndPadding,
                bottom = toolbarBottomPadding,
            )
            .then(
                if (growForSubtitle) {
                    Modifier.heightIn(min = TopBarHomeSearchRowHeight)
                } else {
                    Modifier.height(TopBarHomeSearchRowHeight)
                },
            ),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** 顶栏主行圆形按钮 / actions 槽：40.dp，与搜索框同高；避免 [UnifiedCircleButton] 默认 48.dp 热区撑高行。 */
@Composable
internal fun TopBarToolbarIconSlot(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier.size(TopBarHomeSearchRowHeight),
        contentAlignment = Alignment.Center,
        content = content,
    )
}

/** 工具栏主行与下方横滑筛选区之间的间距。 */
internal val TopBarToolbarBottomPaddingBeforeFilter = 6.dp

/**
 * [belowToolbarContent] / [filterContent] 由 [UnifiedTopBar] 内 [TopBarSecondaryRowSlot] 统一施加的上内边距；
 * 调用方勿再重复 `.padding(top = …)`。
 */
val TopBarFilterRowTopPadding = TopBarToolbarBottomPaddingBeforeFilter

/** 顶栏横滑 chip 间距（铁律 8.dp）。 */
internal val TopBarFilterChipSpacing = 8.dp

/** 1.4.7.03 起重新激活为滚动驱动动画值（内容上划 16dp 后底板淡入）；默认 1f 兼容无 provides 调用方。 */
val LocalFrostedBackplateAlpha = compositionLocalOf { 1f }

/** 工具栏主行距屏幕（或分栏线）右缘内边距；与 [TopBarChipRowContentPaddingHorizontal] 对齐，使 actions 与下方筛选行末项右缘一致。 */
internal val TopBarToolbarEndPadding = TopBarChipRowContentPaddingHorizontal

/**
 * 设置子页内容区水平内边距（16.dp），与顶栏 [TopBarChipRowContentPaddingHorizontal] 一致。
 * **须**用于 LazyColumn 水平 [androidx.compose.foundation.layout.PaddingValues]，
 * 或 verticalScroll 内层 Column 的 `.padding(horizontal)` / 四向 `.padding(16.dp)`（随内容滚动）；
 * **禁止**包在滚动容器外 Column 上，**禁止** LazyColumn `contentPadding` 的 top/bottom（固定上下缝）。
 */
val SettingsContentPadding = TopBarChipRowContentPaddingHorizontal

/** 内容区水平内边距别名（与顶栏、chip 行冻结值相同）。 */
val ContentAreaHorizontalPadding = TopBarChipRowContentPaddingHorizontal

/** 首页搜索行高度，与 [UnifiedCircleButton] 默认 40.dp 及 ARTICLE 顶栏按钮一致。 */
val TopBarHomeSearchRowHeight = 40.dp

/** HOME 搜索行块高度（无第二行筛选/历史）：top + 行高 + [TopBarInnerBottomPadding]。 */
val TopBarHomeSearchRowBlockHeightCompact =
    TopBarToolbarTopPadding + TopBarHomeSearchRowHeight + TopBarInnerBottomPadding

/** HOME 搜索行块高度（下方接筛选/历史第二行）：top + 行高 + 工具栏与第二行间距。 */
internal val TopBarHomeSearchRowBlockHeightWithFilterGap =
    TopBarToolbarTopPadding + TopBarHomeSearchRowHeight + TopBarToolbarBottomPaddingBeforeFilter

/** 第二行筛选/历史内容区高度：上内边距 + 40.dp 行高（底边距由 [UnifiedTopBar] 统一施加）。 */
val TopBarSecondaryRowContentHeight =
    TopBarFilterRowTopPadding + TopBarHomeSearchRowHeight

@Composable
private fun TopBarSecondaryRowSlot(content: @Composable () -> Unit) {
    // 固定 40.dp 行高 + 底对齐：Capsule(40) 与较短 Tag 共用同一底缘，再加 [TopBarInnerBottomPadding]
    // （居中会让矮 Tag 多出半行空隙，底边距与筛选按钮不一致）
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { clip = false }
            .padding(top = TopBarFilterRowTopPadding)
            .height(TopBarHomeSearchRowHeight),
        contentAlignment = Alignment.BottomStart,
    ) {
        content()
    }
}

/**
 * 统一顶部栏模式
 */
enum class TopBarMode {
    /** 首页：搜索栏 + 筛选器 + 底部主题色 */
    HOME,
    /** 资讯内容页：返回 + 标题 + 更多 */
    ARTICLE,
    /** 子设置页：返回 + 标题 + 可选 actions */
    SETTINGS
}

/**
 * 统一顶部栏组件：支持三种模式（HOME / ARTICLE / SETTINGS）。
 * 底色为 frosted tint（亮白 / 暗深灰 + scrim alpha + blur），保留毛玻璃效果。
 */
@Composable
fun UnifiedTopBar(
    mode: TopBarMode,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    backCliHitId: String? = null,
    /** 替代返回箭头的图标（如 Close、收起箭头）；为 null 时若 backText 也为 null 则显示默认返回箭头 */
    backIcon: ImageVector? = null,
    /** 替代返回箭头的文字按钮（如"取消"）；backIcon 优先于 backText */
    backText: String? = null,
    /** 左侧返回/收起按钮的 contentDescription；不传时 backIcon 用「取消」、默认箭头用「返回」 */
    backContentDescription: String? = null,
    title: String? = null,
    /** 主标题下方的副标题；书房主列表用来显示累计使用时长。 */
    subtitleContent: @Composable (() -> Unit)? = null,
    searchContent: @Composable RowScope.() -> Unit = {},
    filterContent: @Composable (() -> Unit)? = null,
    filterVisible: Boolean = true,
    actions: @Composable (RowScope.() -> Unit)? = null,
    /** 自定义标题区域（如 ARTICLE 模式滚动时渐变显示标题），优先于 title */
    titleContent: @Composable (() -> Unit)? = null,
    /** 工具栏下方的额外内容区域（如 SETTINGS 模式下的主题标签行）；上/底内边距由 [UnifiedTopBar] 统一施加。 */
    belowToolbarContent: @Composable (() -> Unit)? = null,
    /** 标题区域与右侧 actions 的间距；设为 0.dp 时渐隐区可紧贴按钮左侧（如播客页要求右侧渐隐在添加按钮左侧 16dp 内） */
    titleToActionsSpacing: androidx.compose.ui.unit.Dp = 8.dp,
    /** 工具栏 Row 的 start 内边距；默认与 [TopBarChipRowContentPaddingHorizontal] 对齐，使返回钮与下方筛选行首项左缘一致。播客等页可传 0.dp，由 chip contentPadding 控 16dp。 */
    toolbarRowStartPadding: androidx.compose.ui.unit.Dp = TopBarChipRowContentPaddingHorizontal,
    /** 工具栏背景色；为 null 时走顶栏液态玻璃。传入实色会改成不透明底板。 */
    backgroundColor: Color? = null,
    /**
     * 是否在顶栏内追加 statusBar 占位高度。
     * Scaffold [topBar] 槽位已含 system bar inset 时传 `false`；首页/文章浮层 overlay 保持默认 `true`。
     */
    applyStatusBarInsets: Boolean = true,
    /** 横屏：保留 shell 上报；顶栏 frosted 始终独立绘制（1.4.7.02 移除 L 形底板）。 */
    blendWithNavigationRail: Boolean = false,
) {
    val topBarColor = backgroundColor ?: contentAreaBackground()
    val topBarScrimAlpha = topBarUniformScrimAlpha()
    val useSolutionC = backgroundColor == null &&
        LiquidGlassDispatch.resolveMode() ==
        LiquidGlassRenderMode.SolutionC
    val density = LocalDensity.current
    var chromeElevated by remember { mutableStateOf(false) }
    CompositionLocalProvider(
        LocalUnifiedInteractiveChromeRowElevate provides { next -> chromeElevated = next },
    ) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer { clip = false }
            .zIndex(if (chromeElevated) UnifiedInteractiveChromeElevatedZIndex else 0f),
    ) {
        val backplateAlpha = LocalFrostedBackplateAlpha.current
        when {
            // 顶栏在 TopBarFrostedBackdrop 的 overlay 层（采样源外）；勿 allowInsidePageSource
            useSolutionC && backplateAlpha > 0f -> {
                // 铁律：只采本栏 [LocalTopBarBackdrop]
                // 仅上扩（statusBars+blur）在玻璃层内部施加；外层 matchParentSize 保持栏高。
                // B/C：均匀 blur 20dp + 页底色均匀 scrim；无下扩/渐进。
                val statusBarTopDp = with(density) {
                    WindowInsets.statusBars.getTop(this).toDp()
                }
                val topBarBlurExtend = statusBarTopDp + FrostedChromeBlurRadius
                val topPlateOccluder = LocalLandscapeTopPlateOccluder.current
                FrostedBarBackgroundLayer(
                    barColor = topBarColor,
                    modifier = Modifier
                        .matchParentSize()
                        .then(
                            if (blendWithNavigationRail) {
                                Modifier.extendParentTopPlateIntoRail(occluders = topPlateOccluder)
                            } else {
                                Modifier
                            },
                        )
                        .graphicsLayer { clip = false; alpha = backplateAlpha },
                    scrimAlpha = topBarScrimAlpha,
                    blurRadius = FrostedChromeBlurRadius,
                    shape = RectangleShape,
                    preferTopBarBackdrop = true,
                    allowInsidePageSource = false,
                    style = LiquidGlassSolutionCStyle.TopBar,
                    backdrop = LocalTopBarBackdrop.current
                        ?: LocalPageContentBackdrop.current,
                    progressiveVisibleTopInset = topBarBlurExtend,
                    progressiveBottomFade = 0.dp,
                )
            }
            backgroundColor != null -> Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(topBarColor),
            )
        }
        CompositionLocalProvider(
            LocalTopBarChipEdgeFadeColor provides topBarColor,
            LocalTopBarButtonFrostedScrim provides topBarButtonFrostedScrimAlpha(),
        ) {
        UnifiedInteractiveChromeClipEscapeHost(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { clip = false },
        ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { clip = false },
        ) {
            if (applyStatusBarInsets) {
                Box(modifier = Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars))
            }
            when (mode) {
                TopBarMode.HOME -> {
                    val filterRowShowing = filterContent != null && filterVisible
                    UnifiedTopBarPrimaryToolbarRow(
                        toolbarRowStartPadding = TopBarChipRowContentPaddingHorizontal,
                        toolbarBottomPadding = if (filterRowShowing) {
                            TopBarToolbarBottomPaddingBeforeFilter
                        } else {
                            TopBarInnerBottomPadding
                        },
                    ) {
                        searchContent()
                    }
                    if (filterContent != null) {
                        AnimatedVisibility(
                            visible = filterVisible,
                            modifier = Modifier.graphicsLayer { clip = false },
                            enter = expandVertically(
                                animationSpec = tween(320, easing = FastOutSlowInEasing),
                                clip = false,
                            ) + fadeIn(tween(320, easing = FastOutSlowInEasing)),
                            exit = shrinkVertically(
                                animationSpec = tween(320, easing = FastOutSlowInEasing),
                                clip = false,
                            ) + fadeOut(tween(320, easing = FastOutSlowInEasing)),
                            label = "filterArea"
                        ) {
                            Column(
                                modifier = Modifier
                                    .padding(bottom = TopBarInnerBottomPadding)
                                    .graphicsLayer { clip = false },
                            ) {
                                TopBarSecondaryRowSlot {
                                    TopBarSecondaryRowHazeCapture {
                                        CompositionLocalProvider(
                                            LocalHideTopBarFilterStartFade provides blendWithNavigationRail,
                                        ) { filterContent() }
                                    }
                                }
                            }
                        }
                    }
                }
                TopBarMode.ARTICLE, TopBarMode.SETTINGS -> {
                    val toolbarBottomPadding = if (belowToolbarContent != null) {
                        TopBarToolbarBottomPaddingBeforeFilter
                    } else {
                        TopBarInnerBottomPadding
                    }
                    UnifiedTopBarPrimaryToolbarRow(
                        toolbarRowStartPadding = toolbarRowStartPadding,
                        toolbarBottomPadding = toolbarBottomPadding,
                        growForSubtitle = subtitleContent != null,
                    ) {
                        if (onBack != null) {
                            val backDesc = backContentDescription ?: when {
                                backIcon != null -> "取消"
                                backText != null -> backText
                                else -> "返回"
                            }
                            val backHit = if (backCliHitId != null) Modifier.unifiedHit(backCliHitId) else Modifier
                            TopBarToolbarIconSlot {
                                when {
                                    backIcon != null -> UnifiedCircleButton(
                                        onClick = onBack,
                                        icon = backIcon,
                                        contentDescription = backDesc,
                                        modifier = Modifier.size(TopBarHomeSearchRowHeight).then(backHit),
                                    )
                                    backText != null -> UnifiedCapsuleButton(
                                        onClick = onBack,
                                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                                        text = backText,
                                        modifier = backHit,
                                    )
                                    else -> UnifiedCircleButton(
                                        onClick = onBack,
                                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = backDesc,
                                        modifier = Modifier.size(TopBarHomeSearchRowHeight).then(backHit),
                                    )
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .heightIn(min = TopBarHomeSearchRowHeight),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                when {
                                    titleContent != null -> titleContent()
                                    title != null -> Text(
                                        displayCopyForUi(title, DisplayTextKind.Title),
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontSize = 18.sp,
                                            lineHeight = androidx.compose.ui.unit.TextUnit.Unspecified
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 4.dp),
                                        textAlign = TextAlign.Start
                                    )
                                    else -> { /* empty */ }
                                }
                                subtitleContent?.invoke()
                            }
                        }
                        Spacer(Modifier.width(titleToActionsSpacing))
                        if (actions != null) {
                            Row(
                                modifier = Modifier.height(TopBarHomeSearchRowHeight),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                actions()
                            }
                        }
                    }
                    if (belowToolbarContent != null) {
                        Column(
                            modifier = Modifier
                                .padding(bottom = TopBarInnerBottomPadding)
                                .graphicsLayer { clip = false },
                        ) {
                            TopBarSecondaryRowSlot {
                                TopBarSecondaryRowHazeCapture {
                                    CompositionLocalProvider(
                                        LocalHideTopBarFilterStartFade provides blendWithNavigationRail,
                                    ) { belowToolbarContent() }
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

@Composable
private fun Modifier.extendParentTopPlateIntoRail(
    occluders: LandscapeTopPlateOccluderStore?,
): Modifier {
    var origin by remember { mutableStateOf(Offset.Zero) }
    var hasOrigin by remember { mutableStateOf(false) }
    return this
        .extendStartUnderNavigationRail(true)
        .onGloballyPositioned {
            origin = it.positionInWindowByCoordinateChain()
            hasOrigin = true
        }
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            // 遮挡形状只在绘制阶段读：岛/播放器按压形变逐帧更新时只重画这一层，顶栏不重组。
            val island = occluders?.island
            val bead = occluders?.bead
            if (!hasOrigin || (island == null && bead == null)) return@drawWithContent
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return@drawWithContent
            val plateOrigin = origin
            val shader = UnifiedRuntimeShaderCache.get(TopPlateOccluderMaskAgsl)
            val islandShape = island ?: TopPlateOccluderNone
            shader.setFloatUniform("islandOn", if (island != null) 1f else 0f)
            shader.setFloatUniform(
                "islandCenter",
                islandShape.centerX - plateOrigin.x,
                islandShape.centerY - plateOrigin.y,
            )
            shader.setFloatUniform("islandHalf", islandShape.halfW, islandShape.halfH)
            shader.setFloatUniform("islandRadius", islandShape.radius)
            shader.setFloatUniform("islandScale", islandShape.scaleX, islandShape.scaleY)
            val beadShape = bead ?: TopPlateOccluderNone
            shader.setFloatUniform("beadOn", if (bead != null) 1f else 0f)
            shader.setFloatUniform(
                "beadCenter",
                beadShape.centerX - plateOrigin.x,
                beadShape.centerY - plateOrigin.y,
            )
            shader.setFloatUniform("beadHalf", beadShape.halfW, beadShape.halfH)
            shader.setFloatUniform("beadRadius", beadShape.radius)
            shader.setFloatUniform("beadScale", beadShape.scaleX, beadShape.scaleY)
            drawRect(ShaderBrush(shader), blendMode = BlendMode.DstIn)
        }
}

private val TopPlateOccluderNone = TopPlateOccluder(0f, 0f, 0f, 0f, 0f)
