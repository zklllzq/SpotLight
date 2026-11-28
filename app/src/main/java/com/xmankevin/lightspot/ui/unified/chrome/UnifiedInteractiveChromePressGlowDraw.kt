package com.xmankevin.lightspot.ui.unified.chrome
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.drawscope.scale
import com.xmankevin.lightspot.ui.unified.hdr.GlowCoreBlobOffsetOfRadius
import com.xmankevin.lightspot.ui.unified.hdr.GlowCoreBlobOuterReachOfRadius
import com.xmankevin.lightspot.ui.unified.hdr.GlowMotionTrailIdleStrength
import com.xmankevin.lightspot.ui.unified.hdr.glowBlobFractionToFieldT
import com.xmankevin.lightspot.ui.unified.hdr.glowBreathOffsetPulse
import com.xmankevin.lightspot.ui.unified.hdr.glowBreathSpinRad
import com.xmankevin.lightspot.ui.unified.hdr.glowCombinedEnvelope
import com.xmankevin.lightspot.ui.unified.hdr.glowMotionStretch
import com.xmankevin.lightspot.ui.unified.hdr.glowMotionTrailStrength
import com.xmankevin.lightspot.ui.unified.hdr.sdrGlowBreathAlphaMul
import com.xmankevin.lightspot.ui.unified.hdr.sdrGlowBreathRadiusMul
import kotlin.math.abs
import android.content.Context
import android.content.pm.ActivityInfo
import android.os.Build
import android.view.Display
import android.view.Window
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.util.lerp
import com.xmankevin.lightspot.ui.unified.hdr.GlowNeighborhood
import com.xmankevin.lightspot.ui.unified.hdr.glowNeighborhoodOrNull
import com.xmankevin.lightspot.ui.unified.hdr.glowPerturbationLobeAngles
import com.xmankevin.lightspot.ui.unified.hdr.interactiveChromeGlowFadeIn
import com.xmankevin.lightspot.ui.unified.hdr.interactiveChromeGlowFadeOut
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

/** 松手末段的峰值下限（`softPeakAlphaMul` 的落点）：HDR / SDR / 受光带三处共用同一个值。 */
internal const val InteractiveChromeGlowReleasePeakAlphaFloor = 0.48f

/**
 * SDR 路径光晕的**中心峰值 alpha 基准**（未乘淡入淡出与 `softPeakAlphaMul`）。
 */
internal fun interactiveChromeSdrGlowPeakAlphaBase(
    palette: InteractiveChromeHdrGlowPalette,
    onGradientChrome: Boolean,
): Float {
    val useHdrAdditive = palette.hdrCapable && palette.peak > 1.01f
    return when {
        useHdrAdditive && palette.hdrUsesWhite -> 0.95f
        useHdrAdditive -> 0.82f
        onGradientChrome -> 0.72f
        else -> 0.66f
    }
}

internal data class InteractiveChromeHdrGlowPalette(
    val peak: Float,
    val hdrCapable: Boolean,
    val tint: Color,
    /** 亮/暗色统一：超白 HDR（ExtendedSrgb 等通道峰值）。 */
    val hdrUsesWhite: Boolean,
)

/** HDR 屏走加色混合（[androidx.compose.ui.graphics.BlendMode.Plus]），否则普通叠加。 */
internal fun InteractiveChromeHdrGlowPalette.usesHdrAdditive(): Boolean = hdrCapable && peak > 1.01f

/** HDR 屏按压光晕层（`fs_hdr_glow.frag`）中心的峰值倍率。 */
internal const val InteractiveChromeHdrGlowLayerPeak = 4.0f

/** HDR 光晕层的底色：暗色超白，亮色主题浅蓝。 */
internal fun InteractiveChromeHdrGlowPalette.glowLayerBaseColor(): Color =
    if (hdrUsesWhite) Color.White else tint

/**
 * 与按压光晕同色的线状光（分割线光缝）在 [alpha] 下的颜色，配合普通叠加（SrcOver）画。
 * HDR 屏与光晕层同一套上色：底色 × [InteractiveChromeHdrGlowLayerPeak]、预乘普通叠加——不能用加色混合，
 * 亮底上加色会把蓝冲成白，和按压光对不上。非 HDR 屏与 [interactiveChromePaletteGlowColor] 相同。
 */
internal fun interactiveChromeGlowLayerMatchedColor(palette: InteractiveChromeHdrGlowPalette, alpha: Float): Color {
    val a = alpha.coerceIn(0f, 1f)
    if (!palette.hdrCapable) return palette.tint.copy(alpha = a)
    val base = palette.glowLayerBaseColor().convert(ColorSpaces.ExtendedSrgb)
    val p = InteractiveChromeHdrGlowLayerPeak
    return Color(base.red * p, base.green * p, base.blue * p, a, ColorSpaces.ExtendedSrgb)
}

/** 按压光在 [alpha] 下的颜色（软件光晕路径）。 */
internal fun interactiveChromePaletteGlowColor(palette: InteractiveChromeHdrGlowPalette, alpha: Float): Color {
    val a = alpha.coerceIn(0f, 1f)
    return when {
        // 超白 HDR：ExtendedSrgb 等通道峰值（DisplayP3 会钳 1 丢掉 peak）
        palette.usesHdrAdditive() && palette.hdrUsesWhite -> Color(
            palette.peak,
            palette.peak,
            palette.peak,
            a,
            ColorSpaces.ExtendedSrgb,
        )
        // 主题色 HDR：RGB 等比放大，色相不变
        palette.usesHdrAdditive() -> interactiveChromeThemeHdrGlowColor(
            tint = palette.tint,
            peak = palette.peak,
            alpha = a,
        )
        // 非 HDR：白 / 主题色仅调 alpha
        else -> palette.tint.copy(alpha = a)
    }
}

/**
 * 主题色 HDR（历史路径保留）：在 [ColorSpaces.ExtendedSrgb] 内对 RGB **等比例**乘 [peak]，色相不变。
 * 禁止用 DisplayP3 乘 peak（分量会被钳到 1 → 偏色）；禁止单通道偏置。
 * 当前按压光晕亮/暗色均走超白 HDR，不再用本函数上色。
 */
internal fun interactiveChromeThemeHdrGlowColor(
    tint: Color,
    peak: Float,
    alpha: Float,
): Color {
    val a = alpha.coerceIn(0f, 1f)
    val p = peak.coerceAtLeast(1f)
    if (p <= 1.001f) return tint.copy(alpha = a)
    val c = tint.convert(ColorSpaces.ExtendedSrgb)
    return Color(
        red = c.red * p,
        green = c.green * p,
        blue = c.blue * p,
        alpha = a,
        colorSpace = ColorSpaces.ExtendedSrgb,
    )
}

/** 校验主题色 HDR 是否保持 RGB 相对比例（不偏色）。 */
internal fun interactiveChromeThemeHdrPreservesChromaticity(
    tint: Color,
    peak: Float,
    epsilon: Float = 2e-3f,
): Boolean {
    val p = peak.coerceAtLeast(1f)
    if (p <= 1.001f) return true
    val base = tint.convert(ColorSpaces.ExtendedSrgb)
    val hdr = interactiveChromeThemeHdrGlowColor(tint, p, alpha = 1f)
    val maxBase = maxOf(base.red, base.green, base.blue, 1e-5f)
    val maxHdr = maxOf(hdr.red, hdr.green, hdr.blue, 1e-5f)
    return abs(base.red / maxBase - hdr.red / maxHdr) <= epsilon &&
        abs(base.green / maxBase - hdr.green / maxHdr) <= epsilon &&
        abs(base.blue / maxBase - hdr.blue / maxHdr) <= epsilon
}

@Composable
internal fun rememberInteractiveChromeHdrGlowPalette(onGradientChrome: Boolean): InteractiveChromeHdrGlowPalette {
    val hdrCapable = rememberInteractiveChromeHdrDisplayCapable()
    // 暗色超白 HDR；亮色按压光为浅蓝 #4080FF。非 HDR 屏 peak=1。
    val peak = when {
        hdrCapable && onGradientChrome -> 3.6f
        hdrCapable -> 3.4f
        else -> 1.0f
    }
    val dark = androidx.compose.foundation.isSystemInDarkTheme()
    val tint = if (dark) Color.White else Color(0xFF4080FF)
    return remember(peak, hdrCapable, dark) {
        InteractiveChromeHdrGlowPalette(
            peak = peak,
            hdrCapable = hdrCapable,
            tint = tint,
            hdrUsesWhite = dark,
        )
    }
}

@Composable
internal fun rememberInteractiveChromeHdrDisplayCapable(): Boolean {
    val view = LocalView.current
    return remember(view) {
        val display: Display? = view.display
        val hardwareHdr = when {
            display == null -> false
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> {
                display.mode?.supportedHdrTypes?.isNotEmpty() == true
            }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.N -> {
                @Suppress("DEPRECATION")
                (display.hdrCapabilities?.supportedHdrTypes?.isNotEmpty() == true)
            }
            else -> false
        }
        if (!hardwareHdr) return@remember false
        // 窗口未切到 HDR 时，peak>1 会被夹成普通白
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mode = view.context.findActivityWindow()?.colorMode
            // 找不到 Activity 窗口时仍按硬件 HDR 能力走（MainActivity 已设 COLOR_MODE_HDR）
            mode == null || mode == ActivityInfo.COLOR_MODE_HDR
        } else {
            true
        }
    }
}

internal fun android.content.Context.findActivityWindow(): Window? {
    var ctx: android.content.Context? = this
    while (ctx is android.content.ContextWrapper) {
        if (ctx is android.app.Activity) return ctx.window
        ctx = ctx.baseContext
    }
    return null
}

/**
 * SDR 光晕的 alpha 包络。
 *
 * 1.4.7.13（需求 4）：形状改由 [glowCombinedEnvelope] 单点提供，与 HDR shader 同一套系数（原先两条路径
 * 各写一份）。归一方向取 HDR 的**窄核**——SDR 原来那条宽核用到 HDR 上，真机实测「按一下就照亮整个组件」
 * 被否决，柔化改由叠加项（次级 halo / 偏心柔球 / 拖尾）承担。这里只负责乘上 SDR 自己的峰值上限
 * [peakAlpha] —— 故 `radiusFraction = 0` 处仍恰为 `peakAlpha`，**峰值与改造前逐位相同**（mem-076）。
 *
 * @param radiusFraction 相对**单球归零半径**（= 主层羽化半径 × [GlowCoreBlobOuterReachOfRadius]）的比例
 */
internal fun interactiveChromeGlowAlphaEnvelope(radiusFraction: Float, peakAlpha: Float): Float =
    (peakAlpha * glowCombinedEnvelope(glowBlobFractionToFieldT(radiusFraction)))
        .coerceIn(0f, peakAlpha)

internal fun interactiveChromeGlowFeatherStops(
    peakAlpha: Float,
    glowColor: (Float) -> Color,
): Array<Pair<Float, Color>> {
    // 外缘加密采样，减轻径向渐变色带；1.8× 外扩后中段也加密，避免主层/次级 halo 交接处出现台阶
    val fractions = floatArrayOf(
        0.00f, 0.02f, 0.04f, 0.07f, 0.10f, 0.14f, 0.18f, 0.23f, 0.28f,
        0.34f, 0.40f, 0.46f, 0.52f, 0.58f, 0.64f, 0.70f, 0.76f,
        0.82f, 0.87f, 0.92f, 0.96f, 0.985f, 1.00f,
    )
    return fractions.map { f ->
        if (f >= 1f) {
            f to Color.Transparent
        } else {
            f to glowColor(interactiveChromeGlowAlphaEnvelope(f, peakAlpha))
        }
    }.toTypedArray()
}

internal fun DrawScope.drawInteractiveChromeSoftGlow(
    center: Offset,
    baseRadius: Float,
    intensity: Float,
    palette: InteractiveChromeHdrGlowPalette,
    onGradientChrome: Boolean,
    uniformScale: Float = 1f,
    featherRadiusMul: Float = 1f,
    softPeakAlphaMul: Float = 1f,
    /** 运动方向单位向量与拖尾强度（与 HDR 的 `uMotion` 同源；强度 0 时不画拖尾瓣）。 */
    trailDir: Offset = Offset.Zero,
    trailStrength: Float = 0f,
    /** 按压期呼吸秒；静止按住也推进，与 HDR `uBreath` 同源。 */
    breathSec: Float = 0f,
) {
    val i = intensity.coerceIn(0f, 1f)
    if (i <= 0.002f || baseRadius <= 0.5f || uniformScale <= 0.001f) return
    // SDR Canvas 专用可见呼吸：不改 HDR shader / 包络场。breathSec=0 时倍率为 1。
    val sdrBreathAlphaMul = sdrGlowBreathAlphaMul(breathSec)
    val sdrBreathRadiusMul = sdrGlowBreathRadiusMul(breathSec)

    val useHdrAdditive = palette.usesHdrAdditive()
    fun glowColor(alphaScale: Float): Color = interactiveChromePaletteGlowColor(palette, alphaScale * i)

    // HDR 超白：中心几乎实白；非 HDR / 主题色路径略降（基准与受光带共用同一函数）
    val peakAlpha = interactiveChromeSdrGlowPeakAlphaBase(palette, onGradientChrome) *
        softPeakAlphaMul.coerceIn(0.35f, 1.2f) *
        sdrBreathAlphaMul

    val featherRadius = baseRadius * 1.72f * featherRadiusMul.coerceAtLeast(0.8f) * sdrBreathRadiusMul
    // 次级 halo 已并入包络（归零处在 1.8× 主层半径），有符号距离场再外推一个球半径：
    // 绘制半径须一并外扩，否则会在包络尚未归零处切出硬环
    val outerRadius = featherRadius * GlowCoreBlobOuterReachOfRadius
    val blendMode = if (useHdrAdditive) BlendMode.Plus else BlendMode.SrcOver

    /**
     * 一颗偏心柔球：与主球**剖面完全相同**（有符号距离下四颗球共用一条曲线），只差圆心。
     *
     * HDR 在距离场域用 smooth-min 取并集；SDR 的径向渐变只能逐个画，故用 [BlendMode.Lighten]（逐通道
     * max）近似并集——这是唯一既不压暗也不提亮的选择：
     * - `Plus` 会在球与主球重叠处相加，把峰值冲过上限
     * - `SrcOver` 会用球的半透明色**覆盖**更亮的主球，在球边留下暗圈（改造前即此问题）
     *
     * 取 max 与 HDR 的 smooth-min 只差交界处那一点圆角（`k` 宽度内），SDR 无法逐像素求场，此为可接受近似。
     */
    fun DrawScope.drawCoreBlob(blobCenter: Offset, blobOuter: Float) {
        if (blobOuter <= 0.5f) return
        drawCircle(
            brush = Brush.radialGradient(
                colorStops = interactiveChromeGlowFeatherStops(peakAlpha, ::glowColor),
                center = blobCenter,
                radius = blobOuter,
            ),
            radius = blobOuter,
            center = blobCenter,
            blendMode = BlendMode.Lighten,
        )
    }

    scale(uniformScale, uniformScale, center) {
        drawCircle(
            brush = Brush.radialGradient(
                colorStops = interactiveChromeGlowFeatherStops(peakAlpha, ::glowColor),
                center = center,
                radius = outerRadius,
            ),
            radius = outerRadius,
            center = center,
            // Plus：HDR 亮度加到底色上；SrcOver 半透明叠亮底会发灰/发脏
            blendMode = blendMode,
        )

        // 非正圆的**核**：沿谐波凸起方向摆偏心柔球做并集。半径调制随 t→0 归零、做不出非圆的核，故核的
        // 非圆只能由柔球承担（见 [GlowPolarPerturbationAmplitude] 文档）。
        val blobDistance = featherRadius * GlowCoreBlobOffsetOfRadius * glowBreathOffsetPulse(breathSec)
        val spin = glowBreathSpinRad(breathSec)
        interactiveChromeGlowLobeAngles.forEach { angle ->
            val a = angle + spin
            drawCoreBlob(
                blobCenter = Offset(
                    x = center.x + cos(a) * blobDistance,
                    y = center.y + sin(a) * blobDistance,
                ),
                blobOuter = outerRadius,
            )
        }

        // 绒毛拖尾：在运动**反方向**再摆一颗同比放大的柔球。HDR 是把坐标沿运动反向压缩（整团拉长），
        // SDR 的径向渐变各向同性、无法做半边拉伸，故以「拉远 + 放大的尾球」近似同一朝向的拖尾。
        val ts = trailStrength.coerceIn(0f, 1f)
        val dirLen = hypot(trailDir.x, trailDir.y)
        if (ts > GlowMotionTrailIdleStrength && dirLen > 0.0001f) {
            val ux = trailDir.x / dirLen
            val uy = trailDir.y / dirLen
            val stretch = glowMotionStretch(ts)
            drawCoreBlob(
                blobCenter = Offset(
                    x = center.x - ux * blobDistance * stretch,
                    y = center.y - uy * blobDistance * stretch,
                ),
                blobOuter = outerRadius * stretch,
            )
        }
    }
}

/** 极角扰动的凸起方向：确定性结果，进程内算一次即可。 */
internal val interactiveChromeGlowLobeAngles: List<Float> by lazy { glowPerturbationLobeAngles() }

/**
 * 滞后向量 → 光点的可空邻域子对象（design D19）。
 *
 * 静止时返回 `null`：不构造对象；shader 侧 `uMotion` 清零后走普通欧氏距离。
 */
internal fun glowPointNeighborhood(
    lagPx: Offset,
    radiusPx: Float,
): GlowNeighborhood? {
    val lagLen = hypot(lagPx.x, lagPx.y)
    val strength = glowMotionTrailStrength(lagLen, radiusPx)
    val hasTrail = strength > GlowMotionTrailIdleStrength && lagLen > 0.0001f
    return glowNeighborhoodOrNull(
        motionDirX = if (hasTrail) lagPx.x / lagLen else 0f,
        motionDirY = if (hasTrail) lagPx.y / lagLen else 0f,
        motionStrength = if (hasTrail) strength else 0f,
    )
}
