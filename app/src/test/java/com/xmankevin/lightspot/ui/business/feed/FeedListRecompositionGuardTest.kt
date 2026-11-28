package com.xmankevin.lightspot.ui.business.feed

import com.xmankevin.lightspot.test.guard.KotlinAst
import org.jetbrains.kotlin.com.intellij.psi.util.PsiTreeUtil
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression
import org.jetbrains.kotlin.psi.KtLambdaExpression
import org.jetbrains.kotlin.psi.KtParameter
import org.jetbrains.kotlin.psi.KtProperty
import org.jetbrains.kotlin.psi.KtValueArgument
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 资讯卡列表不得因与本卡无关的数据变化整批重组：
 * 1. 卡片不留未使用参数（曾有 isVectorized 随后台向量化逐篇变化，让整列卡白重组）；
 * 2. 左滑展开 key 以读取函数传递，只在副作用里读；
 * 3. 稍后阅读 / 不感兴趣列表项按 link 派生页面级集合，不传整份集合、不在页面组合阶段读整份集合。
 */
class FeedListRecompositionGuardTest {

    @Test
    fun feedCards_haveNoUnusedParameters() {
        listOf("ui/business/feed/FeedCard.kt", "ui/business/feed/SwipeActionCard.kt").forEach { rel ->
            val suppressed = KotlinAst.collect<KtParameter>(KotlinAst.parseMain(rel)).filter { param ->
                param.annotationEntries.any { it.text.contains("UNUSED_PARAMETER") }
            }
            assertTrue("$rel 存在未使用参数：${suppressed.map { it.name }}", suppressed.isEmpty())
        }
    }

    @Test
    fun expandedSwipeKey_isPassedAsReader() {
        val offenders = KotlinAst.mainFiles().flatMap { (rel, file) ->
            KotlinAst.collect<KtParameter>(file)
                .filter { it.name == "expandedSwipeKey" }
                .filter { it.typeReference?.text?.filterNot(Char::isWhitespace) != "()->String?" }
                .map { "$rel: ${it.text}" }
        }
        assertTrue("expandedSwipeKey 须为 () -> String? 读取函数：$offenders", offenders.isEmpty())
    }

    @Test
    fun collapseEpoch_isPassedAsReader() {
        val offenders = KotlinAst.mainFiles().flatMap { (rel, file) ->
            KotlinAst.collect<KtParameter>(file)
                .filter { it.name == "collapseEpoch" }
                .filter { it.typeReference?.text?.filterNot(Char::isWhitespace) != "()->Int" }
                .map { "$rel: ${it.text}" }
        }
        assertTrue("collapseEpoch 须为 () -> Int 读取函数：$offenders", offenders.isEmpty())
    }

    @Test
    fun readLaterRow_takesPerLinkValuesNotWholeCollections() {
        val params = KotlinAst.function(KotlinAst.parseMain("ui/screens/ReadLaterFeedRow.kt"), "ReadLaterFeedRow")
            .valueParameters.mapNotNull { it.name }
        listOf("favoriteLinks", "articleInsights", "articlePodcastLinks").forEach { name ->
            assertFalse("ReadLaterFeedRow 不得接收整份集合 $name", name in params)
        }
    }

    @Test
    fun readLaterAndNotInterested_doNotDelegateWholeCollectionsInComposition() {
        listOf("ui/screens/ReadLaterScreen.kt", "ui/screens/NotInterestedScreen.kt").forEach { rel ->
            val delegated = KotlinAst.collect<KtProperty>(KotlinAst.parseMain(rel))
                .filter { it.delegateExpression != null && it.name in PerLinkCollections }
                .map { it.name }
            assertTrue("$rel 页面组合阶段读整份集合：$delegated", delegated.isEmpty())
        }
    }

    @Test
    fun swipeOffset_readOutsideComposition() {
        val offenders = SwipeCardFiles.flatMap { rel -> swipeOffsetCompositionReads(rel) }
        assertTrue("左滑卡片组合阶段读 offsetX.value（拖动会逐帧重组整卡）：$offenders", offenders.isEmpty())
    }

    private fun swipeOffsetCompositionReads(rel: String): List<String> =
        KotlinAst.collect<KtDotQualifiedExpression>(KotlinAst.parseMain(rel))
            .filter { it.text == "offsetX.value" }
            .filterNot { read ->
                val lambda = PsiTreeUtil.getParentOfType(read, KtLambdaExpression::class.java) ?: return@filterNot false
                val argument = PsiTreeUtil.getParentOfType(lambda, KtValueArgument::class.java)
                val call = PsiTreeUtil.getParentOfType(lambda, KtCallExpression::class.java)
                argument?.getArgumentName()?.asName?.asString() in SwipeCallbackArgs ||
                    call?.calleeExpression?.text in SwipeOffsetReaders
            }
            .map { "$rel: ${it.parent.text.take(80)}" }

    private companion object {
        val SwipeCardFiles = listOf(
            "ui/business/feed/SwipeActionCard.kt",
            "ui/screens/PodcastScreenSwipeDeleteCard.kt",
        )
        val SwipeOffsetReaders = setOf(
            "LaunchedEffect", "snapshotFlow", "collect", "derivedStateOf", "launch", "graphicsLayer",
            "swipeRevealWidth", "offset", "onSizeChanged", "detectHorizontalDragGestures",
        )
        val SwipeCallbackArgs = setOf("onClick", "onDragEnd", "onHorizontalDrag")
        val PerLinkCollections = setOf(
            "favoriteLinks", "favoriteLinksLoaded", "readLinks", "niEntries", "articleInsights", "articlePodcastLinks",
        )
    }
}
