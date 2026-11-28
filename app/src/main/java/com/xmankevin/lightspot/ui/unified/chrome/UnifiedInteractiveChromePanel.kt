package com.xmankevin.lightspot.ui.unified.chrome
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.zIndex

/**
 * frosted **底板**级 chrome：形变/缘光/光晕作用在整个面板；子项经 [unifiedInteractiveChromePanelHitZone] 注册热区，
 * 手指在底板内滑到热区时预选中并振动，松手时触发对应动作。
 *
 * 默认绘制顺序：[background] → [content] → chrome overlays（光晕须盖住 TAB 图标）。
 * [overlaysBehindContent] 为 true 时 overlays 改到 content 之下，避免按下放大的底栏岛
 * 透过滑块看到外条 64dp 顶/底缘光虚边。
 */
@Composable
fun UnifiedInteractiveChromePanelHost(
    modifier: Modifier = Modifier,
    shape: Shape,
    tuning: UnifiedInteractiveChromeTuning,
    enabled: Boolean = true,
    onGradientChrome: Boolean = false,
    /** 非 null 时在形变层内侧绘制浮动阴影，使阴影随 [unifiedInteractiveChromeOuterTransform] 位移/缩放。 */
    shadowElevation: Dp? = null,
    /** 阴影高度随宿主弹出动画的倍率；只在图层阶段读，宿主动画期间面板内容不重组。 */
    shadowElevationScale: () -> Float = FullyVisibleHostAlpha,
    /**
     * true：缘光/光晕画在 [content] 之下。底栏有 Catalog 岛时须打开，
     * 岛 layerBlock 78/56 放大后才能盖住外条上下缘，而不是把缘光叠在滑块上。
     */
    overlaysBehindContent: Boolean = false,
    /**
     * 内容 / 缘光 / 光晕的 Compose 形变。菜单弹出缩放时玻璃须自行走 Kyant layerBlock inverse，
     * 禁止把背板包进本层（外层 graphicsLayer 会带坏 Backdrop 采样）。
     */
    contentLayerBlock: (GraphicsLayerScope.() -> Unit)? = null,
    /** 菜单等滚动容器置 true：主手势为滚动时松手不触发选中（v14810 优化9）；底栏/Rail 保持 false（拖动选择是特性）。 */
    suppressActivateAfterScroll: Boolean = false,
    background: @Composable BoxScope.() -> Unit,
    content: @Composable BoxScope.() -> Unit,
) {
    val spec = UnifiedInteractiveChromeProfile.FrostedPanel.resolveSpec(tuning)
    val state = rememberUnifiedInteractiveChromeState()
    val layout = rememberUnifiedInteractiveChromeLayout()
    val hitRegistry = rememberUnifiedInteractiveChromePanelHitRegistry()
    var panelRootCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val context = LocalContext.current
    val onPreviewedHitKeyChanged = remember(context) {
        { key: Any? ->
            if (key != null) {
                performUnifiedInteractiveChromePreviewHaptic(context)
            }
        }
    }
    Box(
        modifier = modifier
            .onGloballyPositioned { panelRootCoords = it }
            .trackUnifiedInteractiveChromeLayout(layout)
            .unifiedInteractiveChromePanelPointerTracker(
                state = state,
                spec = spec,
                layout = layout,
                enabled = enabled,
                hitRegistry = hitRegistry,
                onPreviewedHitKeyChanged = onPreviewedHitKeyChanged,
                suppressActivateAfterScroll = suppressActivateAfterScroll,
            )
            .then(
                if (enabled && !spec.suppressPressTransform) {
                    Modifier.unifiedInteractiveChromeOuterTransform(state, enabled = true, spec = spec)
                } else {
                    Modifier
                },
            )
            .then(
                if (shadowElevation != null && contentLayerBlock == null) {
                    Modifier.unifiedChromeFloatingShadow(shape, shadowElevation, elevationScale = shadowElevationScale)
                } else {
                    Modifier
                },
            )
            .graphicsLayer { clip = false },
    ) {
            background()
            val drawOverlays = spec.pressGlow || spec.edgeLighting
            val overlayAndContent: @Composable BoxScope.() -> Unit = {
                if (overlaysBehindContent && drawOverlays) {
                    UnifiedInteractiveChromeOverlays(
                        state = state,
                        shape = shape,
                        spec = spec,
                        enabled = enabled,
                        onGradientChrome = onGradientChrome,
                    )
                }
                CompositionLocalProvider(
                    LocalUnifiedInteractiveChromePanelHitRegistry provides hitRegistry,
                    LocalUnifiedInteractiveChromePanelRootCoordinates provides panelRootCoords,
                    LocalUnifiedInteractiveChromePreviewedHitKey provides hitRegistry.previewedKey,
                ) {
                    content()
                }
                // 默认光晕须叠在 TAB 图标之上：画在 content 前时，已选中 tertiary 图标几乎盖住 SDR/HDR 光晕。
                // 有 Catalog 岛时改走 [overlaysBehindContent]。外条形变仍在，迷你播放器只跟左缘。
                if (!overlaysBehindContent && drawOverlays) {
                    UnifiedInteractiveChromeOverlays(
                        state = state,
                        shape = shape,
                        spec = spec,
                        enabled = enabled,
                        onGradientChrome = onGradientChrome,
                    )
                }
            }
            val enterScaleBlock = contentLayerBlock
            if (enterScaleBlock != null) {
                Box(
                    modifier = Modifier
                        .graphicsLayer(enterScaleBlock)
                        .then(
                            if (shadowElevation != null) {
                                Modifier.unifiedChromeFloatingShadow(shape, shadowElevation, elevationScale = shadowElevationScale)
                            } else {
                                Modifier
                            },
                        ),
                ) {
                    overlayAndContent()
                }
            } else {
                overlayAndContent()
            }
    }
}

/**
 * 统一交互 chrome 宿主：transform（外） + overlays + content + touch（内）。
 * 供可点击单体（按钮、标签 inline 路径）复用；**多子项面板**请用 [UnifiedInteractiveChromePanelHost]。
 */
@Composable
fun UnifiedInteractiveChromeHost(
    profile: UnifiedInteractiveChromeProfile,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape,
    onGradientChrome: Boolean = false,
    tuning: UnifiedInteractiveChromeTuning = UnifiedInteractiveChromeTuning.Default,
    onLongClick: (() -> Unit)? = null,
    /** Tag ClipEscape 双轨支持：非 null 时 Host 外层经 ClipEscapeHost 编排占位/逃逸可见层。 */
    clipEscape: UnifiedInteractiveChromeClipEscapeState? = null,
    /** Button hit-visual 分盒：外 Box hit 区域大小（非 null 时启用分盒）。 */
    hitSize: Dp? = null,
    /** Button hit-visual 分盒：内 visual 区域大小（非 null 时启用分盒）。 */
    visualSize: Dp? = null,
    /**
     * 自定义 overlays 层。null=Host 默认 [UnifiedInteractiveChromeOverlays]；
     * 传 `{ }` 则不画（content 内自画时用，保持 Tag 的 glass→光晕→content 层叠）。
     */
    overlays: @Composable (() -> Unit)? = null,
    /**
     * 附加 touch Modifier（替代 Host 默认 [UnifiedInteractiveChromeTouchOverlay]）。
     * Tag 等需 Modifier 式 touch 时传；空时 Host 用 TouchOverlay Composable。
     */
    touchModifier: Modifier = Modifier,
    /**
     * 外部传入的 chrome state（Tag/Button 已有 pressState 时传，避免状态不共享）。
     * null 时 Host 自建。
     */
    state: UnifiedInteractiveChromeState? = null,
    /**
     * 外部传入的 chrome spec（Tag/Button 已有 chromeSpec 时传）。
     * null 时 Host 从 profile+tuning 解析。
     */
    spec: UnifiedInteractiveChromeSpec? = null,
    /** false=中心枢轴（圆形按钮）；true=按压原点（胶囊标签，默认）。 */
    pivotEnabled: Boolean = true,
    /** 阴影 Modifier，挂在 OuterTransform 之后（子树内），graphicsLayer translation 可移动阴影。 */
    shadowModifier: Modifier = Modifier,
    /** false=不挂 OuterTransform/elevate（ClipEscape 外层已管时用）；enabled 仍 true 无 disabledAlpha。 */
    transformEnabled: Boolean = true,
    /**
     * 自定义 TouchOverlay 层。null=Host 默认（touchModifier 为空时画标准 [UnifiedInteractiveChromeTouchOverlay]）；
     * 非 null 时画传入的替代标准（Button 等需自定义 TouchOverlay 参数时用）。
     */
    touchOverlay: (@Composable BoxScope.() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val resolvedSpec = spec ?: profile.resolveSpec(tuning)
    val disabledAlpha = tuning.disabledAlpha ?: 0.45f
    val state = state ?: rememberUnifiedInteractiveChromeState()
    val layout = rememberUnifiedInteractiveChromeLayout()
    // hit > visual 时：父布局按 visual 占位（与卡片 16dp 内容边对齐），hit 用 requiredSize 向外均溢，
    // 避免 48 热区把右侧收藏/全屏视觉圆再内缩 4dp（仅 contentAlignment 居中仍对不齐标题/进度条）。
    val layoutSize = visualSize ?: hitSize
    val layoutModifier = if (layoutSize != null) Modifier.size(layoutSize) else Modifier
    val hitOverflowsVisual =
        hitSize != null && visualSize != null && hitSize != visualSize
    // touchModifier 非空时它已含 trackLayout（如 Tag 的 mainModifier），Host 不再重复挂避免双 onSizeChanged
    // 导致 spring 回弹期重组闪动。
    val hostTrackLayout = if (touchModifier === Modifier && touchOverlay == null) {
        Modifier.trackUnifiedInteractiveChromeLayout(layout)
    } else {
        Modifier
    }
    Box(
        modifier = modifier
            .then(layoutModifier)
            .then(hostTrackLayout)
            .then(touchModifier)
            .then(
                if (enabled && transformEnabled) {
                    Modifier.unifiedInteractiveChromeOuterTransform(state, enabled = true, spec = resolvedSpec, pivotEnabled = pivotEnabled)
                } else if (enabled && !transformEnabled) {
                    // enabled 但不挂 transform（ClipEscape 外层已管 elevate/transform）
                    Modifier
                } else {
                    // !enabled：只设 disabled alpha，不挂 OuterTransform/elevatedLayer
                    Modifier.graphicsLayer { alpha = disabledAlpha }
                },
            )
            .then(shadowModifier),
        contentAlignment = Alignment.Center,
    ) {
            // 有固定 layoutSize（圆钮 visual）才 fillMaxSize；胶囊/标签等无尺寸时必须包内容，
            // 否则在宽松宽约束下被拉满（摘要「生成」、分流「分流」、选时间等）。
            Box(modifier = if (layoutSize != null) Modifier.fillMaxSize() else Modifier) {
                content()
                if (overlays != null) {
                    overlays()
                } else {
                    UnifiedInteractiveChromeOverlays(
                        state = state,
                        shape = shape,
                        spec = resolvedSpec,
                        enabled = enabled,
                        onGradientChrome = onGradientChrome,
                        pivotEnabled = pivotEnabled,
                    )
                }
            }
            if (touchOverlay != null || touchModifier === Modifier) {
                Box(
                    modifier = if (hitOverflowsVisual) {
                        Modifier.requiredSize(hitSize)
                    } else {
                        Modifier.matchParentSize()
                    },
                    contentAlignment = Alignment.Center,
                ) {
                    if (touchOverlay != null) {
                        touchOverlay()
                    } else {
                        UnifiedInteractiveChromeTouchOverlay(
                            state = state,
                            spec = resolvedSpec,
                            enabled = enabled,
                            onClick = onClick,
                            layout = layout,
                            onLongClick = onLongClick,
                        )
                    }
                }
            }
    }
}
