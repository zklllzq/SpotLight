package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import com.kyant.backdrop.Backdrop
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File

import com.xmankevin.lightspot.ui.unified.glass.IndependentOverlayBlurBackend
import com.xmankevin.lightspot.ui.unified.glass.LiquidGlassBackgroundLayer
import com.xmankevin.lightspot.ui.unified.glass.LiquidGlassDispatch
import com.xmankevin.lightspot.ui.unified.glass.LiquidGlassSolutionCStyle
import com.xmankevin.lightspot.ui.unified.glass.UnifiedGlassSurface
import com.xmankevin.lightspot.ui.unified.glass.checkFadeMustNotUseHazeBackend
import com.xmankevin.lightspot.ui.unified.glass.checkIndependentOverlayBlurBackendLegal
import com.xmankevin.lightspot.ui.unified.glass.isIndependentOverlayBackdropContext
import com.xmankevin.lightspot.ui.unified.glass.resolveIndependentOverlayBackdropFrom
import com.xmankevin.lightspot.ui.unified.glass.resolveIndependentOverlayBlurBackend
import com.xmankevin.lightspot.ui.unified.glass.resolveOverlayGlassBackdropInput
/**
 * **ANR 回归死断言**：方案 B/Haze 已产品移除。禁止再引入 Haze；
 * 禁止为 ANR 拆 Backdrop / 有 Backdrop 却 TintOnly。
 *
 * 任一失败 = 不允许合并 / 不允许宣称测试通过。
 */
class LiquidGlassBlurBackendAnrRegressionTest {

    @Test
    fun withBackdrop_mustSelectBackdrop_neverTintOnly() {
        assertEquals(
            IndependentOverlayBlurBackend.Backdrop,
            resolveIndependentOverlayBlurBackend(pageOrExplicitBackdrop = true),
        )
    }

    @Test
    fun withoutBackdrop_isTintOnly() {
        assertEquals(
            IndependentOverlayBlurBackend.TintOnly,
            resolveIndependentOverlayBlurBackend(pageOrExplicitBackdrop = false),
        )
    }

    @Test
    fun overlayGlassInputs_keepBackdrop() {
        val backdrop = mockk<Backdrop>()
        assertSame(backdrop, resolveOverlayGlassBackdropInput(backdrop))
    }

    @Test
    fun checkLegal_hasBackdropButTintOnly_throws() {
        try {
            checkIndependentOverlayBlurBackendLegal(
                backend = IndependentOverlayBlurBackend.TintOnly,
                pageOrExplicitBackdrop = true,
            )
            fail("有 Backdrop 却 TintOnly 必须抛错")
        } catch (e: IllegalStateException) {
            assertTrue(e.message!!.contains("Backdrop"))
        }
    }

    @Test
    fun checkLegal_hasBackdropAndBackdrop_ok() {
        checkIndependentOverlayBlurBackendLegal(
            backend = IndependentOverlayBlurBackend.Backdrop,
            pageOrExplicitBackdrop = true,
        )
    }

    @Test
    fun fade_hazeEffectFlagMustBeFalse() {
        checkFadeMustNotUseHazeBackend(fadeUsesHazeEffect = false)
        try {
            checkFadeMustNotUseHazeBackend(fadeUsesHazeEffect = true)
            fail("纵滑渐隐用 hazeEffect 必须抛错")
        } catch (e: IllegalStateException) {
            assertTrue(e.message!!.contains("hazeEffect"))
        }
    }

    @Test
    fun independentOverlayContext_dialogOrPanelOrHost_skipsInsidePageSanitize() {
        assertTrue(
            isIndependentOverlayBackdropContext(
                overlayChromeHost = false,
                style = LiquidGlassSolutionCStyle.Dialog,
            ),
        )
        assertTrue(
            isIndependentOverlayBackdropContext(
                overlayChromeHost = false,
                style = LiquidGlassSolutionCStyle.Panel,
            ),
        )
        assertTrue(
            isIndependentOverlayBackdropContext(
                overlayChromeHost = true,
                style = LiquidGlassSolutionCStyle.Default,
            ),
        )
        assertTrue(
            !isIndependentOverlayBackdropContext(
                overlayChromeHost = false,
                style = LiquidGlassSolutionCStyle.Default,
            ),
        )
    }

    @Test
    fun dialogPanel_backdropResolve_mustNotForceNullWhenPageExists() {
        val page = mockk<Backdrop>()
        assertSame(
            page,
            resolveIndependentOverlayBackdropFrom(
                style = LiquidGlassSolutionCStyle.Dialog,
                explicit = null,
                pageContent = page,
                shellPage = null,
            ),
        )
        assertSame(
            page,
            resolveIndependentOverlayBackdropFrom(
                style = LiquidGlassSolutionCStyle.Panel,
                explicit = null,
                pageContent = page,
                shellPage = null,
            ),
        )
    }

    /**
     * 源码锁：生产 unified UI 禁止 Haze；C 不得回落 Haze；有 Backdrop 不得 TintOnly。
     */
    @Test
    fun sourceLock_forbidHazeAndCFallbackToHazeLayer() {
        val layerFile = locateSource("LiquidGlassBackgroundLayer.kt")
        val policyFile = locateSource("LiquidGlassBlurBackendPolicy.kt")
        val glassFile = locateSource("UnifiedGlassSurface.kt")
        val frostedFile = locateSource("FrostedChrome.kt")
        val text = layerFile.readCode() + "\n" + policyFile.readCode() + "\n" +
            glassFile.readCode() + "\n" + frostedFile.readCode()

        assertTrue(
            "必须保留 ANR 回归铁律文案/策略文件",
            policyFile.exists() && policyFile.readText().contains("禁止再破"),
        )
        assertTrue(
            "禁止再引入 forceHazeForIndependentOverlay",
            !text.hasCode("forceHazeForIndependentOverlay"),
        )
        assertTrue(
            "LiquidGlassBackgroundLayer 须写明禁止回落 Haze",
            layerFile.readText().contains("禁止回落 Haze"),
        )
        assertFalse(
            "生产层禁止 HazeEnhancedFrostedLayer",
            layerFile.readCode().hasCode("HazeEnhancedFrostedLayer(") ||
                frostedFile.readCode().hasCode("HazeEnhancedFrostedLayer("),
        )
        assertFalse(
            "生产层禁止 hazeEffect(",
            layerFile.readCode().hasCode("hazeEffect(") ||
                frostedFile.readCode().hasCode("hazeEffect("),
        )
        assertFalse(
            "生产层禁止 hazeSource(",
            layerFile.readCode().hasCode("hazeSource(") ||
                frostedFile.readCode().hasCode("hazeSource(") ||
                glassFile.readCode().hasCode("hazeSource("),
        )
        assertFalse(
            "禁止再出现 SolutionB 分支",
            layerFile.readCode().hasCode("SolutionB"),
        )
        val enumBody = policyFile.readCode()
            .substringAfter("enum class IndependentOverlayBlurBackend")
            .substringBefore("internal fun resolveIndependentOverlayBlurBackend")
        assertFalse(
            "IndependentOverlayBlurBackend 枚举禁止再含 Haze 项",
            policyFile.readCode().hasCode("IndependentOverlayBlurBackend.Haze") ||
                enumBody.hasCode("Haze,"),
        )

        val unifiedDir = checkNotNull(locateSource("LiquidGlassDispatch.kt").parentFile) { "LiquidGlassDispatch.kt 没有父目录" }
        val hazeHits = unifiedDir.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .flatMap { file ->
                file.readLines().mapIndexedNotNull { i, line ->
                    if (line.contains("dev.chrisbanes.haze") ||
                        line.contains("import dev.chrisbanes") ||
                        line.contains("rememberHazeState")
                    ) {
                        "${file.name}:${i + 1}: $line"
                    } else {
                        null
                    }
                }
            }
            .toList()
        assertTrue(
            "unified 生产源码禁止 chrisbanes.haze：\n" + hazeHits.joinToString("\n"),
            hazeHits.isEmpty(),
        )
    }

    private fun locateSource(fileName: String): File =
        SourceGuard.locate("ui/unified/$fileName")

}
