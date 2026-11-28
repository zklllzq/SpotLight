package com.xmankevin.lightspot.test.guard

import org.jetbrains.kotlin.psi.KtCallExpression
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 「下面那层被压着」只看上层开没开，不看上层还在不在：正文关页时 [selectedArticle] 要等收回播完才清空，
 * 拿它判压着会让下面那层晚半秒才退回。正文一律走 `articleCovering()` / `homePaneArticleCovering()`。
 */
class FluxCoverPredicateGuardTest {

    private val coverCalls = setOf("fluxCovered", "fluxParentRecede")
    private val rawArticlePresence = listOf("selectedArticle", "hasArticle", "homePaneArticle")

    @Test
    fun coverArguments_neverReadRawArticlePresence() {
        val offenders = KotlinAst.mainFiles().flatMap { (path, file) ->
            KotlinAst.collect<KtCallExpression>(file)
                .filter { it.calleeExpression?.text in coverCalls }
                .flatMap { call ->
                    call.valueArguments.mapNotNull { arg ->
                        val expr = arg.getArgumentExpression() ?: return@mapNotNull null
                        rawArticlePresence.firstOrNull { KotlinAst.referenceCount(expr, it) > 0 }
                            ?.let { "$path: ${call.calleeExpression?.text}(… $it …)" }
                    }
                }
        }
        assertTrue("压着判断不得直接读正文在不在：\n${offenders.joinToString("\n")}", offenders.isEmpty())
    }

    @Test
    fun homeArticleCover_usesClosingAwarePredicate() {
        // 横屏资讯子栏的正文 / 覆盖判定归 HomePaneArticleStore，栏目层只调它的 resolve。
        val store = KotlinAst.parseMain("ui/HomePaneArticleStore.kt")
        assertTrue(KotlinAst.callCount(store, "homePaneArticleCovering") >= 1)
        val layers = KotlinAst.parseMain("ui/LightSpotHomeTabPagerLayers.kt")
        assertTrue(KotlinAst.callCount(layers, "HomePaneArticleStore") >= 1)
        val main = KotlinAst.parseMain("MainActivity.kt")
        assertTrue("竖屏正文层开没开须走 articleCovering()", KotlinAst.callCount(main, "articleCovering") >= 1)
    }
}
