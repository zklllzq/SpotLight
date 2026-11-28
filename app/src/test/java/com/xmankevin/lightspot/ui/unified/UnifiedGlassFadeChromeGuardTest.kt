package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.ui.unified.glass.UnifiedGlassSurface
/**
 * item 47：unified glass / fade / chrome 子目录落地；
 * [UnifiedGlassSurface] 为玻璃表面公开入口；禁止 Haze / DstIn fadingEdges；unified 生产 @Deprecated = 0。
 * FrostedChrome 内 Backdrop+mask 的 DstIn 是方案 C 渐隐，禁止当「旧 fadingEdges」拆掉。
 */
class UnifiedGlassFadeChromeGuardTest {

    @Test
    fun glassFadeChromeDirectoriesExist() {
        val root = SourceGuard.mainJavaRoot().resolve("ui/unified")
        assertTrue(root.resolve("glass").isDirectory)
        assertTrue(root.resolve("fade").isDirectory)
        assertTrue(root.resolve("chrome").isDirectory)
        assertTrue(root.resolve("glass/UnifiedGlassSurface.kt").isFile)
        assertTrue(root.resolve("fade/HorizontalScrollFade.kt").isFile)
        assertTrue(root.resolve("chrome/FrostedChrome.kt").isFile)
        assertTrue(root.resolve("chrome/UnifiedInteractiveChrome.kt").isFile)
    }

    @Test
    fun unifiedGlassSurfaceIsPublicGlassEntry() {
        val glass = SourceGuard.read("ui/unified/glass/UnifiedGlassSurface.kt")
        assertTrue(glass.hasCode("fun UnifiedGlassSurface("))
        val unifiedKt = SourceGuard.mainJavaRoot().resolve("ui/unified").walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
        val otherPublicGlassSurfaces = unifiedKt.filter { file ->
            val text = file.readCode()
            Regex("""^fun UnifiedGlass""").containsMatchIn(text) &&
                file.name != "UnifiedGlassSurface.kt"
        }.map { it.name }
        assertTrue("玻璃表面入口只许 UnifiedGlassSurface：$otherPublicGlassSurfaces", otherPublicGlassSurfaces.none())
    }

    @Test
    fun noHazeAndNoFadingEdgesModifier() {
        val hits = SourceGuard.relativePaths { rel, text ->
            rel.startsWith("ui/unified/") &&
                (
                    text.hasCode("dev.chrisbanes.haze") ||
                        text.hasCode("hazeEffect(") ||
                        text.hasCode("rememberHazeState") ||
                        text.hasCode("Modifier.horizontalFadingEdges") ||
                        text.hasCode("Modifier.verticalFadingEdges")
                    )
        }
        assertTrue("unified 禁止 Haze / fadingEdges：$hits", hits.isEmpty())
    }

    @Test
    fun frostedChromeKeepsBackdropDstInMask() {
        val frosted = SourceGuard.read("ui/unified/chrome/FrostedChrome.kt")
        assertTrue("方案 C 渐隐须保留 Backdrop+DstIn mask", frosted.hasCode("BlendMode.DstIn"))
        assertFalse(frosted.hasCode("hazeEffect("))
    }

    @Test
    fun unifiedProductionHasNoDeprecatedAnnotation() {
        val hits = SourceGuard.relativePaths { rel, text ->
            rel.startsWith("ui/unified/") && Regex("""@Deprecated\s*[\(\n]""").containsMatchIn(text)
        }
        assertTrue("unified 生产 @Deprecated 必须为 0：$hits", hits.isEmpty())
    }

    @Test
    fun deadPublicUnifiedApisAreGone() {
        val unifiedText = SourceGuard.mainJavaRoot().resolve("ui/unified").walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .joinToString("\n") { it.readCode() }
        assertFalse(unifiedText.hasCode("fun UnifiedTonalButton("))
        assertFalse(unifiedText.hasCode("fun UnifiedBottomActionBar("))
        assertFalse(unifiedText.hasCode("fun RowScope.UnifiedBottomActionBarItem("))
        assertFalse(unifiedText.hasCode("fun InteractiveChipPressPopup("))
        assertFalse(unifiedText.hasCode("val LocalChipPressClipEscape"))
        assertFalse(unifiedText.hasCode("fun catalogLiquidBottomBarHighlightRadiusPx("))
        assertFalse(unifiedText.hasCode("suspend fun awaitReleaseThen("))
    }

    @Test
    fun doesNotMergeLayerBackdrop() {
        val glass = SourceGuard.read("ui/unified/glass/UnifiedGlassSurface.kt")
        assertFalse(glass.hasCode("class LayerBackdrop"))
    }
}
