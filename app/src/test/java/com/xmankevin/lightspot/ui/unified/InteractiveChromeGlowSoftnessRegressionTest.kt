package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.ui.unified.hdr.GlowCombinedEnvelopeOuterReach
import com.xmankevin.lightspot.ui.unified.hdr.GlowContourDeviationBand
import com.xmankevin.lightspot.ui.unified.hdr.GlowCoreBlobCount
import com.xmankevin.lightspot.ui.unified.hdr.GlowCoreBlobOffsetOfRadius
import com.xmankevin.lightspot.ui.unified.hdr.GlowCoreBlobRadiusOfRadius
import com.xmankevin.lightspot.ui.unified.hdr.GlowCoreBlobSmoothUnionK
import com.xmankevin.lightspot.ui.unified.hdr.GlowCoreBlobUnitDirections
import com.xmankevin.lightspot.ui.unified.hdr.GlowEnvelopeGaussianFalloff
import com.xmankevin.lightspot.ui.unified.hdr.GlowEnvelopeGaussianSigma
import com.xmankevin.lightspot.ui.unified.hdr.GlowEnvelopeGaussianWeight
import com.xmankevin.lightspot.ui.unified.hdr.GlowEnvelopeTailPower
import com.xmankevin.lightspot.ui.unified.hdr.GlowEnvelopeTailWeight
import com.xmankevin.lightspot.ui.unified.hdr.GlowMotionTrailMaxLengthOfRadius
import com.xmankevin.lightspot.ui.unified.hdr.GlowPolarPerturbationAmplitude
import com.xmankevin.lightspot.ui.unified.hdr.GlowSecondaryHaloAlphaMultiplier
import com.xmankevin.lightspot.ui.unified.hdr.GlowSecondaryHaloRadiusMultiplier
import com.xmankevin.lightspot.ui.unified.hdr.GlowBreathBlobSpinRadPerSec
import com.xmankevin.lightspot.ui.unified.hdr.GlowBreathOffsetPulseAmp
import com.xmankevin.lightspot.ui.unified.hdr.GlowBreathOffsetPulseRadPerSec
import com.xmankevin.lightspot.ui.unified.hdr.GlowBreathPolarFreq1
import com.xmankevin.lightspot.ui.unified.hdr.GlowBreathPolarFreq2
import com.xmankevin.lightspot.ui.unified.hdr.GlowBreathPolarFreq3
import com.xmankevin.lightspot.ui.unified.hdr.GlowShapeHdrPeakSoftPx
import com.xmankevin.lightspot.ui.unified.hdr.GlowShapeMaskAaPx
import com.xmankevin.lightspot.ui.unified.hdr.glowCombinedEnvelope
import com.xmankevin.lightspot.ui.unified.hdr.glowLocalPxToWindowPx
import com.xmankevin.lightspot.ui.unified.hdr.glowCoreFieldT
import com.xmankevin.lightspot.ui.unified.hdr.glowMotionStretch
import com.xmankevin.lightspot.ui.unified.hdr.glowMotionTrailStrength
import com.xmankevin.lightspot.ui.unified.hdr.glowPerturbationLobeAngles
import com.xmankevin.lightspot.ui.unified.hdr.glowPolarPerturbation
import com.xmankevin.lightspot.ui.unified.hdr.glowPrimaryEnvelope
import com.xmankevin.lightspot.ui.unified.hdr.glowSecondaryEnvelope
import com.xmankevin.lightspot.ui.unified.hdr.glowSmoothMin
import com.xmankevin.lightspot.ui.unified.hdr.glowTrailDistance
import com.xmankevin.lightspot.ui.unified.hdr.sdrGlowBreathAlphaMul
import com.xmankevin.lightspot.ui.unified.hdr.sdrGlowBreathRadiusMul
import com.xmankevin.lightspot.ui.unified.hdr.SdrGlowBreathAlphaAmp
import com.xmankevin.lightspot.ui.unified.hdr.SdrGlowBreathRadiusAmp
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.ui.unified.chrome.InteractiveChromeGlowReleasePeakAlphaFloor
/**
 * 光晕柔化守卫（tasks 3.1 / 3.5，需求 4）。
 *
 * 铁律：柔化**只许加羽化，不许变暗**（mem-076 / mem-087 / `anr-no-degrade-visual-motion.mdc`）。故本测同时锁三面：
 *
 * 1. **峰值不降**：包络在 t=0 恒为 1，HDR 的 0.66 与 SDR 的 peakAlpha 上限字面量未被下调
 * 2. **柔化不提亮**：次级 halo 用 over 合成，合成包络处处 ≤ 1 且中心恰为 1
 * 3. **两条路径同一几何**：GLSL 与 Kotlin 的包络系数逐字面量一致（GLSL 无法调用 Kotlin，只能源码比对）
 */
class InteractiveChromeGlowSoftnessRegressionTest {

    private fun source(relative: String): String {
        val candidates = listOf(
            SourceGuard.repoFile("app/src/main/$relative"),
            SourceGuard.repoFile("app/src/main/$relative"),
            File("../app/src/main/$relative"),
        )
        val file = candidates.firstOrNull { it.isFile }
            ?: error("未找到源码：$relative")
        return file.readCode()
    }

    private fun frag(): String = source("assets/shaders/fs_hdr_glow.frag")

    private fun chrome(): String = SourceGuard.readUnifiedInteractiveChromeFamily()

    // ---------------------------------------------------------------- 峰值不降

    @Test
    fun primaryEnvelopePeaksAtExactlyOneSoCallersKeepTheirOwnPeakCeiling() {
        // 权重和为 1 ⇒ f(0)=1 ⇒ 调用方乘自身峰值后与改造前逐位相同
        assertEquals(1f, GlowEnvelopeGaussianWeight + GlowEnvelopeTailWeight, 0.0001f)
        assertEquals(1f, glowPrimaryEnvelope(0f), 0.0001f)
        assertEquals(1f, glowPrimaryEnvelope(-0.5f), 0.0001f)
    }

    @Test
    fun hdrPeakCeilingLiteralNotLowered() {
        val text = frag()
        assertTrue(
            "HDR 包络峰值上限 0.66 不得下调（mem-076）",
            text.contains("0.66"),
        )
        assertTrue(
            "HDR clamp 上界 0.95 不得下调",
            text.contains("0.95"),
        )
    }

    @Test
    fun sdrPeakAlphaCeilingsNotLowered() {
        val text = chrome()
        // drawInteractiveChromeSoftGlow 的四档峰值上限
        listOf("0.95f", "0.82f", "0.72f", "0.66f").forEach {
            assertTrue("SDR 峰值上限 $it 不得下调（mem-076）", text.contains(it))
        }
        assertTrue(
            "softPeakAlphaMul 下限 0.35f 不得下调",
            text.hasCode("softPeakAlphaMul.coerceIn(0.35f, 1.2f)"),
        )
    }

    @Test
    fun featherAndPeakMultipliersNotLowered() {
        val text = chrome()
        assertTrue("按压期 feather 起点 0.88f 不得下调", text.hasCode("lerp(0.88f, 1f, expandT)"))
        assertTrue("松手期 feather 上限 1.85f 不得下调", text.hasCode("lerp(1f, 1.85f, expandT)"))
        assertTrue(
            "松手期 peak 衰减地板须走同一常量且值仍为 0.48f（mem-076）",
            text.hasCode("InteractiveChromeGlowReleasePeakAlphaFloor = 0.48f") &&
                text.hasCode("lerp(1f, InteractiveChromeGlowReleasePeakAlphaFloor"),
        )
        assertTrue("羽化半径倍率 1.72f 不得下调", text.hasCode("1.72f"))
        assertTrue(
            "HDR 光点 peak = 4.0f 不得下调",
            text.hasCode("InteractiveChromeHdrGlowLayerPeak = 4.0f") &&
                text.hasCode("peak = InteractiveChromeHdrGlowLayerPeak"),
        )
    }

    // ------------------------------------------------------- 柔化不提亮 / 更柔

    @Test
    fun secondaryHaloAddsLayersWithoutRaisingPeak() {
        // 中心：主层已满 ⇒ 次级贡献恰为 0
        assertEquals(1f, glowCombinedEnvelope(0f), 0.0001f)
        // 处处不超过 1（over 合成的数学保证）
        var t = 0f
        while (t <= GlowCombinedEnvelopeOuterReach + 0.2f) {
            val v = glowCombinedEnvelope(t)
            assertTrue("合成包络在 t=$t 超过 1（变相提亮）", v <= 1f + 1e-4f)
            assertTrue("合成包络在 t=$t 为负", v >= -1e-6f)
            t += 0.01f
        }
    }

    @Test
    fun secondaryHaloExtendsBeyondPrimarySoOuterFieldIsSofter() {
        // 主层在 t≥1 归零，而合成包络在 1..1.8 之间仍有余光 ⇒ 外圈层次。
        // 只断言「严格为正」这一结构性质：窄核基线下尾部量级本就极小（t=1.2 处约 7.6e-4），写死幅度阈值
        // 会变成对基线宽度的隐式约束，而基线宽度已由 primaryEnvelopeStaysExactlyOnTheNarrowBaseline 单独锁死。
        assertEquals(0f, glowPrimaryEnvelope(1f), 0.0001f)
        listOf(1.05f, 1.2f, 1.5f, 1.75f).forEach { t ->
            assertTrue("t=$t 处应有次级余光（主层已归零，外圈层次全靠次级 halo）", glowCombinedEnvelope(t) > 0f)
        }
        // 归零处即 1.8×，采样范围须覆盖到此
        assertEquals(
            GlowSecondaryHaloRadiusMultiplier,
            GlowCombinedEnvelopeOuterReach,
            0.0001f,
        )
        assertEquals(0f, glowCombinedEnvelope(GlowCombinedEnvelopeOuterReach), 0.0001f)
    }

    @Test
    fun combinedEnvelopeDecreasesMonotonicallySoThereIsNoVisibleRing() {
        var prev = glowCombinedEnvelope(0f)
        var t = 0.005f
        while (t <= GlowCombinedEnvelopeOuterReach) {
            val v = glowCombinedEnvelope(t)
            assertTrue("合成包络在 t=$t 处回升（会看到亮环）：$prev → $v", v <= prev + 1e-5f)
            prev = v
            t += 0.005f
        }
    }

    /** 当前窄核主包络（与 [glowPrimaryEnvelope] 同系数）。禁止回到 sigma=0.78 宽核。 */
    private fun baselineNarrow(t: Float): Float {
        if (t <= 0f) return 1f
        if (t >= 1f) return 0f
        val g = kotlin.math.exp(
            -((t / GlowEnvelopeGaussianSigma) * (t / GlowEnvelopeGaussianSigma)) * GlowEnvelopeGaussianFalloff,
        )
        val tail = (1f - t).pow(GlowEnvelopeTailPower)
        return GlowEnvelopeGaussianWeight * g + GlowEnvelopeTailWeight * tail
    }

    @Test
    fun primaryEnvelopeStaysOnTheSoftNarrowCoreAndNeverTheRejectedWideCore() {
        assertTrue(
            "主包络 sigma 不得回到被否决的 0.78 宽核",
            GlowEnvelopeGaussianSigma <= 0.40f,
        )
        var t = 0f
        while (t <= 1.2f) {
            assertEquals(
                "主包络在 t=$t 偏离声明系数",
                baselineNarrow(t),
                glowPrimaryEnvelope(t),
                1e-4f,
            )
            t += 0.01f
        }
    }

    @Test
    fun softeningComesFromAddedLayersNotFromWideningTheCore() {
        // 合成包络（含次级 halo）须在中远场严格高于基线 ⇒ 柔化确实生效
        listOf(0.35f, 0.5f, 0.7f, 0.9f).forEach { t ->
            assertTrue(
                "t=$t 处合成包络未比基线更柔（柔化没生效）",
                glowCombinedEnvelope(t) > baselineNarrow(t),
            )
        }
    }

    // ------------------------------------------- 不得「照亮整个组件」（真机否决项回归门）

    /** 归一化坐标（1.0 = 主层羽化半径）处的合成 alpha。 */
    private fun alphaAt(x: Float, y: Float): Float =
        glowCombinedEnvelope(glowCoreFieldT(x, y, radiusPx = 1f))

    /** 沿 [angle] 方向二分求 alpha = [level] 的等高线半径（归一化）。 */
    private fun contourRadius(angle: Float, level: Float): Float {
        var lo = 0f
        var hi = 3f
        repeat(60) {
            val m = (lo + hi) / 2f
            if (alphaAt(m * cos(angle), m * sin(angle)) > level) lo = m else hi = m
        }
        return (lo + hi) / 2f
    }

    private fun contourRadii(level: Float, samples: Int = 72): List<Float> =
        (0 until samples).map { contourRadius(2f * PI.toFloat() * it / samples, level) }

    @Test
    fun brightCoreStaysConcentratedNearTheTouchPoint() {
        // 真机否决项：宽核把亮核（α>0.5）半径推到 0.487，观感「按一下就照亮整个组件」。
        // 基线正圆为 0.144；柔球只往瓣方向顶，故最大值须仍远小于被否决那版。
        val core = contourRadii(0.5f)
        assertTrue(
            "亮核半径 ${core.max()} 过大：已接近被否决的宽核（0.487），会照亮整个组件",
            core.max() <= 0.30f,
        )
        assertTrue(
            "亮核最小半径 ${core.min()} 小于基线：柔化把核压小了（mem-076 不得变相降亮）",
            core.min() >= 0.144f - 1e-3f,
        )
    }

    @Test
    fun visibleReachStaysWellInsideTheComponent() {
        // 满按压时羽化半径 ≈ 0.894 × 触点到最远角距离，故外缘 1.0 就意味着光场铺满整个组件。
        // 被否决那版外缘为 1.48（越过对角）；基线为 0.50。
        val reach = contourRadii(0.02f)
        assertTrue(
            "可见外缘 ${reach.max()} 过远：已越过组件对角，等于照亮整个组件",
            reach.max() <= 0.80f,
        )
        assertTrue(
            "可见外缘 ${reach.min()} 未超过基线 0.50：柔化没生效",
            reach.min() > 0.50f,
        )
    }

    // ------------------------------------------------------------ 非正圆边缘

    @Test
    fun polarPerturbationStaysWithinTheAuthorizedAmplitudeBand() {
        // D14：±0.06 – ±0.10
        assertTrue(
            "扰动幅度 $GlowPolarPerturbationAmplitude 越出 D14 区间 [0.06, 0.10]",
            GlowPolarPerturbationAmplitude in 0.06f..0.10f,
        )
        var maxSeen = 0f
        var a = -PI.toFloat()
        while (a <= PI.toFloat()) {
            val p = glowPolarPerturbation(a)
            assertTrue("扰动系数越界：$p", p >= 1f - GlowPolarPerturbationAmplitude - 1e-4f)
            assertTrue("扰动系数越界：$p", p <= 1f + GlowPolarPerturbationAmplitude + 1e-4f)
            maxSeen = maxOf(maxSeen, abs(p - 1f))
            a += 0.005f
        }
        assertTrue("扰动几乎为 0，边缘仍是正圆（柔化没生效）", maxSeen > 0.02f)
    }

    @Test
    fun polarPerturbationIsSeamlessAcrossTheAngleWrap() {
        // 整数频率 ⇒ 2π 周期；±π 处不得有接缝，否则会看到一条硬边
        val pi = PI.toFloat()
        assertEquals(glowPolarPerturbation(-pi), glowPolarPerturbation(pi), 1e-4f)
        assertEquals(glowPolarPerturbation(0f), glowPolarPerturbation(2f * pi), 1e-4f)
    }

    // -------------------------------------------------- 非正圆的**核**（偏心柔球融合）

    @Test
    fun smoothMinBlendsWithinTheBandAndDegradesToPlainMin() {
        // 差值超出 k ⇒ 退化为 min（峰值保持依赖此性质）
        assertEquals(0f, glowSmoothMin(0f, 1f, 0.1f), 1e-6f)
        assertEquals(0.2f, glowSmoothMin(0.2f, 0.9f, 0.1f), 1e-6f)
        // 差值在 k 内 ⇒ 结果低于 min（场被「鼓」出颈部，即 metaball 的 smooth union）
        assertTrue("等值处未平滑融合", glowSmoothMin(0.5f, 0.5f, 0.1f) < 0.5f)
        assertEquals(0.5f - 0.1f * 0.25f, glowSmoothMin(0.5f, 0.5f, 0.1f), 1e-6f)
        // 恒不高于 min
        assertTrue(glowSmoothMin(0.3f, 0.34f, 0.1f) <= 0.3f + 1e-6f)
    }

    @Test
    fun blobUnionPreservesThePeakByConstruction() {
        // 无条件成立：glowSmoothMin(a,b,k) ≤ min(a,b) ⇒ 中心处主球 t=0 ⇒ 并集 ≤ 0 ⇒ 包络返回 1.0。
        // 故峰值与柔球参数取值无关，不需要「瓣心距/球半径 > k」这类更强的充分条件。
        assertTrue("中心场值须 ≤ 0", glowCoreFieldT(0f, 0f, 1f) <= 0f)
        assertEquals("中心 alpha 须恰为 1（峰值逐位不变）", 1f, alphaAt(0f, 0f), 1e-6f)
        // 拖尾拉满时中心同样不受影响
        assertEquals(
            1f,
            glowCombinedEnvelope(
                glowCoreFieldT(0f, 0f, 1f, dirX = 1f, dirY = 0f, stretch = glowMotionStretch(1f)),
            ),
            1e-6f,
        )
        // 参数扫描：任意 k / 瓣心距 / 球半径下峰值都不得被抬高（证明与调参无关）
        listOf(0.02f, 0.1f, 0.4f, 0.9f).forEach { k ->
            assertTrue("k=$k 时 smooth-min 高于 min", glowSmoothMin(0f, 0.3f, k) <= 0f)
        }
    }

    @Test
    fun brightCoreIsOneConnectedRegionNotSeveralSeparateHighlights() {
        // 首版把各球距离按 `dist / 球半径` 归一，于是每颗球只在**自己球心**一点取到 t=0；主包络在 t=0.05 已
        // 跌到 0.865，四个尖峰之间必现凹陷 ⇒ 核读成「四个分离亮点」。改成有符号距离后内部整块饱和。
        // 判据取 α≈1 集合的**连通块数**（而非圆环谷/脊——非圆形状在同一圆环上本就有谷，那样测会把
        // 「非圆」误判成「碎裂」）。
        val n = 121
        val ext = GlowCoreBlobOffsetOfRadius + GlowCoreBlobRadiusOfRadius + 0.1f
        val hit = Array(n) { j ->
            BooleanArray(n) { i ->
                val x = -ext + 2f * ext * i / (n - 1)
                val y = -ext + 2f * ext * j / (n - 1)
                alphaAt(x, y) >= 0.999f
            }
        }
        val seen = Array(n) { BooleanArray(n) }
        var components = 0
        for (j in 0 until n) {
            for (i in 0 until n) {
                if (!hit[j][i] || seen[j][i]) continue
                components++
                val stack = ArrayDeque<Pair<Int, Int>>()
                stack.addLast(j to i)
                seen[j][i] = true
                while (stack.isNotEmpty()) {
                    val (cj, ci) = stack.removeLast()
                    for (dj in -1..1) {
                        for (di in -1..1) {
                            val nj = cj + dj
                            val ni = ci + di
                            if (nj in 0 until n && ni in 0 until n && hit[nj][ni] && !seen[nj][ni]) {
                                seen[nj][ni] = true
                                stack.addLast(nj to ni)
                            }
                        }
                    }
                }
            }
        }
        assertEquals("α≈1 区域有 $components 块（应为一整块）：核会读成分离亮点", 1, components)
    }

    @Test
    fun peakPlateauStaysSmallEnoughToKeepLayering() {
        // 有符号距离下峰值不再是一个点，而是一小块非圆平台（正是「核不是圆的」的来源）。平台过大则糊成
        // 白饼、层次尽失。上限 0.16 由「平台外缘须明显落在 α=0.5 亮核（≈0.29）之内」定，非 D14 锁值。
        val plateau = (0 until 48).maxOf { contourRadius(2f * PI.toFloat() * it / 48, 0.99f) }
        assertTrue("α≥0.99 平台半径 $plateau 过大：峰值糊成白饼", plateau <= 0.16f)
        assertTrue("α≥0.99 平台半径 $plateau 过小：非圆核无从体现", plateau >= 0.08f)
    }

    @Test
    fun blobUnionMakesTheBrightCoreNonCircular() {
        // 真机否决项：半径调制的效果随 t→0 归零，故核恒为正圆（「整个光晕还是以圆形为核心」）。
        // 柔球融合须让亮核明确非圆，且**近峰值处最强**（有符号距离的等高线是非圆内部的等距外扩，
        // 越往外越被冲淡；这与半径调制刚好相反，正是它做不出非圆核的原因）。
        val near = contourRadii(0.9f)
        val far = contourRadii(0.1f)
        val nearRatio = near.max() / near.min()
        val farRatio = far.max() / far.min()
        // D14 把偏离限在 ±0.10×半径 ⇒ 非圆度上限 (1+0.1)/(1−0.1) ≈ 1.222，下限 0.06 ⇒ 约 1.128。
        val minRatio = (1f + GlowContourDeviationBand.start) / (1f - GlowContourDeviationBand.start)
        assertTrue(
            "近峰值亮核非圆度仅 $nearRatio（D14 下限对应 $minRatio）：核仍近正圆，柔球没生效",
            nearRatio >= minRatio,
        )
        assertTrue(
            "非圆度未随半径增大而衰减（近 $nearRatio / 远 $farRatio）：不是核在非圆",
            nearRatio > farRatio,
        )
    }

    @Test
    fun contourDeviationFromCircleStaysWithinTheAuthorizedBand() {
        // D14：轮廓偏离正圆的幅度须落在半径的 ±0.06 – ±0.10。
        // 上界对**每条**边缘等高线成立（任一处越界即「破口」）；下界对最大偏离成立（有一处可辨即达标，
        // 不要求每条等高线都达到 —— 半径调制管外圈、柔球管核，各段本就深浅不同）。
        var maxDeviation = 0f
        listOf(0.99f, 0.8f, 0.5f, 0.3f, 0.15f, 0.05f, 0.02f).forEach { level ->
            val radii = contourRadii(level)
            val deviation = radii.max() - radii.min()
            assertTrue(
                "α=$level 等高线偏离正圆 $deviation 越出 D14 上限 ${GlowContourDeviationBand.endInclusive}（边缘会破口）",
                deviation <= GlowContourDeviationBand.endInclusive + 1e-3f,
            )
            assertTrue("α=$level 等高线仍是正圆（偏离 $deviation 肉眼不可辨）", deviation > 0.02f)
            maxDeviation = maxOf(maxDeviation, deviation)
        }
        assertTrue(
            "最大偏离 $maxDeviation 未达 D14 下限 ${GlowContourDeviationBand.start}：非圆肉眼不可辨",
            maxDeviation >= GlowContourDeviationBand.start,
        )
        assertTrue(
            "运行值 $GlowPolarPerturbationAmplitude 须落在 D14 区间内",
            GlowPolarPerturbationAmplitude in GlowContourDeviationBand,
        )
    }

    @Test
    fun blobDirectionsMatchThePerturbationLobesSoTheTwoMechanismsReinforce() {
        val angles = glowPerturbationLobeAngles(GlowCoreBlobCount)
        assertEquals("柔球个数须与谐波凸起方向数一致", GlowCoreBlobCount, angles.size)
        angles.forEachIndexed { i, a ->
            assertEquals(cos(a), GlowCoreBlobUnitDirections[i * 2], 1e-4f)
            assertEquals(sin(a), GlowCoreBlobUnitDirections[i * 2 + 1], 1e-4f)
        }
        // 凸起方向上的外圈半径须确实更大（两套机制同向补强，而非互相抵消）
        val onLobe = contourRadius(angles.first(), 0.3f)
        val offLobe = contourRadii(0.3f).min()
        assertTrue("瓣方向未比其它方向更外凸", onLobe > offLobe)
    }

    // -------------------------------------------------------------- 运动拖尾

    @Test
    fun trailStretchIsCappedAtTheAuthorizedMultiple() {
        assertEquals(1.6f, GlowMotionTrailMaxLengthOfRadius, 0.0001f)
        assertEquals(1f, glowMotionStretch(0f), 0.0001f)
        assertEquals(GlowMotionTrailMaxLengthOfRadius, glowMotionStretch(1f), 0.0001f)
        assertEquals(GlowMotionTrailMaxLengthOfRadius, glowMotionStretch(5f), 0.0001f)
    }

    @Test
    fun trailStrengthRisesWithLagAndSaturates() {
        assertEquals(0f, glowMotionTrailStrength(0f, 100f), 0.0001f)
        val small = glowMotionTrailStrength(5f, 100f)
        val mid = glowMotionTrailStrength(17f, 100f)
        val full = glowMotionTrailStrength(200f, 100f)
        assertTrue("滞后越大拖尾应越强", small < mid && mid < full)
        assertEquals(1f, full, 0.0001f)
        // 比例化：同一「滞后/半径」比在大小组件上强度一致（D14 不写死 dp）
        assertEquals(
            glowMotionTrailStrength(10f, 100f),
            glowMotionTrailStrength(20f, 200f),
            0.0001f,
        )
    }

    @Test
    fun trailElongatesBehindMotionAndNeverMovesThePeak() {
        val stretch = glowMotionStretch(1f)
        // 中心：拖尾不改变峰值位置与强度
        assertEquals(0f, glowTrailDistance(0f, 0f, 1f, 0f, stretch), 0.0001f)
        // 尾侧（运动反方向）等效距离被压缩 ⇒ 更亮 ⇒ 拖得更长
        val behind = glowTrailDistance(-100f, 0f, 1f, 0f, stretch)
        val ahead = glowTrailDistance(100f, 0f, 1f, 0f, stretch)
        assertTrue("尾侧等效距离未被压缩，拖尾没生效", behind < ahead)
        assertEquals(100f / stretch, behind, 0.01f)
        assertEquals(100f, ahead, 0.01f)
        // 垂直方向不受影响
        assertEquals(100f, glowTrailDistance(0f, 100f, 1f, 0f, stretch), 0.01f)
    }

    @Test
    fun trailDegradesToPlainDistanceWithoutDirectionOrStretch() {
        val d = hypot(30f, 40f)
        assertEquals(d, glowTrailDistance(30f, 40f, 0f, 0f, 1.6f), 0.0001f)
        assertEquals(d, glowTrailDistance(30f, 40f, 1f, 0f, 1f), 0.0001f)
    }

    // ------------------------------------------- 两条路径同一几何（源码比对）

    @Test
    fun fragmentShaderMirrorsTheKotlinEnvelopeCoefficients() {
        val text = frag()
        mapOf(
            "高斯 sigma" to GlowEnvelopeGaussianSigma,
            "高斯收紧系数" to GlowEnvelopeGaussianFalloff,
            "尾项指数" to GlowEnvelopeTailPower,
            "高斯权重" to GlowEnvelopeGaussianWeight,
            "尾项权重" to GlowEnvelopeTailWeight,
        ).forEach { (label, value) ->
            assertTrue(
                "GLSL 未镜像 Kotlin 的$label（$value）；两条路径包络形态将分叉",
                text.contains(formatGlsl(value)),
            )
        }
    }

    @Test
    fun fragmentShaderMirrorsTheKotlinSoftnessRatios() {
        val text = frag()
        mapOf(
            "极角扰动幅度" to GlowPolarPerturbationAmplitude,
            "次级 halo 半径倍率" to GlowSecondaryHaloRadiusMultiplier,
            "次级 halo alpha 倍率" to GlowSecondaryHaloAlphaMultiplier,
            "柔球瓣心距" to GlowCoreBlobOffsetOfRadius,
            "柔球半径" to GlowCoreBlobRadiusOfRadius,
            "柔球融合宽度" to GlowCoreBlobSmoothUnionK,
        ).forEach { (label, value) ->
            assertTrue(
                "GLSL 未镜像 Kotlin 的$label（$value）",
                text.contains(formatGlsl(value)),
            )
        }
    }

    @Test
    fun fragmentShaderMirrorsTheKotlinBlobDirections() {
        val text = frag()
        // 瓣方向在 Kotlin 侧由谐波采样求得、在 GLSL 侧只能写死，故逐个字面量比对，防两侧凸起朝向分叉
        glowPerturbationLobeAngles(GlowCoreBlobCount).forEachIndexed { i, a ->
            // 固定 Locale.US：某些 locale 的小数分隔符是逗号，会让比对无故失败
            val x = String.format(java.util.Locale.US, "%.4f", cos(a))
            val y = String.format(java.util.Locale.US, "%.4f", sin(a))
            assertTrue(
                "GLSL 的 LOBE_DIR_$i 未镜像 Kotlin 瓣方向（$x, $y）",
                text.contains("vec2($x, $y)"),
            )
        }
    }

    @Test
    fun fragmentShaderKeepsShapeMaskAndAddsTheSoftnessTerms() {
        val text = frag()
        assertTrue(
            "自身 SDF 裁切不得移除（否则组件轮廓外出现光环，mem 既有约定）",
            text.contains("roundedRectSDF") && text.contains("shapeMask"),
        )
        assertTrue("缺少极角扰动项", text.contains("glowPolarPerturbation"))
        assertTrue("缺少次级 halo 项", text.contains("glowSecondaryEnvelope"))
        assertTrue("缺少运动拖尾项", text.contains("uMotion"))
        assertTrue("缺少按压期呼吸项（静止按住也要微动）", text.contains("uBreath"))
        assertTrue("缺少偏心柔球场", text.contains("glowCoreFieldT"))
        assertTrue("缺少 smooth union 原语", text.contains("glowSmoothMin"))
        assertTrue(
            "合成须用 over（p + s*(1-p)），不得写成 p + s（会抬峰值）",
            text.contains("primary + secondary * (1.0 - primary)"),
        )
    }

    @Test
    fun fragmentShaderTakesTheUnionInTheDistanceFieldNotInAlpha() {
        val text = frag()
        // 在 alpha 域相加会把中心冲过 1 被 clamp 成白饼（抬峰值 + 抹层次），故并集必须发生在场域：
        // 柔球只允许出现在 glowCoreFieldT 里、且经 glowSmoothMin 合并
        val fieldFn = text.substringAfter("float glowCoreFieldT").substringBefore("\n}")
        assertTrue("柔球未在场域用 smooth-min 合并", fieldFn.contains("glowSmoothMin"))
        assertEquals(
            "柔球数与 GlowCoreBlobCount 不一致",
            GlowCoreBlobCount,
            Regex("LOBE_DIR_\\d").findAll(fieldFn).count(),
        )
        // 各球须取**有符号**距离（`length(...) - 球半径`）。写成 `length(...) / 球半径` 会让每颗球各出一个
        // 孤立 α=1 尖峰，核碎成分离亮点（首版真机否决项），且与调参无关。
        val radiusLiteral = formatGlsl(GlowCoreBlobRadiusOfRadius)
        // 主球一处 + 每颗柔球一处；`;` / `,` 结尾用于排除末尾归一化项 `(1.0 - 球半径)`
        assertEquals(
            "柔球未全部取有符号距离 length(...) - $radiusLiteral",
            GlowCoreBlobCount + 1,
            Regex("- ${Regex.escape(radiusLiteral)}[;,]").findAll(fieldFn).count(),
        )
        assertTrue(
            "缺少归一化项 (1.0 - $radiusLiteral)：谷方向不会在 t=1 处落回主层羽化半径",
            fieldFn.contains("(1.0 - $radiusLiteral)"),
        )
        assertTrue(
            "柔球不得按 / $radiusLiteral 归一（会碎成分离亮点）",
            !fieldFn.contains("/ $radiusLiteral"),
        )
    }

    @Test
    fun fragmentShaderUsesCoverageAaOnTheShapeMask() {
        val text = frag()
        assertTrue(
            "shapeMask 不得再走 1px 硬台阶 smoothstep(-0.5, 0.5)：光晕照亮圆角会出台阶",
            !text.contains("smoothstep(-0.5, 0.5, selfSdf)"),
        )
        assertTrue(
            "光晕 shapeMask 须与背板同一条覆盖率，禁止额外弧线、禁止 keepout、禁止外渗",
            text.contains("smoothstep(-aa, 0.0, selfSdf)") &&
                !text.contains("arcW") &&
                !text.contains("uShapeKeepout") &&
                !text.contains("smoothstep(-aa, aa, selfSdf)"),
        )
        assertTrue(
            "刺边须只收 HDR 峰值，不得加宽 alpha",
            text.contains("uShapePeakSoft") &&
                text.contains("mix(1.0, uPeak, peakW)"),
        )
        assertTrue(
            "圆角 SDF 须按覆盖率 AA（fwidth 且用 uShapeAa，禁止写死 2.5）",
            text.contains("fwidth(selfSdf)") &&
                text.contains("uShapeAa") &&
                !text.contains("float aa = 2.5"),
        )
    }

    @Test
    fun hdrShapeMaskUsesWindowScaledBackplateAa() {
        assertEquals(
            "1.1× 按压后窗口 AA 须是局部宽度的 1.1 倍",
            GlowShapeMaskAaPx * 1.1f,
            glowLocalPxToWindowPx(GlowShapeMaskAaPx, 100f, 40f, 110f, 44f),
            0.0001f,
        )
        val chrome = chrome()
        assertTrue(
            "HDR 圆角/AA 须经 glowLocalPxToWindowPx，禁止再用动画 glowScale 单独乘圆角",
            chrome.hasCode("glowLocalPxToWindowPx") &&
                chrome.hasCode("shapeAaPx") &&
                !chrome.hasCode("unscaled * glowScale"),
        )
        val renderer = source("java/com/xmankevin/lightspot/ui/unified/hdr/HdrGlowGLRenderer.kt")
        assertTrue("GL 须写入 uShapeAa", renderer.hasCode("uShapeAa"))
        assertTrue("GL 须写入 uShapePeakSoft", renderer.hasCode("uShapePeakSoft"))
        assertEquals(
            "光晕覆盖率须与背板同一宽度，禁止再加额外弧线",
            UnifiedShapeAaFeatherPx,
            GlowShapeMaskAaPx,
            0.0001f,
        )
        assertTrue("HDR 峰值软收须宽于覆盖率 AA", GlowShapeHdrPeakSoftPx >= GlowShapeMaskAaPx * 2f)
        assertTrue("chrome 须写入 shapePeakSoftPx", chrome.hasCode("shapePeakSoftPx"))
        assertFalse("禁止再写 uShapeKeepout：keepout 只换一条刺边", renderer.hasCode("uShapeKeepout"))
        assertFalse("禁止 SDR 每帧 RuntimeShader DstIn：移动会卡", chrome.hasCode("sdrGlowKeepoutShader"))
        assertFalse("禁止 shapeKeepoutPx", chrome.hasCode("shapeKeepoutPx"))
    }

    @Test
    fun fragmentShaderMirrorsBreathCoefficients() {
        val text = frag()
        assertTrue("极角呼吸频 1 未镜像", text.contains("uBreath * ${formatGlsl(GlowBreathPolarFreq1)}"))
        assertTrue("极角呼吸频 2 未镜像", text.contains("uBreath * ${formatGlsl(GlowBreathPolarFreq2)}"))
        assertTrue("极角呼吸频 3 未镜像", text.contains("uBreath * ${formatGlsl(GlowBreathPolarFreq3)}"))
        assertTrue("柔球慢旋未镜像", text.contains("uBreath * ${formatGlsl(GlowBreathBlobSpinRadPerSec)}"))
        assertTrue(
            "瓣心距呼吸未镜像",
            text.contains("${formatGlsl(GlowBreathOffsetPulseAmp)} * sin(uBreath * ${formatGlsl(GlowBreathOffsetPulseRadPerSec)})"),
        )
        assertFalse(
            "SDR 可见呼吸不得进 HDR shader",
            text.contains("SdrGlowBreath") || text.contains(formatGlsl(SdrGlowBreathAlphaAmp)),
        )
    }

    @Test
    fun sdrCanvasBreathIsVisibleAndNeutralAtRest() {
        assertEquals(1f, sdrGlowBreathAlphaMul(0f), 1e-5f)
        assertEquals(1f, sdrGlowBreathRadiusMul(0f), 1e-5f)
        val a = sdrGlowBreathAlphaMul(0.8f)
        val b = sdrGlowBreathAlphaMul(2.2f)
        assertTrue("SDR alpha 呼吸幅度须可见", abs(a - 1f) > 0.05f || abs(b - 1f) > 0.05f)
        assertTrue("SDR alpha 呼吸不得越出授权振幅", abs(a - 1f) <= SdrGlowBreathAlphaAmp + 1e-4f)
        val r = sdrGlowBreathRadiusMul(1.1f)
        assertTrue("SDR 半径呼吸幅度须可见", abs(r - 1f) > 0.03f)
        assertTrue("SDR 半径呼吸不得越出授权振幅", abs(r - 1f) <= SdrGlowBreathRadiusAmp + 1e-4f)
        val chrome = chrome()
        assertTrue("Canvas 须乘 SDR alpha 呼吸", chrome.hasCode("sdrGlowBreathAlphaMul"))
        assertTrue("Canvas 须乘 SDR 半径呼吸", chrome.hasCode("sdrGlowBreathRadiusMul"))
        val renderer = source("java/com/xmankevin/lightspot/ui/unified/hdr/HdrGlowGLRenderer.kt")
        assertFalse("HDR renderer 不得引用 SDR 呼吸", renderer.hasCode("sdrGlowBreath"))
    }

    @Test
    fun breathDoesNotRaiseThePeakOrLeaveTheCenter() {
        val phases = listOf(0f, 0.4f, 1.1f, 2.7f, 5.3f)
        phases.forEach { breath ->
            assertEquals(
                "呼吸相位 $breath 把中心峰值抬高或压低了",
                1f,
                glowCombinedEnvelope(glowCoreFieldT(0f, 0f, 1f, breathSec = breath)),
                1e-4f,
            )
            assertTrue(
                "呼吸相位 $breath 让中心离开峰值平台",
                glowCoreFieldT(0f, 0f, 1f, breathSec = breath) <= 0f,
            )
        }
    }

    @Test
    fun breathKeepsTheFluffMovingWhileHeldStill() {
        val a = glowCoreFieldT(0.18f, 0.04f, 1f, breathSec = 0f)
        val b = glowCoreFieldT(0.18f, 0.04f, 1f, breathSec = 0.7f)
        val c = glowCoreFieldT(0.18f, 0.04f, 1f, breathSec = 1.6f)
        assertTrue("呼吸未改变场：按住静止时绒毛不会微动", abs(a - b) > 1e-4f || abs(b - c) > 1e-4f)
        assertTrue("两帧呼吸后场完全相同", abs(b - c) > 1e-5f)
    }

    @Test
    fun breathKeepsContourDeviationInsideTheAuthorizedBand() {
        val phases = listOf(0f, 0.8f, 1.9f, 3.4f)
        phases.forEach { breath ->
            val radii = (0 until 72).map { i ->
                val angle = 2f * PI.toFloat() * i / 72f
                contourRadiusAt(angle, 0.5f, breath)
            }
            val mean = radii.average().toFloat()
            val maxDev = radii.maxOf { abs(it - mean) / mean }
            assertTrue("呼吸相位 $breath 亮核仍须可见非圆", maxDev > 0.02f)
            assertTrue(
                "呼吸相位 $breath 轮廓偏离 $maxDev 越出授权带宽",
                maxDev <= GlowContourDeviationBand.endInclusive + 0.02f,
            )
            assertTrue(
                "呼吸相位 $breath 亮核半径 ${radii.max()} 过大",
                radii.max() <= 0.32f,
            )
        }
    }

    private fun contourRadiusAt(angle: Float, level: Float, breathSec: Float): Float {
        var lo = 0f
        var hi = 3f
        repeat(60) {
            val m = (lo + hi) / 2f
            val a = glowCombinedEnvelope(
                glowCoreFieldT(m * cos(angle), m * sin(angle), 1f, breathSec = breathSec),
            )
            if (a > level) lo = m else hi = m
        }
        return (lo + hi) / 2f
    }

    @Test
    fun fragmentShaderSamplesOutToTheSecondaryHaloReach() {
        val text = frag()
        assertTrue(
            "t 不得再 clamp 到 1：次级 halo 在 1..1.8 之间仍有余光，clamp 会切出硬环",
            !text.contains("clamp(d / uRadius, 0.0, 1.0)"),
        )
    }

    /** Kotlin float 字面量 → GLSL 写法（GLSL 无 `f` 后缀，且整数值须带小数点）。 */
    private fun formatGlsl(v: Float): String {
        val s = v.toString()
        return if (s.endsWith(".0")) s else s
    }
}
