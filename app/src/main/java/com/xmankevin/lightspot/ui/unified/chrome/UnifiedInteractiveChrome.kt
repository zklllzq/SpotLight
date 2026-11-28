package com.xmankevin.lightspot.ui.unified.chrome
import android.content.Context
import android.content.pm.ActivityInfo
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.Display
import android.view.Window
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.zIndex
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.xmankevin.lightspot.ui.unified.field.InteractiveFieldCoordinatesHolder
import com.xmankevin.lightspot.ui.unified.field.computeInteractiveChromeWindowQuad
import com.xmankevin.lightspot.ui.unified.hdr.GlowCoreBlobOuterReachOfRadius
import com.xmankevin.lightspot.ui.unified.hdr.GlowCoreBlobOffsetOfRadius
import com.xmankevin.lightspot.ui.unified.hdr.GlowShapeHdrPeakSoftPx
import com.xmankevin.lightspot.ui.unified.hdr.GlowShapeMaskAaPx
import com.xmankevin.lightspot.ui.unified.hdr.glowLocalPxToWindowPx
import com.xmankevin.lightspot.ui.unified.hdr.glowBlobFractionToFieldT
import com.xmankevin.lightspot.ui.unified.hdr.glowBreathOffsetPulse
import com.xmankevin.lightspot.ui.unified.hdr.glowBreathSpinRad
import com.xmankevin.lightspot.ui.unified.hdr.sdrGlowBreathAlphaMul
import com.xmankevin.lightspot.ui.unified.hdr.sdrGlowBreathRadiusMul
import com.xmankevin.lightspot.ui.unified.hdr.GlowMotionTrailIdleStrength
import com.xmankevin.lightspot.ui.unified.hdr.GlowNeighborhood
import com.xmankevin.lightspot.ui.unified.hdr.LocalHdrGlowOverlayCoordinator
import com.xmankevin.lightspot.ui.unified.hdr.glowCombinedEnvelope
import com.xmankevin.lightspot.ui.unified.hdr.glowMotionStretch
import com.xmankevin.lightspot.ui.unified.hdr.glowMotionTrailStrength
import com.xmankevin.lightspot.ui.unified.hdr.glowNeighborhoodOrNull
import com.xmankevin.lightspot.ui.unified.hdr.glowPerturbationLobeAngles
import com.xmankevin.lightspot.ui.unified.hdr.interactiveChromeGlowFadeIn
import com.xmankevin.lightspot.ui.unified.hdr.interactiveChromeGlowFadeOut

/**
 * 按压形变/位移期间的绘制层级：高于同显示区域内相邻组件（含其文字/icon），
 * 内容树局部抬升（同父级兄弟之上）；根级 Menu/Dialog 层见各自 Overlay zIndex。
 * Tag 树内裁切逃逸层 [UnifiedInteractiveChromeClipEscapeHost] 与本值同级抬升。
 */
const val UnifiedInteractiveChromeElevatedZIndex = 95f

/**
 * 形变 Snapshot 写入最小间隔（ms）。pointer 事件可远高于 vsync；
 * 按帧合并写入，避免 glass 子树每事件重组；**不**等于按压期关掉 blur。
 */
internal const val InteractiveChromeDeformMinFrameIntervalMs = 16L

/**
 * 横滑 Row 等父级：子 chrome 按压时回调，供**列 wrapper** 抬 [UnifiedInteractiveChromeElevatedZIndex]。
 * 仅抬子节点 zIndex 无法盖住右侧兄弟（Row 按子顺序绘制）；须抬 Row 的直接子 Box。
 */
val LocalUnifiedInteractiveChromeRowElevate =
    compositionLocalOf<((Boolean) -> Unit)?> { null }

/** 是否处于应抬升层级的按压/回弹形变态（手指按下、缩放中、或仍有位移）。 */
fun unifiedInteractiveChromeShouldElevate(
    isFingerDown: Boolean,
    scale: Float,
    translationX: Float = 0f,
    translationY: Float = 0f,
): Boolean = isFingerDown ||
    abs(scale - 1f) > 0.001f ||
    abs(translationX) > 0.5f ||
    abs(translationY) > 0.5f

/**
 * 统一输入栏光标 / 选择把手分工（唯一决策点，禁止再改 WindowInfo / enabled / readOnly）：
 *
 * 1. **光标**：永远系统 [BasicTextField] 插入符。
 * 2. **可见把手**：聚焦后由 [UnifiedTextFieldInput] 画层内圆环（颜色跟随光标），与字同一 OuterTransform。
 * 3. **系统 HandlePopup**：聚焦时只把 [TextSelectionColors.handleColor] 设透明，窗口不卸载。
 * 4. 禁止再用形变/光晕显隐切换把手，禁止谎称窗口失焦。
 */
@Stable
class UnifiedTextFieldHandleInteraction {
    var dragging by mutableStateOf(false)
}

val LocalUnifiedTextFieldHandleInteraction =
    staticCompositionLocalOf<UnifiedTextFieldHandleInteraction?> { null }

/** 按压形变期间抬升 zIndex，并通知 [LocalUnifiedInteractiveChromeRowElevate]（若有）。 */
fun Modifier.unifiedInteractiveChromeElevatedLayer(elevated: Boolean): Modifier =
    this
        .composed {
            val reportElevate = LocalUnifiedInteractiveChromeRowElevate.current
            SideEffect { reportElevate?.invoke(elevated) }
            DisposableEffect(reportElevate) {
                onDispose { reportElevate?.invoke(false) }
            }
            // 离散 zIndex：elevate 经 shouldElevate 双向迟滞（abs(scale-1)>0.001）保证单次翻转，
            // 避免 animateFloatAsState 过渡期间每帧改 zIndex → 每帧重排 → Haze 每帧重采闪动。
            Modifier.zIndex(if (elevated) UnifiedInteractiveChromeElevatedZIndex else 0f)
        }

/**
 * 横滑 Row / FlowRow 等**布局兄弟**包装：子 chrome 按压时抬本层 zIndex，盖住右侧/后续兄弟。
 * 同时向上游 [LocalUnifiedInteractiveChromeRowElevate] 冒泡（如顶栏整栏抬升）。
 */
@Composable
fun UnifiedInteractiveChromeElevateHost(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    var elevated by remember { mutableStateOf(false) }
    val parentReport = LocalUnifiedInteractiveChromeRowElevate.current
    CompositionLocalProvider(
        LocalUnifiedInteractiveChromeRowElevate provides { next ->
            elevated = next
            parentReport?.invoke(next)
        },
    ) {
        Box(
            modifier = modifier
                .graphicsLayer { clip = false }
                .zIndex(if (elevated) UnifiedInteractiveChromeElevatedZIndex else 0f),
            content = content,
        )
    }
}

/**
 * 树内裁切逃逸（**不是** Window [InteractiveChipPressPopup]，**不是** pressOverflow）：
 * 由顶栏 / 分页等硬裁容器提供；按压 Tag 把可见层画到本 Host，绕开 LazyRow/Pager 内建 clip。
 */
@Stable
class UnifiedInteractiveChromeClipEscapeState {
    var active by mutableStateOf<UnifiedInteractiveChromeClipEscapeActive?>(null)
        private set

    fun publish(next: UnifiedInteractiveChromeClipEscapeActive?) {
        active = next
    }
}

class UnifiedInteractiveChromeClipEscapeActive(
    val id: Any,
    val tagCoordinates: LayoutCoordinates,
    val content: @Composable () -> Unit,
)

val LocalUnifiedInteractiveChromeClipEscapeState =
    compositionLocalOf<UnifiedInteractiveChromeClipEscapeState?> { null }

/**
 * ClipEscape 单槽所有权：仅 [activeEscapeId] == [selfEscapeId] 时树内 hideVisual。
 *
 * 光晕 settle（[UnifiedInteractiveChromeGlowReleaseMs]）未完就点下一个标签时，
 * 若上一个仍 hideVisual 但 active 已被后手抢走 → 树内透明且逃逸层不画自己 → **必闪**。
 * 被抢走后须退回内联绘制，保持光晕/形变，禁止继续 hideVisual。
 */
fun unifiedTagOwnsClipEscapeVisual(
    activeEscapeId: Any?,
    selfEscapeId: Any,
): Boolean = activeEscapeId == selfEscapeId

/**
 * 是否应 publish 到 ClipEscape 单槽：
 * - 手指按下：抢占
 * - 仅 settle：只续订自己已占有的，**禁止**抢走后手正在按的标签
 */
fun unifiedTagShouldPublishClipEscape(
    elevated: Boolean,
    isFingerDown: Boolean,
    activeEscapeId: Any?,
    selfEscapeId: Any,
): Boolean {
    if (!elevated) return false
    if (isFingerDown) return true
    return activeEscapeId == selfEscapeId
}

/**
 * 硬裁容器（顶栏 / 标签分页）外包一层：子 Tag 按压时在此层绘制形变，盖住邻签并穿出顶栏底边 / 分页边界。
 * 保持 LazyRow；禁止 Popup；禁止 Tag 行 pressOverflow。
 *
 * 若祖先已有 Host，则透传（避免嵌套 Host 仍落在 LazyColumn/Scroll clip 内导致裁切）。
 * 调用方须把**最外层** Host 放在 clipToBounds / LazyColumn / Pager 硬裁**之外**。
 */
@Composable
fun UnifiedInteractiveChromeClipEscapeHost(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val parentState = LocalUnifiedInteractiveChromeClipEscapeState.current
    if (parentState != null) {
        Box(
            modifier = modifier.graphicsLayer { clip = false },
        ) {
            content()
        }
        return
    }
    val state = remember { UnifiedInteractiveChromeClipEscapeState() }
    var hostCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    CompositionLocalProvider(LocalUnifiedInteractiveChromeClipEscapeState provides state) {
        Box(
            modifier = modifier
                .graphicsLayer { clip = false }
                .onGloballyPositioned { hostCoordinates = it },
        ) {
            content()
            val active = state.active
            val host = hostCoordinates
            val pos = if (active != null && host != null) {
                host.localPositionOfOrNull(active.tagCoordinates)
            } else {
                null
            }
            if (active != null && host != null && pos != null) {
                Box(
                    modifier = Modifier
                        .zIndex(UnifiedInteractiveChromeElevatedZIndex)
                        .graphicsLayer { clip = false }
                        .offset { IntOffset(pos.x.roundToInt(), pos.y.roundToInt()) },
                ) {
                    active.content()
                }
            }
        }
    }
}

/**
 * 统一交互视觉 chrome：按压光晕跟手、组件内/拖出形变与位移、顶/底缘打光、
 * 多选项面板预选中与跨热区质感振动。
 *
 * **手指定位 + 光晕跟随**（接入方无需自写）：
 * 1. [unifiedInteractiveChromeTapGestures] 在按压/拖拽期间更新 [UnifiedInteractiveChromeState.glowCenterNormalized]
 * 2. [UnifiedInteractiveChromePressGlow] 读取该中心绘制 HDR 光晕（含松手外扩消散）
 *
 * **形变**：以按压起点为原点，组件内跟手 stretch/位移，移出边界后与出界形变连续接续；松手 spring 回弹。
 *
 * **层级**：按压/形变期间经 [unifiedInteractiveChromeOuterTransform] / [unifiedInteractiveChromeElevatedLayer]
 * 抬至 [UnifiedInteractiveChromeElevatedZIndex]，接壤时始终盖住同区域其它组件。
 *
 * **多选项预选中**：[UnifiedInteractiveChromePanelHost] 跟踪手指下热区 key，子项经
 * [LocalUnifiedInteractiveChromePreviewedHitKey] / [unifiedInteractiveChromeHitZonePreviewed] 读预选中态。
 *
 * 后续改本文件即可全局影响所有已接入 [UnifiedInteractiveChromeProfile] 的视觉组件。
 */
enum class UnifiedInteractiveChromeProfile {
    /** 圆钮（内联 + 圆形光晕 + Circle 形变） */
    CircleButton,
    /** 胶囊钮 */
    CapsuleButton,
    /** 文字操作钮 */
    TextActionButton,
    /** 菜单行（Capsule 形变 + 圆角行） */
    MenuRow,
    /** 可选中标签（Capsule 形变；与按钮同源内联 chrome，无 Popup） */
    SelectableTag,
    /** 底栏 / Rail TAB 图标区（Circle 形变 + 光晕） */
    TabIcon,
    /** frosted 底板：底栏胶囊 / 菜单面板 / 横屏 Rail 条带（子项点击不被拦截） */
    FrostedPanel,
    /** 统一输入栏（搜索框 / 表单字段容器；不拦截文本输入） */
    FormField,
    /** 横屏父子级分割线拖动手柄 */
    PaneDividerHandle,
}

/** 由 [UnifiedInteractiveChromeProfile] 派生的运行时规格。 */
data class UnifiedInteractiveChromeSpec(
    val deformKind: UnifiedInteractiveChromeDeformKind,
    val circularGlow: Boolean,
    val edgeLighting: Boolean,
    /** 顶/底缘打光强度乘数（1 = 默认；面板级可微调减弱）。 */
    val edgeLightingStrength: Float = 1f,
    val pressGlow: Boolean,
    val circularGlowEdgeScale: Float = 1f,
    val pressedScaleMin: Float = UnifiedInteractiveChromePressedScaleMin,
    val pressedScaleMax: Float = UnifiedInteractiveChromePressedScaleMax,
    /**
     * 按压光晕半径倍率（相对触点→边缘距离）。1 = 默认体积；菜单 / 底栏 / 侧栏小于 1 以缩小体积，
     * 不改变跟手与覆盖几何。
     */
    val glowSpreadScale: Float = 1f,
    /** 手指自底板左右缘移出时，抑制水平方向形变/位移（Rail 等竖条面板）。 */
    val suppressHorizontalOverflowDeform: Boolean = false,
    /**
     * 抑制垂直方向位移（[LiquidGlassDeform.translationPx].y）。
     * 横屏父子级左侧 NavigationRail：长按拖拽不得带动整条侧栏上下位移；垂直 scaleY 仍可跟手。
     */
    val suppressVerticalTranslation: Boolean = false,
    /**
     * 为 true 时整块底板不应用 OuterTransform（仍保留热区预选、松手激活与按压光晕）。
     * 横屏左侧 NavigationRail：禁形变/缩放，光晕须仍跟手。
     */
    val suppressPressTransform: Boolean = false,
    /**
     * 为 true 时不登记现有 HDR 窗口光晕，改在组件内画 SDR。
     * 分割线把手必须为 false：高亮走唯一的 HDR overlay，由 shader 的组件矩形裁进胶囊，
     * 禁止再为把手加采样层或第二条 HDR 渲染。
     */
    val confineGlowToHostShape: Boolean = false,
)

/**
 * 接入方在 profile 默认值之上的可选微调；各统一视觉组件可声明自身默认 [tuning] 常量。
 * `null` 字段表示沿用 profile / spec 默认值。
 */
data class UnifiedInteractiveChromeTuning(
    val deformKind: UnifiedInteractiveChromeDeformKind? = null,
    val circularGlow: Boolean? = null,
    val edgeLighting: Boolean? = null,
    val edgeLightingStrength: Float? = null,
    val pressGlow: Boolean? = null,
    val circularGlowEdgeScale: Float? = null,
    val pressedScaleMin: Float? = null,
    val pressedScaleMax: Float? = null,
    val glowSpreadScale: Float? = null,
    val disabledAlpha: Float? = null,
    val suppressHorizontalOverflowDeform: Boolean? = null,
    val suppressVerticalTranslation: Boolean? = null,
    val suppressPressTransform: Boolean? = null,
    val confineGlowToHostShape: Boolean? = null,
) {
    companion object {
        val Default = UnifiedInteractiveChromeTuning()
    }
}

/** 在 base 默认微调上叠加 override（override 非 null 字段优先）。 */
fun UnifiedInteractiveChromeTuning.merge(
    override: UnifiedInteractiveChromeTuning,
): UnifiedInteractiveChromeTuning = UnifiedInteractiveChromeTuning(
    deformKind = override.deformKind ?: deformKind,
    circularGlow = override.circularGlow ?: circularGlow,
    edgeLighting = override.edgeLighting ?: edgeLighting,
    edgeLightingStrength = override.edgeLightingStrength ?: edgeLightingStrength,
    pressGlow = override.pressGlow ?: pressGlow,
    circularGlowEdgeScale = override.circularGlowEdgeScale ?: circularGlowEdgeScale,
    pressedScaleMin = override.pressedScaleMin ?: pressedScaleMin,
    pressedScaleMax = override.pressedScaleMax ?: pressedScaleMax,
    glowSpreadScale = override.glowSpreadScale ?: glowSpreadScale,
    disabledAlpha = override.disabledAlpha ?: disabledAlpha,
    suppressHorizontalOverflowDeform = override.suppressHorizontalOverflowDeform ?: suppressHorizontalOverflowDeform,
    suppressVerticalTranslation = override.suppressVerticalTranslation ?: suppressVerticalTranslation,
    suppressPressTransform = override.suppressPressTransform ?: suppressPressTransform,
    confineGlowToHostShape = override.confineGlowToHostShape ?: confineGlowToHostShape,
)

fun UnifiedInteractiveChromeSpec.applyTuning(
    tuning: UnifiedInteractiveChromeTuning,
): UnifiedInteractiveChromeSpec = copy(
    deformKind = tuning.deformKind ?: deformKind,
    circularGlow = tuning.circularGlow ?: circularGlow,
    edgeLighting = tuning.edgeLighting ?: edgeLighting,
    edgeLightingStrength = tuning.edgeLightingStrength ?: edgeLightingStrength,
    pressGlow = tuning.pressGlow ?: pressGlow,
    circularGlowEdgeScale = tuning.circularGlowEdgeScale ?: circularGlowEdgeScale,
    pressedScaleMin = tuning.pressedScaleMin ?: pressedScaleMin,
    pressedScaleMax = tuning.pressedScaleMax ?: pressedScaleMax,
    glowSpreadScale = tuning.glowSpreadScale ?: glowSpreadScale,
    suppressHorizontalOverflowDeform = tuning.suppressHorizontalOverflowDeform ?: suppressHorizontalOverflowDeform,
    suppressVerticalTranslation = tuning.suppressVerticalTranslation ?: suppressVerticalTranslation,
    suppressPressTransform = tuning.suppressPressTransform ?: suppressPressTransform,
    confineGlowToHostShape = tuning.confineGlowToHostShape ?: confineGlowToHostShape,
)

fun UnifiedInteractiveChromeProfile.resolveSpec(
    tuning: UnifiedInteractiveChromeTuning = UnifiedInteractiveChromeTuning.Default,
): UnifiedInteractiveChromeSpec = toSpec().applyTuning(tuning)

fun UnifiedInteractiveChromeProfile.toSpec(): UnifiedInteractiveChromeSpec = when (this) {
    UnifiedInteractiveChromeProfile.CircleButton -> UnifiedInteractiveChromeSpec(
        deformKind = UnifiedInteractiveChromeDeformKind.Circle,
        circularGlow = true,
        edgeLighting = true,
        pressGlow = true,
        circularGlowEdgeScale = UnifiedInteractiveChromeCircleGlowEdgeScale,
    )
    UnifiedInteractiveChromeProfile.CapsuleButton -> UnifiedInteractiveChromeSpec(
        deformKind = UnifiedInteractiveChromeDeformKind.Capsule,
        circularGlow = false,
        edgeLighting = true,
        pressGlow = true,
    )
    UnifiedInteractiveChromeProfile.TextActionButton -> UnifiedInteractiveChromeSpec(
        deformKind = UnifiedInteractiveChromeDeformKind.TextAction,
        circularGlow = false,
        edgeLighting = false,
        pressGlow = true,
    )
    UnifiedInteractiveChromeProfile.MenuRow -> UnifiedInteractiveChromeSpec(
        deformKind = UnifiedInteractiveChromeDeformKind.Capsule,
        circularGlow = false,
        edgeLighting = true,
        pressGlow = true,
    )
    UnifiedInteractiveChromeProfile.SelectableTag -> UnifiedInteractiveChromeSpec(
        deformKind = UnifiedInteractiveChromeDeformKind.Capsule,
        circularGlow = false,
        edgeLighting = true,
        pressGlow = true,
    )
    UnifiedInteractiveChromeProfile.TabIcon -> UnifiedInteractiveChromeSpec(
        deformKind = UnifiedInteractiveChromeDeformKind.Circle,
        circularGlow = true,
        edgeLighting = true,
        pressGlow = true,
        circularGlowEdgeScale = UnifiedInteractiveChromeCircleGlowEdgeScale,
    )
    UnifiedInteractiveChromeProfile.FrostedPanel -> UnifiedInteractiveChromeSpec(
        deformKind = UnifiedInteractiveChromeDeformKind.Capsule,
        circularGlow = false,
        edgeLighting = true,
        pressGlow = true,
    )
    UnifiedInteractiveChromeProfile.FormField -> UnifiedInteractiveChromeSpec(
        deformKind = UnifiedInteractiveChromeDeformKind.Capsule,
        circularGlow = false,
        edgeLighting = true,
        pressGlow = true,
    )
    UnifiedInteractiveChromeProfile.PaneDividerHandle -> UnifiedInteractiveChromeSpec(
        deformKind = UnifiedInteractiveChromeDeformKind.Capsule,
        circularGlow = false,
        edgeLighting = true,
        pressGlow = true,
        // 与按钮同一条 HDR 窗口光晕。shader 用 uComponentRect 裁进把手，不另开渲染。
        confineGlowToHostShape = false,
    )
}

/** 菜单 frosted 面板圆角（与 [UnifiedMenu] 背板一致）。 */
val UnifiedInteractiveChromeMenuPanelShape = RoundedCornerShape(16.dp)

val UnifiedInteractiveChromeState.isPressed: Boolean
    get() = scaleState.isPressed

val UnifiedInteractiveChromeState.pressStuck: Boolean
    get() = scaleState.pressStuck

/** 按压/拖拽时光晕中心（组件内归一化 0..1），由 [unifiedInteractiveChromeTapGestures] 跟手更新。 */
val UnifiedInteractiveChromeState.fingerGlowCenter: Offset
    get() = glowCenterNormalized

/**
 * 手指定位与光晕绘制共用的尺寸采样句柄。
 * 宿主须对按压区域施加 [trackUnifiedInteractiveChromeLayout]。
 */
@Stable
class UnifiedInteractiveChromeLayoutHandle(
    val screenSizePx: IntSize,
) {
    var contentSizePx by mutableStateOf(IntSize.Zero)

    fun contentSize(): IntSize = contentSizePx
}

@Composable
fun rememberUnifiedInteractiveChromeLayout(): UnifiedInteractiveChromeLayoutHandle {
    val screenSizePx = rememberUnifiedInteractiveChromeScreenSizePx()
    return remember(screenSizePx) { UnifiedInteractiveChromeLayoutHandle(screenSizePx) }
}

fun Modifier.trackUnifiedInteractiveChromeLayout(
    handle: UnifiedInteractiveChromeLayoutHandle,
): Modifier = onSizeChanged { handle.contentSizePx = it }

/** 面板内可激活热区注册表：跟手预选中 + 松手时按触点坐标命中并触发对应 [onActivate]。 */
@Stable
class UnifiedInteractiveChromePanelHitRegistry internal constructor() {
    internal data class HitZone(
        val key: Any,
        val rect: Rect,
        val onActivate: () -> Unit,
    )

    private val zones = mutableStateListOf<HitZone>()

    /** 手指当前悬停的热区 key；未命中或未按压时为 null。 */
    var previewedKey by mutableStateOf<Any?>(null)
        internal set

    internal fun updateZone(key: Any, rect: Rect, onActivate: () -> Unit) {
        val idx = zones.indexOfFirst { it.key == key }
        val zone = HitZone(key, rect, onActivate)
        if (idx >= 0) {
            zones[idx] = zone
        } else {
            zones.add(zone)
        }
    }

    internal fun removeZone(key: Any) {
        zones.removeAll { it.key == key }
        if (previewedKey == key) previewedKey = null
    }

    internal fun hitTestKey(pointInPanel: Offset): Any? =
        zones.lastOrNull { it.rect.contains(pointInPanel) }?.key

    internal fun hitTest(pointInPanel: Offset): (() -> Unit)? =
        zones.lastOrNull { it.rect.contains(pointInPanel) }?.onActivate

    internal fun clearPreview() {
        previewedKey = null
    }
}

@Composable
fun rememberUnifiedInteractiveChromePanelHitRegistry(): UnifiedInteractiveChromePanelHitRegistry =
    remember { UnifiedInteractiveChromePanelHitRegistry() }

internal val LocalUnifiedInteractiveChromePanelHitRegistry =
    staticCompositionLocalOf<UnifiedInteractiveChromePanelHitRegistry?> { null }

internal val LocalUnifiedInteractiveChromePanelRootCoordinates =
    staticCompositionLocalOf<LayoutCoordinates?> { null }

/**
 * 当前面板手指悬停的热区 key（预选中）；未按压或未命中时为 null。
 * 多选项子项用 [unifiedInteractiveChromeHitZonePreviewed] 判断自身是否预选中。
 */
val LocalUnifiedInteractiveChromePreviewedHitKey =
    staticCompositionLocalOf<Any?> { null }

/** 当前热区 [key] 是否处于手指预选中（未提交选中，松手后可激活的隐喻）。 */
@Composable
fun unifiedInteractiveChromeHitZonePreviewed(key: Any): Boolean {
    val previewed = LocalUnifiedInteractiveChromePreviewedHitKey.current
    return previewed != null && previewed == key
}

/**
 * 把热区坐标换到面板根。B→C 重组时 [onGloballyPositioned] / [SideEffect] 可能碰到已卸下节点，
 * [LayoutCoordinates.localPositionOf] 会 NPE（NodeCoordinator wrappedBy 为空）。
 */

internal fun LayoutCoordinates.localPositionOfOrNull(
    other: LayoutCoordinates,
    offset: Offset = Offset.Zero,
): Offset? {
    if (!isAttached || !other.isAttached) return null
    return try {
        localPositionOf(other, offset)
    } catch (_: NullPointerException) {
        null
    } catch (_: IllegalStateException) {
        null
    }
}

internal fun LayoutCoordinates.toRectInRootOrNull(root: LayoutCoordinates?): Rect? {
    val inRoot = root?.localPositionOfOrNull(this) ?: return null
    return Rect(
        inRoot,
        Offset(
            inRoot.x + size.width.toFloat(),
            inRoot.y + size.height.toFloat(),
        ),
    )
}

/**
 * 在 frosted 面板 [UnifiedInteractiveChromePanelHost] 内注册子项热区；
 * 手指在底板内滑到热区并松手时由面板手势触发 [onActivate]（替代子项 [clickable]）。
 *
 * 同时把热区登记进面板手势命中表。
 *
 * 根因约束（编辑底栏「有光晕无删除」）：
 * 1. 面板 [unifiedInteractiveChromePanelPointerTracker] 在 Initial 通吃整段手势，
 *    子项 [clickable] **不会**收到完整点击，只能靠本热区松手激活。
 * 2. 禁止在 [enabled]=false 时短路掉 [onGloballyPositioned]：否则永远采不到坐标，
 *    之后 enabled 变 true 也可能不回调，热区表空 → hitTest miss（光晕仍在）。
 * 3. [onActivate] 必须 [rememberUpdatedState]，禁止只在 positioned 时捕获过期闭包。
 */
@Composable
fun Modifier.unifiedInteractiveChromeOuterTransform(
    state: UnifiedInteractiveChromeState,
    enabled: Boolean,
    spec: UnifiedInteractiveChromeSpec,
    /** false=中心枢轴（圆形按钮）；true=按压原点枢轴（胶囊标签，默认）。 */
    pivotEnabled: Boolean = true,
    /** !enabled 时的 alpha；null=不设（由调用方或 Host 管 disabled）。 */
    disabledAlpha: Float? = null,
    /** false=不挂 elevatedLayer（zIndex 变化分离到外层，避免 frosted glass 重组闪动）。 */
    elevateEnabled: Boolean = true,
): Modifier {
    state.AnimateInteractiveChromePressScale(
        enabled = enabled,
        pressedScaleMin = spec.pressedScaleMin,
        pressedScaleMax = spec.pressedScaleMax,
    )
    state.AnimateInteractiveChromeDeform(enabled = enabled)
    val elevate = enabled && elevateEnabled && state.shouldElevate
    return this
        .then(if (elevateEnabled) Modifier.unifiedInteractiveChromeElevatedLayer(elevate) else Modifier)
        .graphicsLayer {
            // 动画值只在图层阶段读：按压、拖动、回弹期间只改图层属性，组件内容不重组。
            val scale = state.currentAnimatedPressScale
            val deform = state.currentAnimatedDeform
            clip = false
            if (pivotEnabled) {
                val pivot = state.deformPivotNormalized
                transformOrigin = TransformOrigin(pivot.x, pivot.y)
            }
            translationX = deform.translationX
            translationY = deform.translationY
            scaleX = scale * deform.scaleX
            scaleY = scale * deform.scaleY
            if (!enabled && disabledAlpha != null) {
                alpha = disabledAlpha
            }
        }
}

/**
 * 静止态可跳过组合 PressGlow（密集 Tag 省成本）；按压/消散期必须组合。
 * 面板 / 默认 Host 用 [InteractiveChromePressGlowComposition.Resident] 常驻，
 * 避免「按下才挂载 → reveal 直接落在 1」。
 */
