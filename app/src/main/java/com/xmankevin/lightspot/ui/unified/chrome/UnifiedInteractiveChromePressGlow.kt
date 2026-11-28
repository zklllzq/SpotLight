package com.xmankevin.lightspot.ui.unified.chrome
import com.xmankevin.lightspot.ui.unified.LocalParentChildDividerWindowX
import com.xmankevin.lightspot.ui.unified.glowCenterCrossedParentChildDivider
import androidx.compose.foundation.Canvas
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.zIndex
import com.xmankevin.lightspot.ui.unified.field.computeInteractiveChromeWindowQuad
import com.xmankevin.lightspot.ui.unified.field.localToWindowByCoordinateChain
import com.xmankevin.lightspot.ui.unified.hdr.GlowShapeHdrPeakSoftPx
import com.xmankevin.lightspot.ui.unified.hdr.GlowShapeMaskAaPx
import com.xmankevin.lightspot.ui.unified.hdr.glowLocalPxToWindowPx
import com.xmankevin.lightspot.ui.unified.hdr.glowMotionTrailStrength
import kotlin.math.hypot
import android.os.Build
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.util.lerp
import com.xmankevin.lightspot.ui.unified.field.InteractiveFieldCoordinatesHolder
import com.xmankevin.lightspot.ui.unified.hdr.LocalHdrGlowOverlayCoordinator
import com.xmankevin.lightspot.ui.unified.hdr.interactiveChromeGlowFadeIn
import com.xmankevin.lightspot.ui.unified.hdr.interactiveChromeGlowFadeOut
import kotlin.math.pow

import com.xmankevin.lightspot.ui.unified.LocalHdrCapabilities
import com.xmankevin.lightspot.ui.unified.LocalHdrDisplayEnabled
import com.xmankevin.lightspot.ui.unified.unifiedAntiAliasedClip
/**
 * 按压触点 HDR 光晕（跟手 [UnifiedInteractiveChromeState.glowCenterNormalized]）；
 * 松手后同一光晕快速外扩弥散并柔和淡化。
 */
@Composable
fun BoxScope.UnifiedInteractiveChromePressGlow(
    state: UnifiedInteractiveChromeState,
    shape: Shape,
    spec: UnifiedInteractiveChromeSpec,
    modifier: Modifier = Modifier,
    onGradientChrome: Boolean = false,
    pivotEnabled: Boolean = true,
) {
    UnifiedInteractiveChromePressGlow(
        state = state,
        shape = shape,
        modifier = modifier,
        onGradientChrome = onGradientChrome,
        circularGlow = spec.circularGlow,
        circularGlowEdgeScale = spec.circularGlowEdgeScale,
        glowSpreadScale = spec.glowSpreadScale,
        pivotEnabled = pivotEnabled,
        confineGlowToHostShape = spec.confineGlowToHostShape,
    )
}

/**
 * 全局 HDR 窗口 overlay 是否承接按压光晕。
 * 只有显式关掉时才退回组件内 SDR。分割线把手不关：跟手坐标在 draw 里重读，
 * 形状裁切沿用 shader 已有的组件矩形，不新增采样层、不改这条 HDR 渲染。
 */
internal fun shouldUseHdrWindowPressGlow(
    confineGlowToHostShape: Boolean,
    overlayCoordinatorPresent: Boolean,
    hdrDisplayEnabled: Boolean,
    deviceHdrCapable: Boolean,
    sdkInt: Int = Build.VERSION.SDK_INT,
): Boolean = !confineGlowToHostShape &&
    overlayCoordinatorPresent &&
    sdkInt >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
    hdrDisplayEnabled &&
    deviceHdrCapable

@Composable
fun BoxScope.UnifiedInteractiveChromePressGlow(
    state: UnifiedInteractiveChromeState,
    shape: Shape,
    modifier: Modifier = Modifier,
    onGradientChrome: Boolean = false,
    circularGlow: Boolean = false,
    circularGlowEdgeScale: Float = UnifiedInteractiveChromeCircleGlowEdgeScale,
    glowSpreadScale: Float = 1f,
    /** 与 [unifiedInteractiveChromeOuterTransform] 的 pivotEnabled 同源：false=中心枢轴（圆形按钮），true=按压原点枢轴。 */
    pivotEnabled: Boolean = true,
    confineGlowToHostShape: Boolean = false,
) {
    val palette = rememberInteractiveChromeHdrGlowPalette(onGradientChrome)

    val fingerDown = state.isFingerDown
    val touchNorm = when {
        fingerDown -> state.glowCenterNormalized
        else -> state.releaseRippleOrigin
    }

    // 跟手滞后点：**只**用来推导拖尾方向与强度，光晕中心仍严格落在指尖（不得降跟手动效，mem-076 /
    // `anr-no-degrade-visual-motion.mdc`）。
    //
    // 不用「瞬时速度」推拖尾：速度要靠时间戳采样，而手指停住后既无 pointer 事件也无重组，尾巴会一直
    // 残留在最后一次移动的方向上。改用 spring 滞后点后，滞后向量由 spring 自然收敛到 0 —— 停手即无尾，
    // 且回落期每帧都有重组驱动，无需额外计时器。
    val trailLagSpec = remember {
        spring<Float>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium)
    }
    val laggedNormX by animateFloatAsState(
        targetValue = touchNorm.x,
        animationSpec = trailLagSpec,
        label = "interactiveChromeGlowTrailLagX",
    )
    val laggedNormY by animateFloatAsState(
        targetValue = touchNorm.y,
        animationSpec = trailLagSpec,
        label = "interactiveChromeGlowTrailLagY",
    )

    // 按压揭示：统一 [rememberInteractiveChromePressReveal]（按下必 0→1）
    val pressReveal = rememberInteractiveChromePressReveal(
        fingerDown = fingerDown,
        keepRevealing = state.awaitingFirstGlowPresentation,
    )

    // pressReveal 驱动点→晕；松手起点在 showPress 分支按当前可见半径写入 releaseStartSpreadFactor

    val releaseProgress = state.releaseAnimProgress
  // 松手后仅消散分支；首帧 HDR 未就绪时由 releaseAnimProgress=0 持峰，禁止回按压扩张。
    val showPress = fingerDown &&
        pressReveal > 0.001f &&
        releaseProgress < 0f
    val showRelease = releaseProgress >= 0f
    val glowActive = showPress || showRelease

    // 1.4.7.11 全局 HDR overlay 门控：开关开 + 设备 capable + API 34+ + coordinator 已挂载时
    // 通过全局 [HdrGlowOverlayCoordinator] 注册按压点；per-component SurfaceView 已移除。
    // confineGlowToHostShape 为 true 才不登记现有 HDR overlay。把手保持 false。
    val hdrDisplayEnabled = LocalHdrDisplayEnabled.current
    val glowCoordinator = LocalHdrGlowOverlayCoordinator.current
    // 设备能力查询放在链尾：这是 [shouldRenderHdr] 两层门控的短路展开（语义不变）。overlay 未挂载
    // （Preview / 单测 / 未注入 coordinator 的宿主）或 API<34 时结论已定，不必再取 HDR 能力仓库。
    val shouldHdrGlow = shouldUseHdrWindowPressGlow(
        confineGlowToHostShape = confineGlowToHostShape,
        overlayCoordinatorPresent = glowCoordinator != null,
        hdrDisplayEnabled = hdrDisplayEnabled,
        deviceHdrCapable = LocalHdrCapabilities.current,
    )

    // 组件尺寸：用 state.contentSizePx（与原 SurfaceView 同源，来自 Box(matchParentSize).onSizeChanged），
    // 确保 norm 归一化与 HDR 光晕反归一化用同一尺寸，消除缩放偏离
    val contentSize = state.contentSizePx

    // 持有视觉 Box 的 LayoutCoordinates：[localToWindowByCoordinateChain] 调用时沿坐标链累加各层
    // graphicsLayer 变换（含 OuterTransform 形变），跟随形变，与 pivot/仿射/设备尺寸无关。
    //
    // 1.4.7.13（D17）：改为**普通字段**持有。此前 layoutCoords / layoutBounds 都是 mutableStateOf，
    // onGloballyPositioned 每次布局都写 Snapshot → 滚动期逐组件触发重组，并在 composition 体里跑
    // createOutline + 四次 localToWindow。现在布局回调只登记引用，几何一律推到需求门开后现算。
    //
    // HDR 窗口坐标在 **draw** 读 holder（layout 之后），跟手平移不必 bump Snapshot 世代。
    // 分割线滑块整块平移时 layout → record → draw 同一帧推 GL，光晕仍跟宿主，不降形变。
    val coordinatesHolder = remember { InteractiveFieldCoordinatesHolder() }
    val glowId = remember { java.util.UUID.randomUUID().toString() }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val layoutDirection = androidx.compose.ui.platform.LocalLayoutDirection.current
    val hostAlpha = LocalUnifiedInteractiveChromeHostAlpha.current

    // SDR 路径：按压期即使手指不动也要推进呼吸。HDR 由 GL Surface 续绘推进 uBreath，
    // 不必再逼本 Composable 每帧重组（ANR：不得为动效另开第二条 Compose 热路径）。
    var breathSec by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(glowActive, shouldHdrGlow) {
        if (!glowActive) {
            breathSec = 0f
            return@LaunchedEffect
        }
        if (shouldHdrGlow) return@LaunchedEffect
        val startNs = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                breathSec = ((now - startNs).toFloat() / 1_000_000_000f)
            }
        }
    }

    // 始终测量内容区尺寸；down 前就更新 state.contentSizePx
    Box(
        modifier = Modifier
            .matchParentSize()
            .onSizeChanged { state.updateContentSize(it) }
            .onGloballyPositioned { coords ->
                // 坐标引用仍走非 Snapshot holder（D17：禁止把 LayoutCoordinates 写进 mutableStateOf）。
                coordinatesHolder.record(coords)
            },
    )

    DisposableEffect(glowId) {
        onDispose {
            glowCoordinator?.unregister(glowId)
        }
    }

    val widthPx = contentSize.width.toFloat()
    val heightPx = contentSize.height.toFloat()
    val touchPx = Offset(x = touchNorm.x * widthPx, y = touchNorm.y * heightPx)

    // 窗口四角变换改到 HDR draw 闭包：layout 之后读 coordinatesHolder，不因宿主平移重组。

    // 光晕半径 / 缩放圆角与 HDR `uRadius`/`uCornerRadius` 同一套。
    // 只在光晕亮着时读形变：常驻光晕静止时不跟缩放动画重组。
    val glowScale = if (glowActive) {
        val deform = state.currentAnimatedDeform
        maxOf(
            state.currentAnimatedPressScale * deform.scaleX,
            state.currentAnimatedPressScale * deform.scaleY,
        ).coerceAtLeast(0.01f)
    } else {
        1f
    }
    val edgeRadius = if (glowActive && widthPx > 0f && heightPx > 0f) {
        computeGlowEdgeRadius(
            touchPx = touchPx,
            width = widthPx,
            height = heightPx,
            circular = circularGlow,
        ) * (if (circularGlow) circularGlowEdgeScale else 1f) * glowSpreadScale.coerceAtLeast(0.01f)
    } else {
        0f
    }
    val glowSpreadRadius: Float
    val glowIntensity: Float
    val glowSoftPeakAlphaMul: Float
    val glowFeatherMul: Float
    when {
        !glowActive || edgeRadius <= 0f -> {
            glowSpreadRadius = 0f
            glowIntensity = 0f
            glowSoftPeakAlphaMul = 0f
            glowFeatherMul = 1f
        }
        showPress -> {
            val reveal = pressReveal.coerceIn(0f, 1f)
            val expandT = interactiveChromeGlowPressExpandT(reveal)
            val fullSpreadFactor = state.rememberPressSpreadFactor(1f)
            glowSpreadRadius = interactiveChromeGlowPressSpreadRadius(
                edgeRadius = edgeRadius,
                expandT = expandT,
                fullSpreadFactor = fullSpreadFactor,
            )
            if (edgeRadius > 0.5f) {
                state.releaseStartSpreadFactor =
                    (glowSpreadRadius / edgeRadius).coerceIn(0f, 1f)
            }
            glowIntensity = interactiveChromeGlowFadeIn(reveal)
            glowSoftPeakAlphaMul = 1f
            glowFeatherMul = lerp(0.88f, 1f, expandT)
        }
        showRelease -> {
            val t = releaseProgress.coerceIn(0f, 1f)
            val expandT = t.pow(1.35f)
            val baseSpread = edgeRadius * state.releaseStartSpreadFactor
            val endRadius = edgeRadius * UnifiedInteractiveChromeGlowReleaseExpandOvershoot
            val endScale = if (baseSpread > 0.5f) {
                endRadius / baseSpread
            } else {
                UnifiedInteractiveChromeGlowReleaseExpandOvershoot
            }
            glowSpreadRadius = baseSpread * lerp(1f, endScale, expandT)
            glowIntensity = interactiveChromeGlowFadeOut(t)
            glowSoftPeakAlphaMul = lerp(1f, InteractiveChromeGlowReleasePeakAlphaFloor, t)
            glowFeatherMul = lerp(1f, 1.85f, expandT)
        }
        else -> {
            glowSpreadRadius = 0f
            glowIntensity = 0f
            glowSoftPeakAlphaMul = 0f
            glowFeatherMul = 1f
        }
    }
    val glowRadiusPx = if (glowSpreadRadius > 0.5f) {
        ((glowSpreadRadius * 1.72f * glowFeatherMul) * glowScale).coerceAtLeast(1f)
    } else {
        0f
    }
    val localCornerRadiusPx = if (glowActive && widthPx > 0f && heightPx > 0f) {
        val outline = shape.createOutline(
            Size(widthPx, heightPx),
            layoutDirection,
            density,
        )
        when (outline) {
            is Outline.Rounded -> outline.roundRect.topLeftCornerRadius.x.coerceAtLeast(0f)
            else -> 0f
        }
    } else {
        0f
    }

    // 几何与 glow 参数只在**门开后**求值：createOutline 在此；四次 localToWindow 放到 HDR draw
    // （layout 之后读 holder），宿主平移不再 bump Snapshot（D17 / 分割线跟手）。
    if (glowCoordinator != null && shouldHdrGlow && glowActive &&
        contentSize.width > 0 && contentSize.height > 0
    ) {
        val glowAlphaBeforeHost = glowIntensity * glowSoftPeakAlphaMul
        val hdrLagPx = if (state.glowMotionTrailActive) {
            Offset(
                x = (touchNorm.x - laggedNormX) * widthPx * glowScale,
                y = (touchNorm.y - laggedNormY) * heightPx * glowScale,
            )
        } else {
            Offset.Zero
        }
        val hdrRadius = glowRadiusPx.coerceAtLeast(1f)
        val dividerWindowX = LocalParentChildDividerWindowX.current
        Box(
            modifier = Modifier
                .matchParentSize()
                .glowRedrawWhenHostWindowMoves()
                .drawWithContent {
                    drawContent()
                    val glowAlpha = (glowAlphaBeforeHost * hostAlpha()).coerceIn(0f, 1f)
                    if (glowAlpha <= 0.001f) {
                        glowCoordinator.unregister(glowId)
                        return@drawWithContent
                    }
                    val lc = coordinatesHolder.coordinates
                    if (lc == null || !lc.isAttached) return@drawWithContent
                    val quad = computeInteractiveChromeWindowQuad(
                        widthPx = widthPx,
                        heightPx = heightPx,
                        touchPx = touchPx,
                        localToWindow = lc::localToWindowByCoordinateChain,
                    )
                    if (quad.width <= 0f || quad.height <= 0f) return@drawWithContent
                    if (
                        glowCenterCrossedParentChildDivider(
                            centerX = quad.centerX,
                            dividerWindowX = dividerWindowX,
                        )
                    ) {
                        glowCoordinator.unregister(glowId)
                        return@drawWithContent
                    }
                    val glowColor = palette.glowLayerBaseColor()
                    glowCoordinator.register(
                        glowId,
                        com.xmankevin.lightspot.ui.unified.hdr.GlowPointParams(
                            colorR = glowColor.red, colorG = glowColor.green, colorB = glowColor.blue, colorA = glowAlpha,
                            centerX = quad.centerX,
                            centerY = quad.centerY,
                            radiusPx = hdrRadius,
                            peak = InteractiveChromeHdrGlowLayerPeak,
                            featherMul = glowFeatherMul,
                            cornerRadiusPx = glowLocalPxToWindowPx(
                                localPx = localCornerRadiusPx,
                                localWidthPx = widthPx,
                                localHeightPx = heightPx,
                                windowWidthPx = quad.width,
                                windowHeightPx = quad.height,
                            ),
                            componentLeft = quad.left,
                            componentTop = quad.top,
                            componentWidth = quad.width,
                            componentHeight = quad.height,
                            shapeAaPx = glowLocalPxToWindowPx(
                                localPx = GlowShapeMaskAaPx,
                                localWidthPx = widthPx,
                                localHeightPx = heightPx,
                                windowWidthPx = quad.width,
                                windowHeightPx = quad.height,
                            ),
                            shapePeakSoftPx = glowLocalPxToWindowPx(
                                localPx = GlowShapeHdrPeakSoftPx,
                                localWidthPx = widthPx,
                                localHeightPx = heightPx,
                                windowWidthPx = quad.width,
                                windowHeightPx = quad.height,
                            ),
                            neighborhood = glowPointNeighborhood(
                                lagPx = hdrLagPx,
                                radiusPx = hdrRadius,
                            ),
                        ),
                    )
                },
        )
    } else if (glowCoordinator != null && shouldHdrGlow) {
        glowCoordinator.unregister(glowId)
    } else if (glowActive) {
        Canvas(
            modifier = modifier
                .matchParentSize()
                .zIndex(1f)
                .then(if (confineGlowToHostShape) Modifier.clip(shape) else Modifier)
                .unifiedAntiAliasedClip(shape),
        ) {
            // 宿主透明度在绘制阶段读：菜单 / 弹窗进出场不让光晕所在组件逐帧重组。
            val glowHostAlpha = hostAlpha().coerceIn(0f, 1f)
            if (glowHostAlpha <= 0.01f) return@Canvas
            val touchPx = Offset(
                x = touchNorm.x * size.width,
                y = touchNorm.y * size.height,
            )
            val edgeRadius = computeGlowEdgeRadius(
                touchPx = touchPx,
                width = size.width,
                height = size.height,
                circular = circularGlow,
            ) * (if (circularGlow) circularGlowEdgeScale else 1f) * glowSpreadScale.coerceAtLeast(0.01f)

            // 与 HDR 路径同源的滞后向量（此处为组件局部 px；SDR 不经窗口变换）
            val trailLagPx = if (state.glowMotionTrailActive) {
                Offset(
                    x = (touchNorm.x - laggedNormX) * size.width,
                    y = (touchNorm.y - laggedNormY) * size.height,
                )
            } else {
                Offset.Zero
            }

            if (showPress) {
                val reveal = pressReveal.coerceIn(0f, 1f)
                val lightUp = interactiveChromeGlowFadeIn(reveal)
                val expandT = interactiveChromeGlowPressExpandT(reveal)
                val fullSpreadFactor = state.rememberPressSpreadFactor(1f)
                val baseRadius = interactiveChromeGlowPressSpreadRadius(
                    edgeRadius = edgeRadius,
                    expandT = expandT,
                    fullSpreadFactor = fullSpreadFactor,
                )
                if (edgeRadius > 0.5f) {
                    state.releaseStartSpreadFactor =
                        (baseRadius / edgeRadius).coerceIn(0f, 1f)
                }
                val featherMul = lerp(0.88f, 1f, expandT)
                drawInteractiveChromeSoftGlow(
                    center = touchPx,
                    baseRadius = baseRadius,
                    intensity = lightUp * glowHostAlpha,
                    palette = palette,
                    onGradientChrome = onGradientChrome,
                    featherRadiusMul = featherMul,
                    trailDir = trailLagPx,
                    trailStrength = glowMotionTrailStrength(
                        lagPx = hypot(trailLagPx.x, trailLagPx.y),
                        radiusPx = baseRadius * 1.72f * featherMul,
                    ),
                    breathSec = breathSec,
                )
            }

            if (showRelease) {
                val t = releaseProgress.coerceIn(0f, 1f)
                val expandT = t.pow(1.35f)
                val fade = interactiveChromeGlowFadeOut(t)
                val baseSpread = edgeRadius * state.releaseStartSpreadFactor
                val endRadius = edgeRadius * UnifiedInteractiveChromeGlowReleaseExpandOvershoot
                val endScale = if (baseSpread > 0.5f) {
                    endRadius / baseSpread
                } else {
                    UnifiedInteractiveChromeGlowReleaseExpandOvershoot
                }
                val expandScale = lerp(1f, endScale, expandT)
                val featherBoost = lerp(1f, 1.85f, expandT)
                drawInteractiveChromeSoftGlow(
                    center = touchPx,
                    baseRadius = baseSpread,
                    intensity = fade * glowHostAlpha,
                    palette = palette,
                    onGradientChrome = onGradientChrome,
                    uniformScale = expandScale,
                    featherRadiusMul = featherBoost,
                    softPeakAlphaMul = lerp(1f, InteractiveChromeGlowReleasePeakAlphaFloor, t),
                    // 松手瞬间滞后量尚未归零：拖尾继续衰减，避免「移动中松手」时尾巴被硬切
                    trailDir = trailLagPx,
                    trailStrength = glowMotionTrailStrength(
                        lagPx = hypot(trailLagPx.x, trailLagPx.y),
                        radiusPx = baseSpread * 1.72f * featherBoost,
                    ),
                    breathSec = breathSec,
                )
            }
        }
    }
}

/**
 * HDR 光晕画在窗口 GL 上，不在标签自己的图层里。
 * 面板高度把标签挪走时，graphicsLayer 只平移缓存，draw 不会重跑，光晕就停在旧窗口坐标。
 * 位置变化时只作废这一层的绘制，下一帧在 draw 里重读坐标再登记。不写 Snapshot，避免滚动期逐颗标签重组。
 */
private fun Modifier.glowRedrawWhenHostWindowMoves(): Modifier = this.then(glowRedrawOnHostMove)

/** 单例：equals 按引用，重组不重建节点。 */
private val glowRedrawOnHostMove: ModifierNodeElement<Modifier.Node> =
    object : ModifierNodeElement<Modifier.Node>() {
        override fun create(): Modifier.Node =
            object : Modifier.Node(), GlobalPositionAwareModifierNode, DrawModifierNode {
                override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
                    invalidateDraw()
                }

                override fun ContentDrawScope.draw() {
                    drawContent()
                }
            }

        override fun update(node: Modifier.Node) = Unit

        override fun equals(other: Any?): Boolean = other === this

        override fun hashCode(): Int = System.identityHashCode(this)

        override fun InspectorInfo.inspectableProperties() {
            name = "glowRedrawWhenHostWindowMoves"
        }
    }
