package com.xmankevin.lightspot.ui.unified.hdr

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * 按压光晕柔化的**唯一几何真值**（v14713 需求 4）。
 *
 * HDR 路径（`assets/shaders/fs_hdr_glow.frag`）与 SDR 路径（`drawInteractiveChromeSoftGlow` 的
 * `Brush.radialGradient`）此前各写一套包络：GLSL 用 `sigma=0.28 / tail^4.5`（窄核陡衰减），Kotlin 用
 * `sigma=0.78 / tail^1.65 × edgeSoft`（宽核缓尾）。同一交互两条路径形态不同，须归一。
 *
 * **归一方向：窄核**。曾一度统一到宽核那条，真机实测被否决——宽核把亮核半高半径从 0.144 拉到 0.487
 * （3.4×）、可见外缘（α>2%）从 0.50 拉到 1.48（近 3×，越过组件对角），观感为「按一下就照亮整个组件」，
 * 且宽核与次级 halo 在 `t=1` 处的导数拐点被看成「分了三层」。需求原文是「在**既有基础上**叠加」，HDR 的
 * 既有基础就是这条窄核（原注释即写明「远离触点的背板区域 alpha 极低不刺眼」「不『全照亮』」），故窄核是
 * 基线、不是待修的缺陷。
 *
 * 于是「柔化」由三件**叠加项**承担，而非把核摊宽：次级 halo（外圈层次）、偏心柔球融合（非圆核）、运动
 * 拖尾。峰值按构造不变——包络归一为**单位峰值**函数，两条路径各自乘自己的峰值上限（HDR 0.66、SDR
 * `peakAlpha`）（mem-076 / mem-087：柔化不得变相降亮，也不得变相提亮）。
 *
 * GLSL 无法调用 Kotlin，故 `.frag` 内镜像同一组系数，由
 * [com.xmankevin.lightspot.ui.unified.InteractiveChromeGlowSoftnessRegressionTest] 逐个字面量比对锁死。
 */

/** 包络高斯核宽度（相对羽化半径）。须远小于被否决的 0.78 宽核。 */
internal const val GlowEnvelopeGaussianSigma = 0.28f

/** 高斯项在指数上的收紧系数。 */
internal const val GlowEnvelopeGaussianFalloff = 2.6f

/** 平滑尾项指数；>1 使 `t=1` 处值与导数同时归零，无需再乘外缘衰减即为 C1 连续。 */
internal const val GlowEnvelopeTailPower = 4.5f

/** 高斯项权重；与 [GlowEnvelopeTailWeight] 之和须为 1，保证 t=0 时包络恰为 1。 */
internal const val GlowEnvelopeGaussianWeight = 0.55f

/** 平滑尾项权重。 */
internal const val GlowEnvelopeTailWeight = 0.45f

/**
 * 轮廓偏离正圆的幅度（相对光晕半径），D14 区间 **±0.06 – ±0.10**。
 *
 * >0.10 边缘会出现「破口」，<0.06 肉眼无法察觉非圆。
 *
 * **本值同时定标两套机制**，两者各管一段半径，故任一等高线上的偏离都不超过本值：
 * - [glowPolarPerturbation] 按极角调制半径，负责**外圈**轮廓非圆——直接用本值作幅度
 * - [GlowCoreBlobOffsetOfRadius] 偏心柔球瓣心距，负责**亮核**非圆——瓣心距 0.15 在 α=0.5 等高线上量出
 *   0.093 偏离（间接达成，由单测**实测**等高线后断言落在 [GlowContourDeviationBand] 内）
 *
 * 半径调制的效果随 `t → 0` 归零（保峰值的必然结果），故它**做不出非圆的核**——真机实测「整个光晕还是以
 * 圆形为核心」正是这一结构性后果，非调参可解。核的非圆改由柔球融合承担，见 [glowCoreFieldT]。
 */
const val GlowPolarPerturbationAmplitude = 0.085f

/**
 * D14 授权的「轮廓偏离正圆」区间。
 *
 * 下限之下肉眼分辨不出非圆，上限之上边缘出现破口。[GlowPolarPerturbationAmplitude] 是本区间内选定的运行
 * 值，**不是区间上限**——单测断言等高线实测偏离时须对齐本区间，别拿运行值当上界。
 */
val GlowContourDeviationBand = 0.06f..0.10f

/** 次级 halo 半径倍率（D14：**1.8×** 主层）。 */
const val GlowSecondaryHaloRadiusMultiplier = 1.8f

/** 次级 halo alpha 倍率（相对主层）；只加层次不抬峰值，见 [glowCombinedEnvelope]。 */
const val GlowSecondaryHaloAlphaMultiplier = 0.28f

/** 拖尾长度上限（D14：**1.6×** 半径），随滞后量线性趋近。 */
const val GlowMotionTrailMaxLengthOfRadius = 1.6f

/**
 * 滞后量达到「半径 × 本值」时拖尾拉满（辅助比例，非 D14 表内项）。
 *
 * 拖尾强度不取瞬时速度：速度需要采样时间戳，手指停住后无 pointer 事件、无重组，尾巴会残留。改由
 * 「触点 − spring 滞后点」的滞后向量驱动——滞后由 spring 自然收敛到 0，停手即无尾，且每帧有重组驱动。
 */
const val GlowMotionTrailLagFullOfRadius = 0.35f

/** 拖尾强度低于此值视为静止：不构造 [GlowNeighborhood]，保持无邻域路径零分配（D19）。 */
internal const val GlowMotionTrailIdleStrength = 0.02f

/** 极角扰动三次谐波的频率与相位；整数频率保证 2π 周期，±π 处无接缝。 */
private const val PerturbFreq1 = 3f
private const val PerturbFreq2 = 5f
private const val PerturbFreq3 = 8f
private const val PerturbPhase1 = 0.7f
private const val PerturbPhase2 = 2.1f
private const val PerturbPhase3 = 4.3f
private const val PerturbWeight1 = 0.5f
private const val PerturbWeight2 = 0.3f
private const val PerturbWeight3 = 0.2f

/**
 * 主包络：**单位峰值**（`f(0) = 1`），`t ≥ 1` 处为 0，区间内单调递减。
 *
 * 形态即窄核（`sigma=0.28 / tail^4.5`）。核心边靠次级 halo 与更大的柔球融合宽度去盖，不把核摊宽。
 *
 * 尾项指数 4.5 > 1 使 `t = 1` 处值与导数同时为 0，曲线 C1 连续，无需再乘外缘衰减项（那一项会把中场额外
 * 抬亮，正是「分层」的来源之一）。
 */
fun glowPrimaryEnvelope(t: Float): Float {
    if (t <= 0f) return 1f
    if (t >= 1f) return 0f
    val gaussian = exp(-((t / GlowEnvelopeGaussianSigma) * (t / GlowEnvelopeGaussianSigma)) * GlowEnvelopeGaussianFalloff)
    val tail = (1f - t).pow(GlowEnvelopeTailPower)
    return (GlowEnvelopeGaussianWeight * gaussian + GlowEnvelopeTailWeight * tail).coerceIn(0f, 1f)
}

/**
 * 次级 halo：把主包络按 [GlowSecondaryHaloRadiusMultiplier] 拉宽后按
 * [GlowSecondaryHaloAlphaMultiplier] 压低，负责外圈层次。
 *
 * 归零处在 `t = 1.8`，故调用方的采样范围（GL quad / SDR drawCircle 半径）须覆盖到 1.8× 羽化半径，
 * 否则会在 `t = 1` 处切出硬环。
 */
fun glowSecondaryEnvelope(t: Float): Float =
    GlowSecondaryHaloAlphaMultiplier * glowPrimaryEnvelope(t / GlowSecondaryHaloRadiusMultiplier)

/**
 * 主层 + 次级 halo 的合成包络。
 *
 * 用 `p + s·(1 − p)`（over 合成）而非 `p + s`：中心处 `p = 1` ⇒ 次级项贡献恰为 0，**峰值不被抬高**
 * （D14「只加层次不抬整体峰值」）；外圈 `p → 0` 时次级项才显现。合成结果单调递减且始终 ≤ 1。
 */
fun glowCombinedEnvelope(t: Float): Float {
    val p = glowPrimaryEnvelope(t)
    if (p >= 1f) return 1f
    val s = glowSecondaryEnvelope(t)
    return (p + s * (1f - p)).coerceIn(0f, 1f)
}

/** 合成包络归零处（相对主层羽化半径）：采样范围与影响矩形都须覆盖到此倍率。 */
const val GlowCombinedEnvelopeOuterReach = GlowSecondaryHaloRadiusMultiplier

/**
 * 按压期呼吸：极角谐波相位漂移（rad/s）。三路不同速，轮廓像绒毛在微风里改形，不抬峰值。
 * GLSL `fs_hdr_glow.frag` 必须逐字面量镜像。
 */
const val GlowBreathPolarFreq1 = 1.7f
const val GlowBreathPolarFreq2 = -2.3f
const val GlowBreathPolarFreq3 = 0.9f

/** 柔球瓣整体慢旋（rad/s）。 */
const val GlowBreathBlobSpinRadPerSec = 1.15f

/** 瓣心距呼吸幅度（相对 [GlowCoreBlobOffsetOfRadius]）。 */
const val GlowBreathOffsetPulseAmp = 0.30f

/** 瓣心距呼吸角频（rad/s）。 */
const val GlowBreathOffsetPulseRadPerSec = 2.1f

/**
 * 极角扰动系数：把「正圆」半径按角度调制成 `[1 − A, 1 + A]` 内的起伏，A 为
 * [GlowPolarPerturbationAmplitude]。
 *
 * 三次谐波权重和为 1，故极值恰好落在 `1 ± A`，不会越界。整数频率 ⇒ 2π 周期 ⇒ `±π` 无接缝。
 * [breathSec] 只改相位，不改幅度，故峰值与偏离带宽与静止时相同。
 */
fun glowPolarPerturbation(angleRad: Float, breathSec: Float = 0f): Float {
    val n = PerturbWeight1 * sin(PerturbFreq1 * angleRad + PerturbPhase1 + breathSec * GlowBreathPolarFreq1) +
        PerturbWeight2 * sin(PerturbFreq2 * angleRad + PerturbPhase2 + breathSec * GlowBreathPolarFreq2) +
        PerturbWeight3 * sin(PerturbFreq3 * angleRad + PerturbPhase3 + breathSec * GlowBreathPolarFreq3)
    return 1f + GlowPolarPerturbationAmplitude * n
}

/** 呼吸相位 → 柔球整体旋转角。 */
fun glowBreathSpinRad(breathSec: Float): Float = breathSec * GlowBreathBlobSpinRadPerSec

/** 呼吸相位 → 瓣心距倍率（1 ± [GlowBreathOffsetPulseAmp]）。 */
fun glowBreathOffsetPulse(breathSec: Float): Float =
    1f + GlowBreathOffsetPulseAmp * sin(breathSec * GlowBreathOffsetPulseRadPerSec)

/**
 * SDR Canvas **专用**可见呼吸。不进入 `fs_hdr_glow.frag`，不改上面与 shader 锁死的相位系数。
 *
 * HDR 开时呼吸由 GL `uBreath` + extended range 承担；SDR 几何相位幅度是亚像素，必须另调
 * 绘制强度与羽化半径才看得见。包络函数 [glowCombinedEnvelope] 峰值仍为 1。
 */
internal const val SdrGlowBreathAlphaAmp = 0.18f
internal const val SdrGlowBreathRadiusAmp = 0.10f
internal const val SdrGlowBreathAlphaRadPerSec = 2.1f
internal const val SdrGlowBreathRadiusRadPerSec = 1.4f

/** SDR 绘制强度倍率：`1 ± [SdrGlowBreathAlphaAmp]`。`breathSec=0` 时恰为 1。 */
fun sdrGlowBreathAlphaMul(breathSec: Float): Float =
    1f + SdrGlowBreathAlphaAmp * sin(breathSec * SdrGlowBreathAlphaRadPerSec)

/** SDR 羽化半径倍率：`1 ± [SdrGlowBreathRadiusAmp]`。`breathSec=0` 时恰为 1。 */
fun sdrGlowBreathRadiusMul(breathSec: Float): Float =
    1f + SdrGlowBreathRadiusAmp * sin(breathSec * SdrGlowBreathRadiusRadPerSec)

/**
 * 滞后量 → 拖尾强度（0..1）。
 *
 * `lagPx` 为「触点 − spring 滞后点」的模长，`radiusPx` 为主层羽化半径；比例化后小组件与大组件观感一致
 * （D14：不写死 dp）。用 smoothstep 起步，静止附近不会突然长出尾巴。
 */
fun glowMotionTrailStrength(lagPx: Float, radiusPx: Float): Float {
    if (radiusPx <= 0.001f || lagPx <= 0f) return 0f
    val x = (lagPx / (radiusPx * GlowMotionTrailLagFullOfRadius)).coerceIn(0f, 1f)
    return x * x * (3f - 2f * x)
}

/** 拖尾强度 → 沿运动反方向的拉伸倍率，上限 [GlowMotionTrailMaxLengthOfRadius]。 */
fun glowMotionStretch(strength: Float): Float =
    1f + strength.coerceIn(0f, 1f) * (GlowMotionTrailMaxLengthOfRadius - 1f)

/** 偏心柔球个数；与 [glowPerturbationLobeAngles] 取的凸起方向数一致，使两套机制的瓣朝向重合。 */
const val GlowCoreBlobCount = 3

/**
 * 偏心柔球瓣心距（相对主层羽化半径）。
 *
 * 与 [GlowCoreBlobRadiusOfRadius] 一同决定亮核轮廓：瓣方向核半径 ≈ 瓣心距 + 球半径，瓣间谷 ≈ 球半径。
 * 0.05 / 0.07 使**每一条**等高线（含 α=0.99 近峰值）偏离正圆都落在 [GlowContourDeviationBand] 内，
 * 无需为近峰值处申请 D14 例外。
 */
internal const val GlowCoreBlobOffsetOfRadius = 0.05f

/**
 * 偏心柔球自身半径（相对主层羽化半径），即**有符号**距离场里的球面偏移量。
 *
 * 取值受两头夹：过大则核整体被吹胖（重犯「照亮整个组件」）；过小则峰值平台缩成点、非圆无从体现。0.07 时
 * α≥0.99 平台半径 0.126、α=0.5 亮核半径 0.253–0.289（上限 0.30 内）、可见外缘 0.669–0.760（上限 0.80 内）。
 */
internal const val GlowCoreBlobRadiusOfRadius = 0.07f

/**
 * 柔球融合的 smooth-min 过渡宽度（**有符号距离**单位，同 [GlowCoreBlobRadiusOfRadius] 量纲）。
 *
 * **峰值保持与本值无关**：`glowSmoothMin(a, b, k) ≤ min(a, b)` 恒成立 ⇒ 并集内部（各球有符号距离 < 0）
 * 恒为负 ⇒ [glowPrimaryEnvelope] 对 `t ≤ 0` 返回 1.0 ⇒ 峰值对**任意** k 都逐位不变（D14）。
 *
 * 本值决定瓣与瓣之间的**颈部圆滑度**：过小则并集轮廓在交界出现折角（读作几个粘连的球）；0.05 与球半径同阶，
 * 三瓣与主球融成一条 C1 连续的轮廓。
 */
internal const val GlowCoreBlobSmoothUnionK = 0.05f

/**
 * 单颗球（主球或柔球）的 alpha 归零半径，相对主层羽化半径。
 *
 * 有符号距离下 `t = (dist − ρ) / (1 − ρ)`，令 `t = GlowCombinedEnvelopeOuterReach` 反解即得。SDR 用它算
 * 径向渐变的绘制半径：四颗球剖面完全相同、只差圆心，故共用同一组 colorStops。
 */
const val GlowCoreBlobOuterReachOfRadius: Float =
    GlowCoreBlobRadiusOfRadius + GlowCombinedEnvelopeOuterReach * (1f - GlowCoreBlobRadiusOfRadius)

/**
 * HDR shader 主包络的峰值上限（`.frag` 内 `clamp(0.66 * combined, ...)`）。
 *
 * 邻域受光带的强度是「光源自身光晕峰值」的固定倍率，HDR 路径下那个峰值就是本值 × `uAlpha`，故本常量是
 * 两处（Kotlin 组装 uniform / GLSL 求包络）共用的真值，不得各写一份。
 */
const val GlowHdrEnvelopePeakAlpha = 0.66f

/**
 * 光晕圆边覆盖率 AA（**局部** px）。须贴近背板 [UnifiedShapeAaFeatherPx]：
 * 加宽 alpha 会把背板圆边抹糊。刺边改由 [GlowShapeHdrPeakSoftPx] 只收 HDR 峰值，不收覆盖率。
 */
const val GlowShapeMaskAaPx = 3.5f

/**
 * 圆边内侧只把 HDR 峰值收到 1（局部 px），覆盖率与背板同一条 SDF。
 * 禁止再加「额外弧线」去盖台阶。
 */
const val GlowShapeHdrPeakSoftPx = 16f

/**
 * 把背板局部像素（圆角 / AA）变到 HDR 窗口空间。
 * 缩放取包围盒对局部尺寸的平均比，与 `localToWindow` 四角 AABB 一致。
 */
fun glowLocalPxToWindowPx(
    localPx: Float,
    localWidthPx: Float,
    localHeightPx: Float,
    windowWidthPx: Float,
    windowHeightPx: Float,
): Float {
    val sx = if (localWidthPx > 1f) windowWidthPx / localWidthPx else 1f
    val sy = if (localHeightPx > 1f) windowHeightPx / localHeightPx else 1f
    return localPx * ((sx + sy) * 0.5f).coerceAtLeast(0f)
}

/**
 * 按压淡入：`pressReveal` → 光晕强度（HDR 与 SDR 两条路径共用同一条曲线）。
 *
 * 原先两条路径各自内联同一式子，任一处调参就会让「同一次按压 HDR 与 SDR 亮度节奏不同」。
 */
internal fun interactiveChromeGlowFadeIn(pressReveal: Float): Float {
    val reveal = pressReveal.coerceIn(0f, 1f)
    return (1f - (1f - reveal).pow(2.2f)).coerceIn(0f, 1f)
}

/** 松手淡出：`releaseAnimProgress` → 光晕强度，与 [interactiveChromeGlowFadeIn] 同理共用。 */
internal fun interactiveChromeGlowFadeOut(releaseProgress: Float): Float {
    val t = releaseProgress.coerceIn(0f, 1f)
    return (1f - t.pow(2.2f)).coerceIn(0f, 1f)
}

/**
 * 把「相对单球归零半径的比例」换成有符号距离场的 `t`，供 SDR 的 colorStops 采样。
 *
 * `f = 0`（球心）⇒ `t = −ρ/(1−ρ) < 0` ⇒ 包络返回 1 ⇒ 峰值仍恰为 SDR 自己的上限（mem-076）。
 */
fun glowBlobFractionToFieldT(fraction: Float): Float =
    (fraction.coerceIn(0f, 1f) * GlowCoreBlobOuterReachOfRadius - GlowCoreBlobRadiusOfRadius) /
        (1f - GlowCoreBlobRadiusOfRadius)

/**
 * 极角扰动最强的若干凸起方向（弧度，升序），即**偏心柔球的瓣心方向**。
 *
 * 两套非圆机制共用同一组方向，凸起互相补强而非互相抵消：[glowPolarPerturbation] 在此方向上把外圈半径顶
 * 到最大，[glowCoreFieldT] 在同方向摆柔球把亮核顶出瓣。
 *
 * SDR 的 `Brush.radialGradient` 各向同性、无法逐角度改半径（`clipPath` 削轮廓会在梯度尚未归零处切出**硬
 * 边**，比正圆更差），故 SDR 把柔球逐个画成同形态径向渐变、按 over 合成近似场域 smooth-min，瓣心同样取本
 * 函数结果 —— 两条路径凸起朝向一致（与 STOP_1 `approximate-shared-curve` 同一取向）。
 *
 * 取样求极大值而非解析求解：谐波叠加的极值点无闭式解，且本函数结果确定、可单测。
 */
fun glowPerturbationLobeAngles(count: Int = 3): List<Float> {
    if (count <= 0) return emptyList()
    val samples = 180
    val step = (2f * PI_F) / samples
    val values = FloatArray(samples) { glowPolarPerturbation(-PI_F + it * step) }
    val maxima = ArrayList<Pair<Float, Float>>(count)
    for (i in 0 until samples) {
        val prev = values[(i - 1 + samples) % samples]
        val next = values[(i + 1) % samples]
        if (values[i] > prev && values[i] >= next) {
            maxima.add((-PI_F + i * step) to values[i])
        }
    }
    // 按凸起强度降序取前 count 个，再按角度升序输出（保证结果稳定可断言）
    return maxima.sortedByDescending { it.second }
        .take(count)
        .map { it.first }
        .sorted()
}

private const val PI_F = 3.1415927f

/**
 * 计入拖尾的等效距离：把「运动反方向」一侧的坐标按 [stretch] 压缩，使该侧包络延伸得更远（绒毛拖尾）。
 *
 * @param dx 采样点相对光晕中心的偏移
 * @param dirX 运动方向**单位**向量；为零向量时退化为普通欧氏距离
 *
 * 中心点（dx=dy=0）的返回值恒为 0，故**峰值不受拖尾影响**。
 */
fun glowTrailDistance(
    dx: Float,
    dy: Float,
    dirX: Float,
    dirY: Float,
    stretch: Float,
): Float {
    val dirLen = hypot(dirX, dirY)
    if (dirLen <= 0.0001f || stretch <= 1.0001f) return hypot(dx, dy)
    val ux = dirX / dirLen
    val uy = dirY / dirLen
    val along = dx * ux + dy * uy
    val perpX = dx - ux * along
    val perpY = dy - uy * along
    // along < 0 即位于运动反方向（尾侧）：压缩其等效距离 ⇒ 该侧亮度延伸更远
    val alongAdj = if (along < 0f) along / stretch else along
    return hypot(alongAdj, hypot(perpX, perpY))
}

/**
 * 柔球瓣心**单位**方向，布局 `[x0, y0, x1, y1, …]`，长度 `2 × GlowCoreBlobCount`。
 *
 * 谐波极值靠采样求得（见 [glowPerturbationLobeAngles]），结果恒定，故在此缓存一次，避免逐帧/逐像素重算。
 */
internal val GlowCoreBlobUnitDirections: FloatArray = run {
    val angles = glowPerturbationLobeAngles(GlowCoreBlobCount)
    FloatArray(angles.size * 2) { i ->
        val a = angles[i / 2]
        if (i % 2 == 0) cos(a) else sin(a)
    }
}

/**
 * 多项式 smooth-min：`k` 宽度内平滑过渡，超出即退化为普通 `min`。
 *
 * 距离场里的 smooth-min 就是 metaball 的 **smooth union**——两个场靠近时在交界处「鼓」出颈部。
 * 组件内光晕用它把主核与偏心柔球并成一颗不规则核，而不是邻域组件之间的胶体桥。
 */
fun glowSmoothMin(a: Float, b: Float, k: Float): Float {
    if (k <= 0f) return min(a, b)
    val h = ((k - abs(a - b)) / k).coerceAtLeast(0f)
    return min(a, b) - h * h * k * 0.25f
}

/**
 * 光晕的**归一化距离场**：主球 + [GlowCoreBlobCount] 个偏心柔球做 smooth union，并计入极角扰动与运动拖尾。
 *
 * 返回值即包络函数的自变量 `t`（1.0 = 主层羽化半径）。调用方再喂给 [glowCombinedEnvelope]。
 *
 * **为什么必须在距离场域取并集、而不是在 alpha 域相加**：alpha 域相加会在中心冲过 1 被 clamp 成一块白饼，
 * 既抬了峰值又抹平了层次。距离场域取 min 则天然满足 `field ≤ 各球距离`，并集内部恒为负 ⇒ 包络返回 1.0
 * —— **峰值按构造锁死**，与柔球参数取值无关（见 [GlowCoreBlobSmoothUnionK]）。
 *
 * **各球必须用「有符号」距离 `dist − 球半径`、而不是归一化距离 `dist / 球半径`**：后者只在球心一点取到 0，
 * 于是主球与三颗柔球各自贡献**一个孤立的 α=1 亮点**，而主包络在 `t=0.05` 处已跌到 0.865 —— 四个尖峰之间必然
 * 出现可辨凹陷，核被读成「四个分离亮点」（首版真机即此，且与调参无关）。改为有符号距离后 `field < 0` 的内部是
 * 一块**连通**的非圆区域，整体饱和成单一峰值平台，外圈各条等高线则是该非圆轮廓的等距外扩 —— 非圆性一直保持
 * 到近峰值处，这正是「核不是圆的」所要求的。
 *
 * @param dx 采样点相对光晕中心（触点）的偏移，单位 px
 * @param radiusPx 主层羽化半径
 * @param dirX 运动方向单位向量；零向量表示静止，拖尾项自动退化
 * @param stretch 拖尾拉伸倍率，见 [glowMotionStretch]
 * @param breathSec 按压期呼吸秒（静止按住也走）；0 = 与改造前逐位相同
 */
fun glowCoreFieldT(
    dx: Float,
    dy: Float,
    radiusPx: Float,
    dirX: Float = 0f,
    dirY: Float = 0f,
    stretch: Float = 1f,
    breathSec: Float = 0f,
): Float {
    if (radiusPx <= 0.0001f) return Float.MAX_VALUE
    // 拖尾：把坐标按运动反方向压缩一次，后续主球与柔球共用同一套变形坐标，整团一起拉出尾巴
    var wx = dx
    var wy = dy
    val dirLen = hypot(dirX, dirY)
    if (dirLen > 0.0001f && stretch > 1.0001f) {
        val ux = dirX / dirLen
        val uy = dirY / dirLen
        val along = dx * ux + dy * uy
        val perpX = dx - ux * along
        val perpY = dy - uy * along
        val alongAdj = if (along < 0f) along / stretch else along
        wx = ux * alongAdj + perpX
        wy = uy * alongAdj + perpY
    }
    val nx = wx / radiusPx
    val ny = wy / radiusPx
    val len = hypot(nx, ny)
    // 中心处极角无定义，取 0；该处 t=0，扰动不影响结果
    val angle = if (len > 0.0001f) atan2(ny, nx) else 0f
    val perturbed = glowPolarPerturbation(angle, breathSec)
    val spin = glowBreathSpinRad(breathSec)
    val cs = cos(spin)
    val sn = sin(spin)
    val off = GlowCoreBlobOffsetOfRadius * glowBreathOffsetPulse(breathSec)
    // 有符号距离场：主球与三颗柔球各取 `dist − 球半径`，smooth union 后内部连通
    var signed = len - GlowCoreBlobRadiusOfRadius
    for (i in 0 until GlowCoreBlobCount) {
        val bx = GlowCoreBlobUnitDirections[i * 2]
        val by = GlowCoreBlobUnitDirections[i * 2 + 1]
        val ox = off * (bx * cs - by * sn)
        val oy = off * (bx * sn + by * cs)
        val blobSigned = hypot(nx - ox, ny - oy) - GlowCoreBlobRadiusOfRadius
        signed = glowSmoothMin(signed, blobSigned, GlowCoreBlobSmoothUnionK)
    }
    // 归一化：谷方向（仅主球贡献）在 t=1 处恰好落回主层羽化半径，故除以 (1 − 球半径)
    return signed / ((1f - GlowCoreBlobRadiusOfRadius) * perturbed)
}
