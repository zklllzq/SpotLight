package com.xmankevin.lightspot.ui.business.feed

import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.jetbrains.kotlin.com.intellij.psi.util.PsiTreeUtil
import org.jetbrains.kotlin.psi.KtBlockExpression
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtLambdaArgument
import org.jetbrains.kotlin.psi.KtLambdaExpression
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 含资讯卡片的 Lazy 列表必须接入封面前方预热（[FeedCoverViewportPrefetch]，或经 ProvideNewsFeedListScroll 接入），
 * 否则冷启动后滑入视口的封面要等列表停下才加载。
 */
class FeedCoverPrefetchCoverageGuardTest {

    @Test
    fun lazyListsWithFeedCards_wireCoverPrefetch() {
        val unwired = KotlinAst.mainFiles().filter { (rel, file) ->
            rel.startsWith("ui/") &&
                CardCallees.any { KotlinAst.callCount(file, it) > 0 } &&
                LazyItemCallees.any { KotlinAst.callCount(file, it) > 0 } &&
                PrefetchEntries.none { KotlinAst.callCount(file, it) > 0 }
        }.keys
        SourceGuard.allowlistEqualsExact(unwired, HostedLazyScopeFiles, "资讯卡片 Lazy 列表未接封面前方预热")
    }

    @Test
    fun hostedLazyScope_isProvidedByHomeScreenPrefetch() {
        val home = KotlinAst.parseMain("ui/screens/HomeScreen.kt")
        assertTrue(KotlinAst.callCount(home, "ProvideNewsFeedListScroll") > 0)
        assertTrue(KotlinAst.callCount(home, "homeFeedCoverPrefetchEntries") > 0)
    }

    /** 组合阶段只 remember 建表函数；遍历列表建表必须延后到预热器在后台调用。 */
    @Test
    fun coverEntries_builtLazilyNotInComposition() {
        val offenders = KotlinAst.mainFiles().flatMap { (rel, file) ->
            KotlinAst.collect<KtCallExpression>(file)
                .filter { it.calleeExpression?.text in EntryBuilders }
                .filter { call ->
                    PsiTreeUtil.getParentOfType(call, KtNamedFunction::class.java)
                        ?.annotationEntries?.any { it.shortName?.asString() == "Composable" } == true
                }
                .filterNot { call ->
                    // 建表函数 = remember 尾随 lambda 体内的一条 lambda 语句，而不是直接作调用实参
                    val builder = PsiTreeUtil.getParentOfType(call, KtLambdaExpression::class.java)
                        ?.takeIf { it.parent is KtBlockExpression }
                    val rememberLambda = builder?.let { PsiTreeUtil.getParentOfType(it, KtLambdaExpression::class.java) }
                    val rememberCall = (rememberLambda?.parent as? KtLambdaArgument)?.parent as? KtCallExpression
                    rememberCall?.calleeExpression?.text == "remember"
                }
                .map { "$rel: ${it.text.take(80)}" }
        }
        assertTrue("封面表须以 remember { { 建表 } } 延后构建：$offenders", offenders.isEmpty())
    }

    private companion object {
        val EntryBuilders = setOf("feedCoverPrefetchEntries", "homeFeedCoverPrefetchEntries")
        val CardCallees = listOf(
            "FeedCard",
            "HomeFeedListItem",
            "SwipeActionCard",
            "MyAiProfileReadingFeedRow",
            "ReadLaterFeedRow",
        )
        val LazyItemCallees = listOf("items", "itemsIndexed")
        val PrefetchEntries = listOf("FeedCoverViewportPrefetch", "ProvideNewsFeedListScroll")

        /** LazyListScope 扩展，宿主 HomeScreen 的 ProvideNewsFeedListScroll 已按 homeFeedCoverPrefetchEntries 接入。 */
        val HostedLazyScopeFiles = setOf("ui/screens/HomeScreenHeapsAndFeed.kt")
    }
}
