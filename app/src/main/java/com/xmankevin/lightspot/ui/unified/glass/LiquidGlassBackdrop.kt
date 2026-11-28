package com.xmankevin.lightspot.ui.unified.glass
import com.xmankevin.lightspot.ui.unified.UnifiedRuntimeShaderCache
import android.os.Build
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.drawPlainBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.xmankevin.lightspot.ui.theme.contentAreaBackground
import com.xmankevin.lightspot.ui.unified.hdr.backdropSamplingIdentity
import com.xmankevin.lightspot.ui.unified.hdr.withHdrGlassSampleBackdrops

import com.xmankevin.lightspot.ui.unified.UnifiedRoundedAaMaskAgsl
import com.xmankevin.lightspot.ui.unified.chrome.FrostedChromeBlurRadius
import com.xmankevin.lightspot.ui.unified.chrome.LocalAdaptiveShellChromeState
import com.xmankevin.lightspot.ui.unified.chrome.TopBarUniformScrimAlphaDark
import com.xmankevin.lightspot.ui.unified.chrome.TopBarUniformScrimAlphaLight
import com.xmankevin.lightspot.ui.unified.drawUnifiedInwardAaCoverageMask
import com.xmankevin.lightspot.ui.unified.drawUnifiedSdfCoverageDstIn
import com.xmankevin.lightspot.ui.unified.isCornerBasedShapeAsymmetric
import com.xmankevin.lightspot.ui.unified.roundedOutlineHasUniformCorners
import com.xmankevin.lightspot.ui.unified.asSdfVisibleClipShape
import com.xmankevin.lightspot.ui.unified.chrome.shellChromeMatchingOrientation
val LocalPageContentBackdrop = compositionLocalOf<LayerBackdrop?> { null }

val LocalTopBarBackdrop = compositionLocalOf<LayerBackdrop?> { null }

/**
 * 方案 C：菜单采样源。共享页源时为页 [LayerBackdrop] + 顶栏 chrome 窄带的 Combined；
 * 未共享时为列表+顶栏的整页 MenuSample [LayerBackdrop]。
 */
val LocalTopBarMenuSampleBackdrop = compositionLocalOf<com.kyant.backdrop.Backdrop?> { null }

val LocalOverlayBackdrop = compositionLocalOf<LayerBackdrop?> { null }

val LocalGradientCardBackdrop = compositionLocalOf<LayerBackdrop?> { null }

/** [UnifiedCard] 实色背板的 LayerBackdrop（已不再建源；保留 Local 以免调用方编译断）。 */
val LocalUnifiedCardBackdrop = compositionLocalOf<LayerBackdrop?> { null }

/** 渐变摘要/分流卡容器（不再挂独立采样源；内层 chrome 走方案 C 材质、不 live 采样）。 */
val LocalOnGradientCard = compositionLocalOf { false }

/**
 * 弹窗/面板/卡片内层 chrome：禁止再挂/再采嵌套 LayerBackdrop。
 * 仍走方案 C 绘制（blur / lens / 色散 / scrim），采样输入为 [SolutionCMaterialBackdrop]。
 * **不**关掉 [withHdrGlassSampleBackdrops]：HDR SurfaceView 挖洞槽与嵌套源无关，角标/按钮须仍能糊到 HDR 静图。
 * 菜单背板、顶栏、底栏、角标等不设此标记。
 */
val LocalSkipNestedGlassSampling = compositionLocalOf { false }

/**
 * 播客全屏：按钮背板采本页已有的列表采样（彩色底在里面），不新开采样层。
 * 卡片上的传输钮不设这个标记，仍走原来的纯色背板。
 */
val LocalSampleExistingTopBarBackdrop = compositionLocalOf { false }

/**
 * 模糊核伸到采样源外时读本栏底色，不读透明。
 * 采样源自己铺满彩色底（播客全屏）时，由源往外多画一圈真实内容盖住这层底色。
 */
@Composable
internal fun glassSampleEdgeColor(): Color = contentAreaBackground()

/** 不可见预热层：组 Lite 卡但不挂方案 C 采样（避免双采）。卡片源已拆除，保留以免调用方编译断。 */
internal val LocalSkipUnifiedCardSolutionCBackdrop = compositionLocalOf { false }

/**
 * 方案 C 材质底：不录任何 UI 层，只给 lens/blur/色散一个均匀色。
 * 用于去掉嵌套采样源后仍保留液态玻璃质感。
 */
internal class SolutionCMaterialBackdrop(
    private val color: Color,
) : Backdrop {
    override val isCoordinatesDependent: Boolean = false

    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?,
    ) {
        drawRect(color)
    }
}

/**
 * 位于 [AdaptiveScaffold] / 页内容 [layerBackdrop] 子树内。
 * 此时禁止再采 [LocalPageContentBackdrop]（同源自采样 → SIGSEGV）。
 */
val LocalInsidePageBackdropSource = compositionLocalOf { false }

/**
 * 位于 [TopBarFrostedBackdropHost] 列表区 [layerBackdrop] 子树内。
 * 此时禁止再采 [LocalTopBarBackdrop]；overlay 顶栏/回到顶部不在此标记下。
 */
val LocalInsideTopBarBackdropSource = compositionLocalOf { false }

/** 方案 C 各表面视觉参数（blur / 折射 / 色散）。 */
internal data class LiquidGlassSolutionCParams(
    val blurRadius: Dp,
    val refractionHeight: Dp,
    val refractionAmount: Dp,
    val chromaticAberration: Boolean,
    val scrimFactor: Float,
    val scrimAlphaMin: Float,
    val scrimAlphaMax: Float,
)

/**
 * 方案 C 渲染风格（按表面拆分，便于独立调参）。
 */
internal enum class LiquidGlassSolutionCStyle {
    /** 大面积表面等：强折射 + 色散。矮表面由绘制路径钳制 refractionHeight，避免中心细线。 */
    Default,
    /**
     * 矮胶囊 chrome（统一标签 / 输入栏 / 胶囊按钮）：保留 lens + 色散；
     * 折射高度低于 Default，绘制时再钳到半高约 40%（见 [liquidGlassBackdropEffect]）。
     */
    CompactChrome,
    /** 顶栏全宽背板：高 blur、弱折射、无色散；shape 保持直角。 */
    TopBar,
    /** 底栏胶囊：弱折射、无色散。 */
    BottomBar,
    /** 菜单背板：强折射 + 色散（立体感优先），scrim 仍高于 Default。 */
    Menu,
    /** 弹窗背板：强折射 + 色散（立体感优先）。 */
    Dialog,
    /** 面板背板：强折射 + 色散（立体感优先）；采样须为页内容 Backdrop。 */
    Panel,
    /**
     * 已选中统一标签：高 scrim 保留主题色 + 可见折射/色散。
     * 方案 B 不走本枚举，仅用 [unifiedTagFrostedScrimAlpha] 的选中值。
     */
    SelectedTag,
    /** 面板内未选标签：弱 blur + 轻折射/色散（glass-on-glass）。 */
    PanelTag,
    /** 面板内已选标签：高 scrim + 轻折射/色散。 */
    PanelSelectedTag,
    /** 横屏父子级分割线拖动手柄：轻折射 + 色散（小胶囊）。 */
    PaneDividerHandle,
    /**
     * Catalog LiquidButton 玻璃：blur 2 + lens 12/24。仅按钮/开关/滑条拇指；
     * 按压形变仍走统一 chrome，禁止 InteractiveHighlight。
     */
    LiquidButton,
}

internal fun LiquidGlassSolutionCStyle.params(): LiquidGlassSolutionCParams = when (this) {
    LiquidGlassSolutionCStyle.Default -> LiquidGlassSolutionCParams(
        blurRadius = 4.dp,
        refractionHeight = 24.dp,
        refractionAmount = 48.dp,
        chromaticAberration = true,
        scrimFactor = 0.42f,
        scrimAlphaMin = 0.10f,
        scrimAlphaMax = 0.42f,
    )
    LiquidGlassSolutionCStyle.CompactChrome -> LiquidGlassSolutionCParams(
        // 对齐 Default 立体感；细线靠绘制路径「半高 − 1px」钳制，不靠降参
        blurRadius = 4.dp,
        refractionHeight = 24.dp,
        refractionAmount = 48.dp,
        chromaticAberration = true,
        scrimFactor = 0.42f,
        scrimAlphaMin = 0.10f,
        scrimAlphaMax = 0.42f,
    )
    LiquidGlassSolutionCStyle.TopBar -> LiquidGlassSolutionCParams(
        // B/C 统一 20dp blur + 均匀 scrim；无折射/色散/底角圆角（直角硬边）
        blurRadius = FrostedChromeBlurRadius,
        refractionHeight = 0.dp,
        refractionAmount = 0.dp,
        chromaticAberration = false,
        scrimFactor = 1f,
        scrimAlphaMin = TopBarUniformScrimAlphaDark,
        scrimAlphaMax = TopBarUniformScrimAlphaLight,
    )
    LiquidGlassSolutionCStyle.BottomBar -> LiquidGlassSolutionCParams(
        // 提升立体感：对齐 Default 级折射/色散；blur 略低以免糊掉透镜
        blurRadius = 4.dp,
        refractionHeight = 24.dp,
        refractionAmount = 48.dp,
        chromaticAberration = true,
        scrimFactor = 0.38f,
        scrimAlphaMin = 0.08f,
        scrimAlphaMax = 0.38f,
    )
    LiquidGlassSolutionCStyle.Menu -> LiquidGlassSolutionCParams(
        // 立体感优先：强折射 + 色散；blur 适中以免糊掉透镜；scrim 仍高于 Default 保可读
        blurRadius = 12.dp,
        refractionHeight = 36.dp,
        refractionAmount = 72.dp,
        chromaticAberration = true,
        scrimFactor = 0.72f,
        scrimAlphaMin = 0.22f,
        scrimAlphaMax = 0.58f,
    )
    LiquidGlassSolutionCStyle.Dialog -> LiquidGlassSolutionCParams(
        // 立体感优先：强折射 + 色散；blur 适中以免糊掉透镜
        blurRadius = 12.dp,
        refractionHeight = 36.dp,
        refractionAmount = 72.dp,
        chromaticAberration = true,
        scrimFactor = 0.55f,
        scrimAlphaMin = 0.14f,
        scrimAlphaMax = 0.48f,
    )
    LiquidGlassSolutionCStyle.Panel -> LiquidGlassSolutionCParams(
        // 立体感优先：强折射 + 色散；采样须为页内容 Backdrop（禁止同 VRI 实色自建源）
        blurRadius = 14.dp,
        refractionHeight = 36.dp,
        refractionAmount = 72.dp,
        chromaticAberration = true,
        scrimFactor = 0.42f,
        scrimAlphaMin = 0.12f,
        scrimAlphaMax = 0.42f,
    )
    LiquidGlassSolutionCStyle.SelectedTag -> LiquidGlassSolutionCParams(
        // 高 scrim 保留主题色；factor=1 不再二次压淡（须对齐 unifiedTagFrostedScrimAlpha）
        blurRadius = 4.dp,
        refractionHeight = 16.dp,
        refractionAmount = 32.dp,
        chromaticAberration = true,
        scrimFactor = 1f,
        scrimAlphaMin = 0.62f,
        scrimAlphaMax = 0.92f,
    )
    LiquidGlassSolutionCStyle.PanelTag -> LiquidGlassSolutionCParams(
        // glass-on-glass：采面板/弹窗背板之上；保留 blur，禁用折射/色散
        blurRadius = 4.dp,
        refractionHeight = 0.dp,
        refractionAmount = 0.dp,
        chromaticAberration = false,
        scrimFactor = 0.48f,
        scrimAlphaMin = 0.14f,
        scrimAlphaMax = 0.38f,
    )
    LiquidGlassSolutionCStyle.PanelSelectedTag -> LiquidGlassSolutionCParams(
        // 高 scrim 保主题色；与 PanelTag 同：仅 blur，无折射/色散；factor=1 不压淡
        blurRadius = 4.dp,
        refractionHeight = 0.dp,
        refractionAmount = 0.dp,
        chromaticAberration = false,
        scrimFactor = 1f,
        scrimAlphaMin = 0.62f,
        scrimAlphaMax = 0.94f,
    )
    LiquidGlassSolutionCStyle.PaneDividerHandle -> LiquidGlassSolutionCParams(
        blurRadius = 5.dp,
        refractionHeight = 14.dp,
        refractionAmount = 28.dp,
        chromaticAberration = true,
        scrimFactor = 0.50f,
        scrimAlphaMin = 0.14f,
        scrimAlphaMax = 0.48f,
    )
    LiquidGlassSolutionCStyle.LiquidButton -> LiquidGlassSolutionCParams(
        blurRadius = 2.dp,
        refractionHeight = 12.dp,
        refractionAmount = 24.dp,
        chromaticAberration = true,
        scrimFactor = 0.42f,
        scrimAlphaMin = 0.10f,
        scrimAlphaMax = 0.42f,
    )
}

/** 兼容旧单测常量名（Default 风格）。 */
internal val LiquidGlassLensRefractionHeight get() = LiquidGlassSolutionCStyle.Default.params().refractionHeight
internal val LiquidGlassLensRefractionAmount get() = LiquidGlassSolutionCStyle.Default.params().refractionAmount
internal val LiquidGlassBackdropBlurRadius get() = LiquidGlassSolutionCStyle.Default.params().blurRadius
internal const val LiquidGlassSolutionCScrimFactor = 0.42f
internal const val LiquidGlassSolutionCScrimAlphaMin = 0.10f
internal const val LiquidGlassSolutionCScrimAlphaMax = 0.42f
internal const val LiquidGlassOverlayScrimFactor = 0.55f
internal const val LiquidGlassOverlayScrimAlphaMin = 0.14f
internal const val LiquidGlassOverlayScrimAlphaMax = 0.50f

internal fun scaleSolutionCScrimAlpha(
    baseAlpha: Float,
    style: LiquidGlassSolutionCStyle = LiquidGlassSolutionCStyle.Default,
): Float {
    val p = style.params()
    return (baseAlpha * p.scrimFactor).coerceIn(p.scrimAlphaMin, p.scrimAlphaMax)
}

@Composable
internal fun resolveShellLiquidGlassBackdrop(): com.kyant.backdrop.Backdrop? {
    val shell = LocalAdaptiveShellChromeState.current
    return shell?.activeTopBarBackdrop ?: shell?.activePageContentBackdrop
}

/**
 * 统一面板背板采样：当前可见全页（竖屏前台 overlay 优先，否则 Scaffold 全页）。
 *
 * **禁止**回落 [LocalTopBarBackdrop] / [activeTopBarBackdrop]（列表/顶栏 scoped，会采错）。
 */
@Composable
internal fun resolvePanelLiquidGlassBackdrop(): LayerBackdrop? {
    val orientation = androidx.compose.ui.platform.LocalConfiguration.current.orientation
    val shell = LocalAdaptiveShellChromeState.current?.shellChromeMatchingOrientation(orientation)
    return shell?.activeForegroundPageContentBackdrop
        ?: LocalPageContentBackdrop.current
        ?: shell?.activePageContentBackdrop
}

/**
 * 解析方案 C 采样源。
 *
 * **自采样铁律**（仅禁「当前所在 layerBackdrop」同源）：
 * - [LocalInsidePageBackdropSource] → 禁 [LocalPageContentBackdrop]
 * - [LocalInsideTopBarBackdropSource] → 禁 [LocalTopBarBackdrop]
 * 顶栏 overlay / 回到顶部在页内容源内、但不在顶栏列表源内 → **可采** [LocalTopBarBackdrop]。
 * 弹窗/面板/卡片内层 chrome：[LocalSkipNestedGlassSampling] → 不采嵌套 LayerBackdrop、不采页；
 * HDR 挖洞槽仍经 [withHdrGlassSampleBackdrops] 合并（与是否 skipNested 无关）。
 */
@Composable
internal fun resolveLiquidGlassBackdrop(
    preferTopBar: Boolean = false,
    useFrostedBackdropChain: Boolean = false,
    allowInsidePageSource: Boolean = false,
): Backdrop? {
    if (LocalSkipNestedGlassSampling.current) {
        return null
    }
    val insidePage = LocalInsidePageBackdropSource.current
    val insideTopBar = LocalInsideTopBarBackdropSource.current
    if (insidePage || insideTopBar) {
        // 页内容源内、非顶栏列表源：可采顶栏 Backdrop（overlay 顶栏按钮 / 回到顶部）
        if (!insideTopBar) {
            LocalTopBarBackdrop.current?.let { return withHdrGlassSampleBackdrops(it) }
        }
        // 无其它安全源：仍合并 HDR 采样层（SurfaceView 挖洞区），禁止硬采 page 同源
        return withHdrGlassSampleBackdrops(null)
    }
    if (!allowInsidePageSource && LocalInsidePageHazeSource.current) {
        return withHdrGlassSampleBackdrops(null)
    }
    if (LocalOverlayChromeHost.current) {
        return withHdrGlassSampleBackdrops(
            LocalPageContentBackdrop.current
                ?: LocalTopBarBackdrop.current
                ?: resolveShellLiquidGlassBackdrop(),
        )
    }
    if (useFrostedBackdropChain || preferTopBar) {
        return withHdrGlassSampleBackdrops(
            LocalTopBarBackdrop.current
                ?: LocalPageContentBackdrop.current
                ?: resolveShellLiquidGlassBackdrop(),
        )
    }
    return withHdrGlassSampleBackdrops(
        LocalTopBarBackdrop.current
            ?: LocalPageContentBackdrop.current
            ?: resolveShellLiquidGlassBackdrop(),
    )
}

/**
 * 丢弃与「当前所在 layerBackdrop」同源的显式 Backdrop。
 * 页源内仍可保留 [LocalTopBarBackdrop]；顶栏列表源内才丢弃顶栏 Backdrop。
 */
@Composable
internal fun sanitizeBackdropAgainstSelfSample(explicit: Backdrop?): Backdrop? {
    if (explicit == null) return null
    val page = LocalPageContentBackdrop.current
    val top = LocalTopBarBackdrop.current
    val explicitRoot = explicit.backdropSamplingIdentity()
    if (LocalInsidePageBackdropSource.current && explicitRoot === page) return null
    if (LocalInsideTopBarBackdropSource.current && explicitRoot === top) return null
    val shell = resolveShellLiquidGlassBackdrop()
    val shellRoot = shell?.backdropSamplingIdentity()
    if (LocalInsidePageBackdropSource.current && explicitRoot === shellRoot && shellRoot === page) {
        return null
    }
    if (LocalInsideTopBarBackdropSource.current && explicitRoot === shellRoot && shellRoot === top) {
        return null
    }
    return explicit
}

@Composable
internal fun resolveBottomToolbarBackdrop(): Backdrop? {
    return withHdrGlassSampleBackdrops(
        LocalPageContentBackdrop.current
            ?: LocalTopBarBackdrop.current
            ?: resolveShellLiquidGlassBackdrop(),
    )
}

internal fun Modifier.liquidGlassBackdropEffect(
    backdrop: Backdrop,
    shape: Shape,
    barColor: Color,
    scrimAlpha: Float,
    style: LiquidGlassSolutionCStyle = LiquidGlassSolutionCStyle.Default,
    enableLens: Boolean = true,
    /** 官方 glass-on-glass：把本层玻璃导出给子 chrome 采样（面板背板 → 按钮/标签）。 */
    exportedBackdrop: LayerBackdrop? = null,
    /** 顶栏渐进多层等：覆盖 [LiquidGlassSolutionCParams.blurRadius]。 */
    blurRadiusOverride: Dp? = null,
    /**
     * 传给 Kyant [drawPlainBackdrop] 的形变块：采样时 [LayerBackdrop] 会 inverse，
     * 可见玻璃跟手缩放/位移，**不会**把页内 HDR Surface 一起拖走。
     * 回顶等采页 chrome 禁止改用外层 [unifiedInteractiveChromeOuterTransform] 包住本层。
     */
    layerBlock: (GraphicsLayerScope.() -> Unit)? = null,
    onDrawSurface: (DrawScope.() -> Unit)? = {
        drawRect(barColor.copy(alpha = scrimAlpha))
    },
): Modifier {
    val p = style.params()
    val effectiveBlurRadius = blurRadiusOverride ?: p.blurRadius
    // 侧栏 / 顶栏：禁止 lens（直角硬边；边缘折射会造成 blur「渐隐」或底角圆角假象）
    // 矮胶囊等：保留 lens；细线根因是 refractionHeight ≥ 半高，硬切轮廓穿过中心——
    // 见下方半高钳制，禁止再靠关 lens 消细线。
    val applyLens = enableLens &&
        style != LiquidGlassSolutionCStyle.TopBar
    // 其它非圆角 shape：用折射高度圆角以启用 lens
    val lensShape: Shape = when {
        !applyLens -> shape
        shape is CornerBasedShape -> shape
        shape == RectangleShape -> RoundedCornerShape(p.refractionHeight)
        else -> RoundedCornerShape(p.refractionHeight)
    }
    val kyantClipShape = lensShape.asSdfVisibleClipShape()
    return this.composed {
        val coverageShader = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            remember { UnifiedRuntimeShaderCache.get(UnifiedRoundedAaMaskAgsl) }
        } else {
            null
        }
        // 只有真正的页面采样层才在模糊位图四周垫本栏底色。
        // 摘要卡按钮是半透明材质底，垫上页面底色会把按钮染成页面色。
        val fillRecordedEdge = backdrop.backdropSamplingIdentity() is LayerBackdrop
        val pageBg = if (fillRecordedEdge) {
            glassEdgeSampleFillColor(style, barColor, glassSampleEdgeColor())
        } else {
            Color.Unspecified
        }
        val edgePadPx = if (fillRecordedEdge) {
            with(LocalDensity.current) { effectiveBlurRadius.toPx() * 2f }
        } else {
            0f
        }
        drawPlainBackdrop(
            backdrop = backdrop,
            shape = { kyantClipShape },
            effects = {
                vibrancy()
                val blurPx = effectiveBlurRadius.toPx()
                // 采样图四周留出模糊半径。透明留白会让核吃到空白，贴边就变淡。
                val minPadding = blurPx * 2f
                if (minPadding > padding) {
                    padding = minPadding
                }
                blur(blurPx, TileMode.Mirror)
                if (applyLens && lensShape is CornerBasedShape) {
                    val maxCornerPx = lensShape.minCornerRadiusPx(size, this)
                    val requestedHeightPx = p.refractionHeight.toPx()
                    // Kyant: if (-sd >= refractionHeight) 直通无折射。
                    // refractionHeight ≥ 半短边时硬切穿过中心 → 横向细线。
                    // 钳到「半短边 − 1px」（尽量满强度，只留 1px 中心直通带），禁止用 0.4× 半高把立体感削没。
                    val halfMinPx = minOf(size.width, size.height) * 0.5f
                    val maxSafeHeightPx = (halfMinPx - 1f).coerceAtLeast(0f)
                    val heightPx = requestedHeightPx
                        .coerceAtMost(maxCornerPx)
                        .coerceAtMost(maxSafeHeightPx)
                    // amount 不随 height 缩放：矮控件 height 被钳时仍保持目标弯折强度
                    val amountPx = p.refractionAmount.toPx()
                    if (heightPx > 0f && amountPx > 0f) {
                        lens(
                            refractionHeight = heightPx,
                            refractionAmount = amountPx,
                            depthEffect = true,
                            chromaticAberration = p.chromaticAberration,
                        )
                    }
                }
            },
            layerBlock = layerBlock,
            exportedBackdrop = exportedBackdrop,
            onDrawBackdrop = { drawBackdrop ->
                if (fillRecordedEdge) {
                    drawGlassEdgeSampleFill(pageBg, edgePadPx)
                }
                drawBackdrop()
            },
            onDrawSurface = onDrawSurface,
            // Kyant clip 走 AABB（[asSdfVisibleClipShape]）。可见圆边只由下面 SDF 决定。
            onDrawFront = when {
                lensShape == RectangleShape -> null
                lensShape is CornerBasedShape && isCornerBasedShapeAsymmetric(lensShape) -> {
                    { drawUnifiedInwardAaCoverageMask(lensShape) }
                }
                coverageShader != null -> {
                    {
                        val outline = lensShape.createOutline(size, layoutDirection, this)
                        if (outline is Outline.Rounded &&
                            roundedOutlineHasUniformCorners(outline) &&
                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                        ) {
                            drawUnifiedSdfCoverageDstIn(
                                coverageShader,
                                outline.roundRect.topLeftCornerRadius.x,
                            )
                        } else {
                            drawUnifiedInwardAaCoverageMask(lensShape)
                        }
                    }
                }
                else -> {
                    { drawUnifiedInwardAaCoverageMask(lensShape) }
                }
            },
        )
    }
}

/**
 * 采样越出记录范围时，模糊核四周垫什么颜色。
 * 已选标签垫自己的选中色：垫页面底色的话，滑进左栏后亮色发白、暗色发黑。
 * 未选和按钮仍垫页面底色，贴边才不会另起一圈。
 */
internal fun glassEdgeSampleFillColor(
    style: LiquidGlassSolutionCStyle,
    barColor: Color,
    pageColor: Color,
): Color = if (style.keepsOwnColorOutsideSample()) barColor.copy(alpha = 1f) else pageColor

private fun LiquidGlassSolutionCStyle.keepsOwnColorOutsideSample(): Boolean =
    this == LiquidGlassSolutionCStyle.SelectedTag || this == LiquidGlassSolutionCStyle.PanelSelectedTag

/** 模糊核在玻璃位图四周读到垫色，而不是透明。位图随后按玻璃形状裁切。 */
private fun DrawScope.drawGlassEdgeSampleFill(color: Color, padPx: Float) {
    drawRect(
        color = color,
        topLeft = Offset(-padPx, -padPx),
        size = Size(size.width + padPx * 2f, size.height + padPx * 2f),
    )
}

private fun CornerBasedShape.minCornerRadiusPx(size: Size, density: Density): Float {
    val radii = floatArrayOf(
        topStart.toPx(size, density),
        topEnd.toPx(size, density),
        bottomEnd.toPx(size, density),
        bottomStart.toPx(size, density),
    )
    return radii.minOrNull()?.coerceAtLeast(0f) ?: 0f
}
