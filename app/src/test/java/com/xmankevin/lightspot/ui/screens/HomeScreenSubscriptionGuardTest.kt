package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.test.guard.KotlinAst
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtCallableReferenceExpression
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression
import org.jetbrains.kotlin.psi.KtProperty
import org.jetbrains.kotlin.psi.KtValueArgument
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 首页订阅边界守卫：`HomeScreen` 只订 [HomeViewModel] 切片 StateFlow；禁止在 `HomeScreen` 函数体内直订
 * `AppContainer.*DataStore` 的 Flow。按语法树判断（函数按名定位、点调用链真实出现），注释与字符串不参与。
 *
 * 进程门控/壳层调用豁免（非页面数据订阅）：
 * `AppContainer.setUiPerformanceProtected` / `AppContainer.appResumedFlow` / `AppContainer.llmTaskRouter.ensureEmbeddingLoaded`。
 *
 * 依据：openspec change `v14809-home-subscription-settings-vm`（mem-035 per-task flow 同范式）。
 */
class HomeScreenSubscriptionGuardTest {

    private val homeFile get() = KotlinAst.parseMain("ui/screens/HomeScreen.kt")
    private val homeScreen get() = KotlinAst.function(homeFile, "HomeScreen")

    /** `HomeScreen` 内所有 `接收者.collectAsStateWithLifecycle()` 的接收者文本。 */
    private fun collectedReceivers(): Set<String> =
        KotlinAst.collect<KtDotQualifiedExpression>(homeScreen)
            .filter { (it.selectorExpression as? KtCallExpression)?.calleeExpression?.text == "collectAsStateWithLifecycle" }
            .map { it.receiverExpression.text.filterNot(Char::isWhitespace) }
            .toSet()

    @Test
    fun homeScreen_doesNotDirectlyCollectDataStoreFlows() {
        val direct = collectedReceivers().filter { it.startsWith("AppContainer.") && it.contains("DataStore") }
        assertTrue("HomeScreen 不得直订 DataStore Flow：$direct", direct.isEmpty())
    }

    @Test
    fun homeScreen_doesNotSubscribeWholeInsightMap() {
        val chains = KotlinAst.dotChains(homeScreen)
        assertFalse(
            "禁止顶层订阅整份速览 Map（应 per-link observe + distinctUntilChanged）",
            chains.any { it.contains("articleInsightDataStore.allEntriesFlow") },
        )
        assertFalse(
            "禁止顶层订阅整份稍后读 Map（应经 viewModel.readLaterEntries）",
            chains.any { it.contains("readLaterDataStore.allEntriesFlow") },
        )
    }

    @Test
    fun homeScreen_usesViewModelSlices() {
        val slices = collectedReceivers()
        for (slice in RequiredSlices) assertTrue("HomeScreen 须订 $slice", slice in slices)
        // triageDoneLinks 经 inboxTriageUi.inboxAiCandidates 单源消费，Screen 不再单独订
        assertFalse("viewModel.triageDoneLinks" in slices)
    }

    @Test
    fun homeScreen_doesNotRecomputeTriageCandidates() {
        val recompute = KotlinAst.collect<KtCallExpression>(homeScreen)
            .filter { it.calleeExpression?.text == "LaunchedEffect" }
            .filter { call -> call.valueArguments.any { it.text.contains("inboxTriageDone") } }
        assertTrue("分流候选须 VM 单源（inboxTriageUi.inboxAiCandidates），Screen 不得 LaunchedEffect 重算", recompute.isEmpty())
        val triageUi = KotlinAst.collect<KtProperty>(homeScreen).firstOrNull { it.name == "inboxTriageUi" }
        assertTrue(
            "inboxTriageUi 须由 viewModel.inboxTriageUiState 按生命周期订阅",
            triageUi?.delegateExpression?.text?.filterNot(Char::isWhitespace) ==
                "viewModel.inboxTriageUiState.collectAsStateWithLifecycle()",
        )
        // 候选消费已抽到 HomeForegroundPipelineEffects（所有权：订阅在 Screen，副作用在 Effects）
        val effects = KotlinAst.parseMain("ui/screens/home/HomeForegroundPipelineEffects.kt")
        assertTrue(KotlinAst.dotChains(effects).any { it.startsWith("inboxTriageUi.inboxAiCandidates") })
    }

    @Test
    fun autoTriage_drivenByCoordinator_notByComposition() {
        val effects = KotlinAst.parseMain("ui/screens/home/HomeForegroundPipelineEffects.kt")
        val triggerCalls = setOf("bumpInboxTriageTrigger", "notifyInboxTriageAfterFeedRefresh")
        assertTrue(
            "分流续跑 / 自动分流不得在页面组合里触发（被拒后无人补发），须走 InboxTriageCoordinator.driveAutoRun",
            KotlinAst.collect<KtCallExpression>(effects).none { it.calleeExpression?.text in triggerCalls },
        )
        assertFalse("viewModel.inboxTriageRunPending" in collectedReceivers())
        val run = KotlinAst.function(KotlinAst.parseMain("ui/screens/HomeViewModelInitTriageRun.kt"), "installHomeInitTriageRun")
        assertTrue(KotlinAst.dotChains(run).any { it.startsWith("inboxTriage.driveAutoRun") })
    }

    @Test
    fun topicHeapScreen_doesNotReadAppContainer() {
        val file = KotlinAst.parseMain("ui/screens/TopicHeapArticlesScreen.kt")
        assertTrue(KotlinAst.referenceCount(file, "AppContainer") == 0)
        assertTrue(KotlinAst.referenceCount(file, "LocalFeedDisplayCopy") > 0)
        assertTrue(KotlinAst.referenceCount(file, "ContentAreaHorizontalPadding") > 0)
        val args = KotlinAst.collect<KtValueArgument>(file)
            .mapNotNull { arg -> arg.getArgumentName()?.asName?.asString()?.let { it to arg.getArgumentExpression()?.text } }
            .toSet()
        assertTrue("inboxTriageBucket" to "article.bucket" in args)
        assertTrue("surface" to "\"topic_heap\"" in args)
    }

    @Test
    fun homeScreen_doesNotReadPageDataStoresDirectly() {
        val chains = KotlinAst.dotChains(homeFile)
        assertFalse(chains.any { it.startsWith("AppContainer.readLaterDataStore") })
        assertFalse(chains.any { it.startsWith("AppContainer.articleInsightDataStore") })
        assertTrue(
            KotlinAst.collect<KtCallableReferenceExpression>(homeFile)
                .any { it.text.filterNot(Char::isWhitespace) == "viewModel::observeArticleInsightCardFields" },
        )
    }

    @Test
    fun insightCard_subscribesPerLinkViaViewModel() {
        val observe = KotlinAst.function(KotlinAst.parseMain("ui/screens/HomeViewModel.kt"), "observeArticleInsightCardFields")
        val observeChains = KotlinAst.dotChains(observe)
        assertTrue(observeChains.any { it.contains("articleInsightDataStore.observe(link)") })
        assertTrue(KotlinAst.callCount(observe, "distinctUntilChanged") > 0)
        val helper = KotlinAst.function(KotlinAst.parseMain("ui/screens/HomeScreenFeed.kt"), "rememberArticleInsightCardFields")
        assertTrue(KotlinAst.referenceCount(helper, "AppContainer") == 0)
        assertTrue(KotlinAst.collect<KtCallExpression>(helper).any { it.text.filterNot(Char::isWhitespace) == "observe(link)" })
        assertTrue(KotlinAst.referenceCount(helper, "allEntriesFlow") == 0)
    }

    private companion object {
        val RequiredSlices = setOf(
            "viewModel.topicTagPanelUsesTopics",
            "viewModel.aiUserProfile",
            "viewModel.readLaterEntries",
            "viewModel.aiInsightReschedulePending",
            "viewModel.homeBatchRunPending",
        )
    }
}
