package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.fakes.FakeFeedItem
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.ui.screens.home.InboxTriageUiState
import com.xmankevin.lightspot.test.guard.KotlinAst
import org.jetbrains.kotlin.psi.KtProperty
import org.jetbrains.kotlin.psi.KtCallExpression
/**
 * 搬家前锁人能感觉到的三条路径：开文章、搜索、分流。
 * 不替代真机；锁 Screen/VM 可见契约，阶段 2 拆 Home 后必须仍成立。
 */
class HomeUserPathCharacterizationTest {

    @Test
    fun fakeFeedItem_roundTripsArticleStateSelected() {
        val item = FakeFeedItem.sample(link = "https://lightspot.test/open")
        val state = ArticleState(selectedArticle = item, navigateToArticle = true)
        assertEquals(item.link, state.selectedArticle?.link)
        assertEquals("样例资讯", state.selectedArticle?.title)
        assertTrue(state.navigateToArticle)
        assertNull(ArticleState().selectedArticle)
    }

    @Test
    fun openArticlePath_persistsLinkAndPagerCallsViewModel() {
        val session = SourceGuard.readFamily("ui/article/ArticleSessionViewModel.kt")
        val models = SourceGuard.readFamily("data/article/ArticleSessionModels.kt")
        val persist = SourceGuard.readFamily("data/article/ArticleSessionCoordinator.kt")
        assertTrue(session.hasCode("fun openArticle("))
        assertTrue(session.hasCode("persistOpenArticleState(item.link, presentationTab)"))
        assertTrue(session.hasCode("savedStateHandle[ArticleSessionCoordinator.KEY_OPEN_ARTICLE_LINK] = link"))
        assertTrue(persist.hasCode("const val KEY_OPEN_ARTICLE_LINK = \"home.open_article_link\""))
        assertTrue(session.hasCode("HomeArticleRestoreBridge.notifyMiss(link)"))
        assertTrue(session.hasCode("articleHelper.openArticle("))
        val persistAt = session.indexOf("persistOpenArticleState(item.link, presentationTab)")
        val helperAt = session.indexOf("articleHelper.openArticle(")
        assertTrue(persistAt >= 0 && helperAt > persistAt)
        val pager = SourceGuard.readFamily("ui/LightSpotHomeTabPagerLayers.kt")
        assertTrue(pager.hasCode("articleSession.openArticle(item, isDark)"))
        assertTrue(models.hasCode("val selectedArticle: FeedItem? = null"))
        assertTrue(models.hasCode("val navigateToArticle: Boolean = false"))
    }

    @Test
    fun searchPath_blankDoesNothingAndScreenCallsViewModel() {
        val vm = SourceGuard.readFamily("ui/screens/HomeViewModel.kt")
        val search = SourceGuard.readFamily("ui/screens/HomeSearchViewModel.kt")
        val models = SourceGuard.readFamily("data/llm/aisearch/SearchModels.kt")
        val searchFn = search.let { KotlinAst.functionTail(it, "search") }
        val policy = SourceGuard.readFamily("ui/screens/home/HomeSearchListScenePolicy.kt")
        assertTrue(policy.hasCode("fun shouldSearchOnFieldText(text: String): Boolean = text.isNotBlank()"))
        val blankGate = searchFn.substringAfter("if (!HomeSearchListScenePolicy.shouldSearchOnFieldText(keyword)) {")
            .substringBefore("}")
        assertTrue("空白关键字须在防抖/搜索前 return", blankGate.hasCode("return"))
        assertTrue(searchFn.indexOf("shouldSearchOnFieldText(keyword)") < searchFn.indexOf("deps.search.search(k)"))
        assertTrue(searchFn.hasCode("deps.search.search(k)"))
        assertTrue(models.hasCode("val searchQuery: String = \"\""))
        assertTrue(models.hasCode("val isSearchMode: Boolean = false"))
        assertFalse("搜索入口不得再经 Home 转发", vm.hasCode("fun search(keyword: String) = homeSearch.search(keyword)"))
        val home = SourceGuard.readFamily("ui/screens/HomeScreen.kt")
        assertTrue(home.hasCode("rememberHomeSearchViewModel()"))
        assertTrue(home.hasCode("homeSearch.search(newText)") || home.hasCode("homeSearch.search(next.text)"))
        assertTrue(home.hasCode("\"搜索资讯⋯\""))
    }

    @Test
    fun triagePath_singleSourceCandidatesAndTriggerGeneration() {
        val vm = SourceGuard.readFamily("ui/screens/HomeViewModel.kt")
        val coordinator = SourceGuard.readFamily("data/llm/inboxtriage/InboxTriageCoordinator.kt")
        val triageUi = SourceGuard.readFamily("ui/screens/home/InboxTriageUiState.kt")
        assertTrue(triageUi.hasCode("val inboxAiCandidates: List<FeedItem> = emptyList()"))
        assertTrue(vm.hasCode("val inboxTriageTriggerGeneration: StateFlow<Long>"))
        assertTrue(vm.hasCode("internal fun bumpInboxTriageTrigger("))
        assertTrue(coordinator.hasCode("fun bump("))
        assertTrue(coordinator.hasCode("HomeForegroundPipeline.evaluateTriageBump("))
        val homeScreen = KotlinAst.function(KotlinAst.parseMain("ui/screens/HomeScreen.kt"), "HomeScreen")
        val homeProps = KotlinAst.collect<KtProperty>(homeScreen)
        assertTrue(
            homeProps.firstOrNull { it.name == "inboxTriageUi" }?.delegateExpression?.text?.filterNot(Char::isWhitespace) ==
                "viewModel.inboxTriageUiState.collectAsStateWithLifecycle()",
        )
        assertFalse(
            "触发代数只在 VM（inboxTriageTriggerGeneration），Screen 不得另持本地 nonce 双轨",
            homeProps.any { Regex("(?i)triage.*(nonce|trigger|generation)").containsMatchIn(it.name.orEmpty()) },
        )
        assertFalse(
            "Screen 不得 LaunchedEffect 重算分流候选",
            KotlinAst.collect<KtCallExpression>(homeScreen).any { call ->
                call.calleeExpression?.text == "LaunchedEffect" && call.valueArguments.any { it.text.contains("inboxTriageDone") }
            },
        )
        // 候选消费在 HomeForegroundPipelineEffects（从 HomeScreen 按域抽出）
        val effects = KotlinAst.parseMain("ui/screens/home/HomeForegroundPipelineEffects.kt")
        assertTrue(KotlinAst.dotChains(effects).any { it.startsWith("inboxTriageUi.inboxAiCandidates") })
        val ui = InboxTriageUiState(inboxAiCandidates = listOf(FakeFeedItem.sample()))
        assertEquals(1, ui.inboxAiCandidates.size)
        assertEquals("https://lightspot.test/article", ui.inboxAiCandidates.single().link)
    }
}
