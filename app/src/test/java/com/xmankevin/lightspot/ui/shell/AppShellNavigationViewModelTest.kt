package com.xmankevin.lightspot.ui.shell

import com.xmankevin.lightspot.test.guard.hasCode
import androidx.lifecycle.SavedStateHandle
import com.xmankevin.lightspot.cli.CliProductSurface
import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.data.article.ArticlePresentationTab
import com.xmankevin.lightspot.ui.adaptive.ChildPaneRoute
import com.xmankevin.lightspot.ui.adaptive.RotationPageStatePreserver
import com.xmankevin.lightspot.ui.adaptive.encode
import com.xmankevin.lightspot.ui.screens.home.HomeNewsL2Route
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppShellNavigationViewModelTest {

    @Test
    fun settingsL2Ids_coverProductSurfaceKeys() {
        val known = SubPageRoute.known.map { it.id }.toSet()
        assertTrue(
            "设置 L2 未进 SubPageRoute: ${CliProductSurface.settingsL2Keys - known}",
            CliProductSurface.settingsL2Keys.all { it in known },
        )
    }

    @Test
    fun fromId_roundTripAndBlankIsNone() {
        assertNull(SubPageRoute.fromId(null))
        assertNull(SubPageRoute.fromId(""))
        assertEquals(SubPageRoute.Rss, SubPageRoute.fromId("rss"))
        assertEquals("custom", (SubPageRoute.fromId("custom") as SubPageRoute.Unknown).raw)
    }

    @Test
    fun savedState_restoresTabAndSubpage() {
        val vm = AppShellNavigationViewModel(
            SavedStateHandle(
                mapOf(
                    AppShellNavigationViewModel.KEY_TAB to ArticlePresentationTab.SETTINGS,
                    AppShellNavigationViewModel.KEY_SUB to "rss",
                ),
            ),
        )
        assertEquals(ArticlePresentationTab.SETTINGS, vm.selectedTab.value)
        assertEquals(SubPageRoute.Rss, vm.subPage.value)
        assertEquals("tab=2;sub=rss", vm.formatCliRoute(null, searchViewportVisible = false, topicHeapVisible = false))
    }

    @Test
    fun savedState_restoresChildStacks_butScrollDoesNotSurviveNewViewModel() {
        val handle = SavedStateHandle()
        val first = AppShellNavigationViewModel(handle)
        first.selectTab(ArticlePresentationTab.SETTINGS)
        first.open(SubPageRoute.Rss)
        first.settingsChildStack.push(
            ChildPaneRoute.ArticleFromSettings("https://lightspot.test/a"),
        )
        first.scrollStore.putLazy("settings:rss", 4, 18)
        first.scrollStore.putColumnPx("settings:cloud_llm", 220)
        assertEquals(4, first.scrollStore.lazyIndex("settings:rss"))
        assertEquals(220, first.scrollStore.columnPx("settings:cloud_llm"))
        val restored = AppShellNavigationViewModel(handle)
        assertEquals(ArticlePresentationTab.SETTINGS, restored.selectedTab.value)
        assertEquals(SubPageRoute.Rss, restored.subPage.value)
        assertEquals(
            "article:https://lightspot.test/a",
            restored.settingsChildStack.top.encode(),
        )
        assertEquals(0, restored.scrollStore.lazyIndex("settings:rss"))
        assertEquals(0, restored.scrollStore.lazyOffset("settings:rss"))
        assertEquals(0, restored.scrollStore.columnPx("settings:cloud_llm"))
        assertFalse(handle.keys().any { it.startsWith("shell_scroll_") })
    }

    @Test
    fun reenteringSubPage_resetsScrollToDefault() {
        val vm = AppShellNavigationViewModel(SavedStateHandle())
        vm.open(SubPageRoute.Rss)
        vm.scrollStore.putLazy("settings:rss", 6, 24)
        vm.open(null)
        vm.open(SubPageRoute.Rss)
        assertEquals(0, vm.scrollStore.lazyIndex("settings:rss"))
        assertEquals(0, vm.scrollStore.lazyOffset("settings:rss"))
        assertTrue(vm.scrollStore.epoch("settings:rss") > 0)
    }

    @Test
    fun returningFromAiSearchResult_keepsInferenceListScroll() {
        val vm = AppShellNavigationViewModel(SavedStateHandle())
        vm.open(SubPageRoute.InferenceTasks)
        vm.scrollStore.putLazy("settings:inference_tasks", 12, 40)
        vm.openSubPage("ai_search_result")
        vm.returnToSubPage("inference_tasks")
        assertEquals(SubPageRoute.InferenceTasks, vm.subPage.value)
        assertEquals(12, vm.scrollStore.lazyIndex("settings:inference_tasks"))
        assertEquals(40, vm.scrollStore.lazyOffset("settings:inference_tasks"))
        vm.open(null)
        vm.open(SubPageRoute.InferenceTasks)
        assertEquals(0, vm.scrollStore.lazyIndex("settings:inference_tasks"))
    }

    @Test
    fun staleScrollCollector_cannotWriteAfterReset() {
        val vm = AppShellNavigationViewModel(SavedStateHandle())
        vm.open(SubPageRoute.Rss)
        vm.scrollStore.putLazy("settings:rss", 6, 24)
        val staleEpoch = vm.scrollStore.epoch("settings:rss")
        vm.open(null)
        vm.open(SubPageRoute.Rss)
        vm.scrollStore.putLazy("settings:rss", 9, 30, staleEpoch)
        vm.scrollStore.putColumnPx("settings:cloud_llm", 220, staleEpoch)
        assertEquals(0, vm.scrollStore.lazyIndex("settings:rss"))
        assertEquals(0, vm.scrollStore.lazyOffset("settings:rss"))
        assertEquals(0, vm.scrollStore.columnPx("settings:cloud_llm"))
        assertTrue(vm.scrollStore.epoch("settings:rss") > staleEpoch)
    }

    @Test
    fun childPushLiveVerification_resetsCanonicalLazyKey() {
        val vm = AppShellNavigationViewModel(SavedStateHandle())
        val key = AppShellScrollKeys.LIVE_VERIFICATION
        vm.scrollStore.putLazy(key, 6, 24)
        vm.settingsChildStack.push(ChildPaneRoute.LiveVerification)
        assertEquals(0, vm.scrollStore.lazyIndex(key))
        assertEquals(0, vm.scrollStore.lazyOffset(key))
    }

    @Test
    fun childPush_resetsEnteredRouteScroll_popDoesNotResetUnderneath() {
        val vm = AppShellNavigationViewModel(SavedStateHandle())
        vm.settingsChildStack.push(ChildPaneRoute.InferenceTaskDetail("t1"))
        val inferenceKey = "settings_child:inference:t1"
        vm.scrollStore.putColumnPx(inferenceKey, 180)
        vm.settingsChildStack.push(ChildPaneRoute.ArticleFromSettings("https://lightspot.test/a"))
        assertEquals(0, vm.scrollStore.lazyIndex("settings_child:article_pane"))
        assertTrue(vm.scrollStore.epoch("settings_child:article_pane") > 0)
        vm.settingsChildStack.pop()
        assertEquals(180, vm.scrollStore.columnPx(inferenceKey))
    }

    @Test
    fun dropArticleRoute_doesNotResetRemainingChildScroll() {
        val vm = AppShellNavigationViewModel(SavedStateHandle())
        vm.settingsChildStack.push(ChildPaneRoute.InferenceTaskDetail("t1"))
        val inferenceKey = "settings_child:inference:t1"
        vm.scrollStore.putColumnPx(inferenceKey, 90)
        vm.settingsChildStack.push(ChildPaneRoute.ArticleFromSettings("https://gone"))
        vm.selectTab(com.xmankevin.lightspot.data.article.ArticlePresentationTab.SETTINGS)
        vm.dropArticleRoute("https://gone")
        assertEquals(90, vm.scrollStore.columnPx(inferenceKey))
        assertTrue(vm.settingsChildStack.top is ChildPaneRoute.InferenceTaskDetail)
    }

    @Test
    fun savedState_restoresPageFilterPresentedAndExpanded() {
        val handle = SavedStateHandle()
        val first = AppShellNavigationViewModel(handle)
        RotationPageStatePreserver.topicSelectedTopic = "科技"
        RotationPageStatePreserver.topicSelectedTags = setOf("AI", "芯片")
        RotationPageStatePreserver.readLaterSelectedCategory = "工作"
        RotationPageStatePreserver.markPresented(RotationPageStatePreserver.KEY_NOT_INTERESTED)
        RotationPageStatePreserver.stateFor("exec_log:t1_log").expanded = true
        assertTrue(handle.keys().any { it.startsWith(AppShellPageStateStore.KEY_PREFIX) })
        // 模拟杀进程：只带 Bundle 内容构造新 SavedStateHandle，再由新导航所有者 attach
        val restoredHandle = SavedStateHandle(handle.keys().associateWith { handle.get<Any>(it) })
        val restored = AppShellNavigationViewModel(restoredHandle)
        assertEquals("科技", RotationPageStatePreserver.topicSelectedTopic)
        assertEquals(setOf("AI", "芯片"), RotationPageStatePreserver.topicSelectedTags)
        assertEquals("工作", RotationPageStatePreserver.readLaterSelectedCategory)
        assertTrue(RotationPageStatePreserver.isPresented(RotationPageStatePreserver.KEY_NOT_INTERESTED))
        assertTrue(RotationPageStatePreserver.stateFor("exec_log:t1_log").expanded)
        assertEquals("科技", restored.pageStateStore.getString(RotationPageStatePreserver.KEY_TOPIC_CLASSIFICATION, "filter"))
        // 新所有者 attach 后写入只落新 handle
        RotationPageStatePreserver.readLaterSelectedCategory = "生活"
        assertEquals("工作", first.pageStateStore.getString(RotationPageStatePreserver.KEY_READ_LATER, "filter"))
        assertEquals("生活", restored.pageStateStore.getString(RotationPageStatePreserver.KEY_READ_LATER, "filter"))
    }

    @Test
    fun dropArticleRoute_prunedLinkLeavesTabAndSubpage() {
        val vm = AppShellNavigationViewModel(SavedStateHandle())
        vm.selectTab(ArticlePresentationTab.SETTINGS)
        vm.open(SubPageRoute.Rss)
        vm.settingsChildStack.push(
            ChildPaneRoute.InferenceTaskDetail("t1"),
        )
        vm.settingsChildStack.push(
            ChildPaneRoute.ArticleFromSettings("https://gone"),
        )
        vm.dropArticleRoute("https://gone")
        assertEquals(ArticlePresentationTab.SETTINGS, vm.selectedTab.value)
        assertEquals(SubPageRoute.Rss, vm.subPage.value)
        assertTrue(vm.settingsChildStack.top is ChildPaneRoute.InferenceTaskDetail)
    }

    @Test
    fun emptyHandle_defaultsToHomeRoot() {
        val vm = AppShellNavigationViewModel(SavedStateHandle())
        assertEquals(ArticlePresentationTab.HOME, vm.selectedTab.value)
        assertNull(vm.subPage.value)
        assertEquals(
            ChildPaneRoute.None,
            vm.settingsChildStack.top,
        )
        assertEquals(
            ChildPaneRoute.None,
            vm.podcastChildStack.top,
        )
    }

    @Test
    fun formatCliRoute_prefersHomeNewsL2SearchAndHeap() {
        val vm = AppShellNavigationViewModel(SavedStateHandle())
        vm.selectTab(ArticlePresentationTab.HOME)
        vm.open(SubPageRoute.Rss)
        assertEquals(
            "tab=0;sub=ai_search_result",
            vm.formatCliRoute("ai_search_result", searchViewportVisible = false, topicHeapVisible = false),
        )
        assertEquals(
            "tab=0;sub=topic_heap",
            vm.formatCliRoute("topic_heap", searchViewportVisible = false, topicHeapVisible = false),
        )
        assertEquals(
            "tab=0;sub=rss",
            vm.formatCliRoute(null, searchViewportVisible = false, topicHeapVisible = false),
        )
    }

    @Test
    fun dropArticleRoute_removesMatchingSettingsArticleOnly() {
        val vm = AppShellNavigationViewModel(SavedStateHandle())
        vm.settingsChildStack.push(ChildPaneRoute.InferenceTaskDetail("task-1"))
        vm.settingsChildStack.push(ChildPaneRoute.ArticleFromSettings("https://lightspot.test/a"))
        // 只收当前栏目的子栏：停在别的栏目时，设置子栏里的同一篇不动。
        vm.selectTab(com.xmankevin.lightspot.data.article.ArticlePresentationTab.HOME)
        vm.dropArticleRoute("https://lightspot.test/a")
        assertEquals("article:https://lightspot.test/a", vm.settingsChildStack.top.encode())
        vm.selectTab(com.xmankevin.lightspot.data.article.ArticlePresentationTab.SETTINGS)
        vm.dropArticleRoute("https://lightspot.test/a")
        assertEquals("inference:task-1", vm.settingsChildStack.top.encode())
        vm.dropArticleRoute("https://lightspot.test/missing")
        assertEquals("inference:task-1", vm.settingsChildStack.top.encode())
    }

    @Test
    fun articleOwnerMustNotBeImported() {
        val src = com.xmankevin.lightspot.test.guard.SourceGuard.read(
            "ui/shell/AppShellNavigationViewModel.kt",
        )
        assertTrue(!src.hasCode("HomeViewModel"))
        assertTrue(!src.hasCode("ArticleSession"))
        assertTrue(!src.hasCode("AppContainer"))
    }

    @Test
    fun mainActivity_childStacksComeFromNavigationOwner() {
        val main = SourceGuard.read("MainActivity.kt")
        assertTrue(main.hasCode("navVm.settingsChildStack"))
        assertTrue(main.hasCode("navVm.podcastChildStack"))
        assertFalse(main.hasCode("rememberChildPaneStack()"))
        assertTrue(main.hasCode("rememberSettingsSubPageScrollStates(navVm.scrollStore)"))
        assertFalse(main.hasCode("needed = selectedTab"))
        assertTrue(main.hasCode("HomeArticleRestoreBridge.bind"))
    }

    @Test
    fun savedState_restoresHomeNewsL2() {
        val handle = SavedStateHandle()
        val first = AppShellNavigationViewModel(handle)
        first.openHomeNewsL2(HomeNewsL2Route.TopicHeap("heap-1"))
        assertEquals("topic_heap", first.homeNewsL2CliSub())
        val restored = AppShellNavigationViewModel(handle)
        assertEquals(HomeNewsL2Route.TopicHeap("heap-1"), restored.homeNewsL2.value)
        assertEquals("topic_heap", restored.homeNewsL2CliSub())
        restored.closeHomeNewsL2()
        assertEquals(HomeNewsL2Route.None, restored.homeNewsL2.value)
        assertNull(restored.homeNewsL2CliSub())
        restored.openHomeNewsL2(HomeNewsL2Route.AiSearch)
        assertEquals("ai_search_result", restored.homeNewsL2CliSub())
        val restoredSearch = AppShellNavigationViewModel(handle)
        assertEquals(HomeNewsL2Route.AiSearch, restoredSearch.homeNewsL2.value)
    }
}
