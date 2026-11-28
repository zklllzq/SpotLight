package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 「Screen 禁直读 AppContainer」守卫：文章页 [ArticleScreen] 及其直接调用的私有组合体
 * `rememberArticleBlocksState` 禁止直接读写 `AppContainer.*DataStore` / `*Repository` /
 * `*Coordinator` 等数据层；页面数据必须经 [HomeViewModel] 切片。
 *
 * 豁免（进程门控/壳层，非页面数据订阅）：
 * `AppContainer.setUiPerformanceProtected` / `AppContainer.appResumedFlow` /
 * `AppContainer.llmTaskRouter.ensureEmbeddingLoaded`。
 *
 * 不在本守卫范围（v14810 task 9.7 记录）：
 * - 文件内顶层 suspend helper（`decodeBitmapForFullscreen` / `decodeDrawableForFullscreen` /
 *   `loadFullscreenInlineSvg` / `resolveArticleDisplayBlocksForUi`）：非组合体工具函数。
 * - `FullscreenImageOverlay`：由 MainActivity 根层 `ArticleFullscreenGalleryHost` 渲染，
 *   不在 `ArticleScreen` 调用树内。
 *
 * 依据：`.cursor/rules/screen-no-appcontainer.mdc`、openspec change `v14810-system-fixes` D11。
 */
class ArticleScreenNoAppContainerGuardTest {

    @Test
    fun articleScreen_doesNotDirectlyTouchAppContainerDataLayer() {
        val src = SourceGuard.readFamily("ui/screens/ArticleScreen.kt")
        val body = src.substring(src.indexOf("fun ArticleScreen("))
        val hits = Regex("""AppContainer\.\w+""")
            .findAll(body)
            .map { it.value }
            .filter { it !in EXEMPTIONS }
            .toList()
        assertFalse(
            "ArticleScreen 不得直读 AppContainer 数据层（豁免：" + EXEMPTIONS.joinToString(", ") + "）：\n" +
                hits.distinct().joinToString("\n"),
            hits.isNotEmpty(),
        )
    }

    @Test
    fun rememberArticleBlocksState_doesNotDirectlyTouchAppContainerDataLayer() {
        val src = SourceGuard.readExact("ui/screens/ArticleScreenState.kt")
        val start = "internal fun rememberArticleBlocksState("
        val end = "internal suspend fun resolveArticleDisplayBlocksForUi("
        assertTrue("锚点失效：rememberArticleBlocksState 不在 ArticleScreenState.kt", src.contains(start) && src.contains(end))
        val body = src.substringAfter(start).substringBefore(end)
        val hits = Regex("""AppContainer\.\w+""")
            .findAll(body)
            .map { it.value }
            .filter { it !in EXEMPTIONS }
            .toList()
        assertFalse(
            "rememberArticleBlocksState 不得直读 AppContainer 数据层：\n" +
                hits.distinct().joinToString("\n"),
            hits.isNotEmpty(),
        )
        assertFalse(
            "WAF 经 ArticleSessionViewModel，rememberArticleBlocksState 不得直订协调器",
            body.hasCode("ArticleWafUnlockCoordinator"),
        )
        assertFalse(
            "人机验证 Store 不得由 Screen 直读",
            body.hasCode("WafHumanCaptchaHostStore") || body.hasCode("WafHumanCaptchaHostMemory"),
        )
    }

    @Test
    fun articleScreen_usesViewModelSlices() {
        val screen = SourceGuard.readExact("ui/screens/ArticleScreen.kt")
        val screenState = SourceGuard.readExact("ui/screens/ArticleScreenState.kt")
        val animatedBody = SourceGuard.readExact("ui/screens/ArticleScreenAnimatedBody.kt")
        val articleFamily = screen + screenState + animatedBody
        val requiredSlices = listOf(
            "viewModel.topicClassificationTagToTopic",
            "viewModel.topicClassificationCustomTopics",
            "viewModel.aiUserProfile",
            "articleSession.getArticleInsight(",
            "articleSession.getArticleInsightsBatch(",
            "articleSession.getArticleBlockCacheEntry(",
            "articleSession.getCachedFeedItemByLink(",
        )
        val missing = requiredSlices.filterNot { articleFamily.contains(it) }
        assertFalse(
            "ArticleScreen 列表态经 HomeViewModel 切片、文章数据经 ArticleSessionViewModel 切片，缺少：\n" + missing.joinToString("\n"),
            missing.isNotEmpty(),
        )
        val homeVm = SourceGuard.readExact("ui/screens/HomeViewModel.kt")
        val movedToSession = listOf(
            "fun getArticleInsight(", "fun getArticleInsightsBatch(", "fun getArticleBlockCacheEntry(",
            "fun saveArticleBlockCacheEntry(", "fun getArticleDisplayCopySidecarEntry(", "fun saveArticleTranslatedDisplayCopy(",
            "fun getCachedFeedItemByLink(", "fun upsertQuestionBoxEntry(", "fun removeReadLink(",
            "fun addOrUpdateReadLaterEntry(", "fun mergeAndPersistArticleFullTextIfBetter(",
        )
        val leaked = movedToSession.filter { homeVm.contains(it) }
        assertFalse("文章会话数据切片已归 ArticleSessionViewModel，HomeViewModel 不得再长回：$leaked", leaked.isNotEmpty())
    }

    companion object {
        private val EXEMPTIONS = setOf(
            "AppContainer.setUiPerformanceProtected",
            "AppContainer.appResumedFlow",
            "AppContainer.llmTaskRouter",
        )
    }
}
