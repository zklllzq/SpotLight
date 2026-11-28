package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 主审视阶段 3 页所有权：设置/列表 VM 身体零总容器；搜索结果订搜索会话；
 * 洞察卡在 business；文章图片比例缓存在 data。
 */
class SettingsListViewModelInjectionGuardTest {

    private val injectedVms = listOf(
        "ui/screens/PodcastViewModel.kt" to "class PodcastViewModel(",
        "ui/screens/MyAiProfileViewModel.kt" to "class MyAiProfileViewModel(",
        "ui/screens/InferenceTaskListViewModel.kt" to "class InferenceTaskListViewModel(",
        "ui/screens/WatchlistViewModel.kt" to "class WatchlistViewModel(",
        "ui/screens/ReadingInsightsViewModel.kt" to "class ReadingInsightsViewModel(",
        "ui/screens/BriefBuilderViewModel.kt" to "class BriefBuilderViewModel(",
        "ui/screens/PodcastSettingsViewModel.kt" to "class PodcastSettingsViewModel(",
        "ui/screens/ReadLaterViewModel.kt" to "class ReadLaterViewModel(",
        "ui/screens/NotInterestedViewModel.kt" to "class NotInterestedViewModel(",
        "ui/screens/TopicClassificationViewModel.kt" to "class TopicClassificationViewModel(",
        "ui/screens/DataCleanupViewModel.kt" to "class DataCleanupViewModel(",
        "ui/screens/ConfigImportExportViewModel.kt" to "class ConfigImportExportViewModel(",
        "ui/screens/LlmSettingsViewModel.kt" to "class LlmSettingsViewModel(",
        "ui/screens/QuestionBoxViewModel.kt" to "class QuestionBoxViewModel(",
        "ui/screens/RssSettingsViewModel.kt" to "class RssSettingsViewModel(",
        "ui/screens/MoreSettingsViewModel.kt" to "class MoreSettingsViewModel(",
        "ui/screens/CloudLlmSettingsViewModel.kt" to "class CloudLlmSettingsViewModel(",
        "ui/screens/HomeSearchViewModel.kt" to "class HomeSearchViewModel(",
    )

    private fun stripCompanionObjects(src: String): String {
        val out = StringBuilder()
        var i = 0
        while (i < src.length) {
            val idx = src.indexOf("companion object", i)
            if (idx < 0) {
                out.append(src, i, src.length)
                break
            }
            out.append(src, i, idx)
            val brace = src.indexOf('{', idx)
            if (brace < 0) break
            var depth = 0
            var j = brace
            while (j < src.length) {
                when (src[j]) {
                    '{' -> depth++
                    '}' -> {
                        depth--
                        if (depth == 0) {
                            j++
                            break
                        }
                    }
                }
                j++
            }
            i = j
        }
        return out.toString()
    }

    private fun classBodyWithoutCompanions(src: String, classSig: String): String {
        val classStart = src.indexOf(classSig)
        assertTrue("找不到 $classSig", classStart >= 0)
        return stripCompanionObjects(src.substring(classStart))
    }

    @Test
    fun injectedViewModelBodies_neverMentionAppContainer() {
        for ((path, classSig) in injectedVms) {
            val src = SourceGuard.readExact(path)
            val body = classBodyWithoutCompanions(src, classSig)
            assertFalse(
                "$path 身体（已剥全部 companion）不得出现 AppContainer：\n$body",
                body.hasCode("AppContainer"),
            )
            assertTrue("$path Factory 须装配依赖", src.hasCode("fun Factory("))
            if (path.endsWith("ConfigImportExportViewModel.kt")) {
                assertFalse(
                    "$path Factory 只订 Graph.require，不得再读 AppContainer",
                    src.hasCode("AppContainer"),
                )
                assertTrue(src.hasCode("ConfigExportImportGraph.require()"))
            } else {
                assertTrue("$path Factory 是装配点", src.hasCode("AppContainer."))
            }
        }
    }

    @Test
    fun homeViewModelBody_neverMentionsAppContainer() {
        val src = SourceGuard.readExact("ui/screens/HomeViewModel.kt")
        val body = classBodyWithoutCompanions(src, "class HomeFeedViewModel(")
        assertFalse(
            "HomeViewModel 身体（已剥 companion）不得出现 AppContainer：\n$body",
            body.hasCode("AppContainer"),
        )
        assertTrue("HomeViewModel Factory 须装配依赖", src.hasCode("fun Factory("))
    }

    @Test
    fun homeViewModelInitSplits_neverMentionAppContainer() {
        val splits = listOf(
            "ui/screens/HomeViewModelInitFeed.kt",
            "ui/screens/HomeViewModelInitTriageCollectors.kt",
            "ui/screens/HomeViewModelInitTriageRun.kt",
            "ui/screens/HomeViewModelArticleBind.kt",
        )
        for (path in splits) {
            val src = SourceGuard.readExact(path)
            assertFalse(
                "$path 是首页 ViewModel 身体的分文件，不得出现 AppContainer",
                src.hasCode("AppContainer"),
            )
        }
    }

    @Test
    fun leftoverListVms_readPodcastsThroughPlaybackCoordinator() {
        val classSigs = mapOf(
            "ui/screens/ReadLaterViewModel.kt" to "class ReadLaterViewModel(",
            "ui/screens/NotInterestedViewModel.kt" to "class NotInterestedViewModel(",
            "ui/screens/TopicClassificationViewModel.kt" to "class TopicClassificationViewModel(",
            "ui/screens/DataCleanupViewModel.kt" to "class DataCleanupViewModel(",
            "ui/screens/InferenceTaskListViewModel.kt" to "class InferenceTaskListViewModel(",
        )
        for ((path, classSig) in classSigs) {
            val body = classBodyWithoutCompanions(SourceGuard.readExact(path), classSig)
            assertFalse("$path 身体不得直读 podcastDataStore", body.hasCode("podcastDataStore"))
        }
        val dataCleanup = classBodyWithoutCompanions(
            SourceGuard.readExact("ui/screens/DataCleanupViewModel.kt"),
            "class DataCleanupViewModel(",
        )
        assertTrue(
            "清理播客须走 playback.clearAllPodcasts",
            dataCleanup.hasCode("runtime.playback.clearAllPodcasts()"),
        )
    }

    @Test
    fun inferenceTaskList_readsPodcastsThroughPlaybackCoordinator() {
        val src = SourceGuard.readExact("ui/screens/InferenceTaskListViewModel.kt")
        val body = classBodyWithoutCompanions(src, "class InferenceTaskListViewModel(")
        assertFalse("推理列表不得直读 podcastDataStore", body.hasCode("podcastDataStore"))
        assertTrue("现有播客 id 须订 playback.allPodcasts", body.hasCode("deps.playback.allPodcasts()"))
        assertTrue("取消播客任务须走 playback.deletePodcast", body.hasCode("deps.playback.deletePodcast("))
    }

    @Test
    fun aiSearchResultScreen_subscribesToHomeSearchSession() {
        val src = SourceGuard.readExact("ui/screens/AiSearchResultScreen.kt")
        assertTrue("结果页须 remember Activity 级 HomeSearchViewModel", src.hasCode("rememberHomeSearchViewModel()"))
        assertTrue("结果页须订 HomeSearchViewModel.state", src.hasCode("homeSearch.state"))
        assertFalse("不得再经 Home 转一层", src.hasCode("homeViewModel.homeSearch"))
        assertFalse("结果页不得再以 HomeViewModel 为搜索主人", src.hasCode("homeViewModel: HomeViewModel"))
        assertTrue("结果页须订首页 Feed 切片", src.hasCode("homeFeedState: StateFlow<FeedState>"))
        assertFalse(
            "不得再吃父级塞进来的 items 列表参数",
            src.hasCode("items: List<FeedItem>"),
        )
        val overlay = SourceGuard.readExact("ui/HomeNewsL2Overlay.kt")
        assertFalse("首页 L2 不得再 dump aiSearchResults", overlay.hasCode("items = aiSearch"))
        val settings = SourceGuard.readExact("ui/adaptive/SettingsL2Content.kt")
        assertFalse(
            "设置 L2 不得再 dump searchState 列表",
            settings.hasCode("items = viewModel.searchState"),
        )
        val home = SourceGuard.readExact("ui/screens/HomeScreen.kt")
        assertTrue(home.hasCode("rememberHomeSearchViewModel()"))
        assertFalse(home.hasCode("viewModel.searchState"))
        assertFalse(home.hasCode("homeViewModel.homeSearch"))
        val main = SourceGuard.readFamily("MainActivity.kt")
        assertFalse(main.hasCode("viewModel.searchState"))
        val layers = SourceGuard.readExact("ui/LightSpotHomeTabPagerLayers.kt")
        assertFalse(layers.hasCode("viewModel.searchState"))
        assertTrue(layers.hasCode("rememberHomeSearchViewModel()"))
    }

    @Test
    fun insightCards_liveInBusiness_notUnified() {
        assertTrue(
            "洞察卡须在 ui/business",
            SourceGuard.exists("ui/business/UnifiedInsightComponents.kt"),
        )
        assertFalse(
            "洞察卡不得再留在 ui/unified",
            SourceGuard.exists("ui/unified/UnifiedInsightComponents.kt"),
        )
        val business = SourceGuard.readExact("ui/business/UnifiedInsightComponents.kt")
        assertFalse("迁走后仍不得读 data.*", business.hasCode("import com.xmankevin.lightspot.data."))
        assertTrue(business.hasCode("fun UnifiedAiInsightCard("))
        assertTrue(business.hasCode("fun UnifiedInsightCard("))
    }

    @Test
    fun configImportExportFactory_usesBoundRuntime_notPerStoreAppContainer() {
        val src = SourceGuard.readExact("ui/screens/ConfigImportExportViewModel.kt")
        val factory = src.substringAfter("companion object")
        assertTrue("Factory 须订 Graph 已装配的导入导出运行时", factory.hasCode("ConfigExportImportGraph.require()"))
        assertFalse("Factory 不得再枚举 favoritesDataStore", factory.hasCode("favoritesDataStore"))
        assertFalse("Factory 不得再枚举 rssSourceDataStore", factory.hasCode("rssSourceDataStore"))
        assertFalse("Factory 不得再点名 feedRepository", factory.hasCode("feedRepository"))
        assertFalse("Factory 不得再读 AppContainer", factory.hasCode("AppContainer"))
        assertTrue("Factory 须把 Graph 运行时交给 Dependencies", factory.hasCode("runtime = ConfigExportImportGraph.require()"))
        val bindings = SourceGuard.readExact("core/graph/ProcessGraphBindings.kt")
        assertTrue(bindings.hasCode("bindConfigExportImportRuntime(container)"))
        val graph = SourceGuard.readExact("core/graph/ConfigProcessGraph.kt")
        assertTrue(graph.hasCode("ConfigImportContentStores("))
        assertTrue(graph.hasCode("ConfigImportAiStores("))
        assertTrue(graph.hasCode("ConfigImportPodcastStores("))
        assertTrue("进程 scope 须在 Graph 装配进运行时", graph.hasCode("appScope = container.appScope"))
        val runtime = SourceGuard.readExact("data/prefs/ConfigExportImportRuntime.kt")
        assertTrue(runtime.hasCode("fun importFromStream("))
        assertTrue(runtime.hasCode("fun readFromDataStores("))
        assertTrue(runtime.hasCode("val appScope: CoroutineScope"))
        assertFalse("data 运行时不得出现 AppContainer", runtime.hasCode("AppContainer"))
    }

    @Test
    fun articleImageRatioCache_livesInDataArticle() {
        assertTrue(
            "比例缓存须在 data/article",
            SourceGuard.exists("data/article/ArticleImageRatioCache.kt"),
        )
        assertFalse(
            "画面包不得再持有比例缓存",
            SourceGuard.exists("ui/article/ArticleImageRatioCache.kt"),
        )
        val cache = SourceGuard.readExact("data/article/ArticleImageRatioCache.kt")
        assertFalse("data 层不得 import ui", cache.hasCode("import com.xmankevin.lightspot.ui."))
        val articleScreen = SourceGuard.readExact("ui/screens/ArticleScreen.kt")
        assertTrue(
            "文章画面订 data 缓存",
            articleScreen.hasCode("import com.xmankevin.lightspot.data.article.ArticleImageRatioCache"),
        )
    }
}
