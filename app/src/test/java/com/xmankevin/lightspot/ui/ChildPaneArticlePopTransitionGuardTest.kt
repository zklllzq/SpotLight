package com.xmankevin.lightspot.ui

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 防回归：大屏父子级子栈（资讯 / 推理详情）的进出场动画契约（当前架构）。
 *
 * 现行方案：横屏 [LandscapeChildPaneStackAnimatedOverlay] 由外层 `FluxGrowPage(pad = true)` 承担进出场
 * （从被点的那一块长出、收回那一块，右栏靠分割线一侧直角），不再横向 slide；
 * 内层 [ChildPaneStackOverlay] 设 `externalHorizontalTransition = true`，并用 `renderExternalOutgoing`
 * 在 Pop 当帧续渲染 `lastNonNullHorizontalRoute`，避免「返回先闪一下」。
 *
 * 竖屏子栈可见性由 `settingsPortraitChildOverlayActive` / `podcastPortraitChildOverlayActive`（均 `!useNavigationRail`）门控，
 * 横屏由 `settingsLandscapeChildOverlayActive`（`useNavigationRail`）走分栏内 overlay，二者互斥。
 */
class ChildPaneArticlePopTransitionGuardTest {

    @Test
    fun landscapeChildOverlay_outerGrowPageOwnsEnterExit() {
        val source = childPaneStackOverlaySource()
        val landscapeBlock = source.let { KotlinAst.functionTail(it, "LandscapeChildPaneStackAnimatedOverlay") }
        assertTrue(
            "横屏子栈外层须用 FluxGrowPage(pad = true) 从入口长出、收回入口",
            landscapeBlock.hasCode("FluxGrowPage(") && landscapeBlock.hasCode("pad = true"),
        )
        assertFalse(
            "横屏子栈外层不得再横向 slide（会盖掉长出 / 收回，返回落不回卡片）",
            landscapeBlock.hasCode("detailPopExit()") || landscapeBlock.hasCode("detailEnter()"),
        )
        assertTrue(
            "外层承担进出场后，内层 ChildPaneStackOverlay 须设 externalHorizontalTransition = true（不再内层 Push/Pop）",
            landscapeBlock.hasCode("externalHorizontalTransition = true"),
        )
        assertTrue(
            "内层须用 renderExternalOutgoing 在外层 slide 期间续渲染 outgoing 路由，避免 Pop 当帧漏判先闪一下",
            source.hasCode("val renderExternalOutgoing = externalHorizontalTransition && lastNonNullHorizontalRoute != null"),
        )
        val settingsL2 = readProjectFile("src/main/java/com/xmankevin/lightspot/ui/adaptive/SettingsL2Content.kt")
        assertTrue(
            "设置推理→AI 搜索应叠层保留列表（列表盖住态），搜索结果从按钮长出（设置 L2 内容已抽到 SettingsL2Content.kt）",
            settingsL2.hasCode("fluxCovered(covered = inSearchResult") &&
                settingsL2.hasCode("FluxGrowPage(") &&
                settingsL2.hasCode("visible = inSearchResult"),
        )
    }

    private fun lightSpotHomeTabPagerLayersSource(): String {
        // 横屏设置右栏内容在 LightSpotHomeTabSettingsDetail.kt；接在后面，栏目层里的调用点仍在前。
        return readProjectFile("src/main/java/com/xmankevin/lightspot/ui/LightSpotHomeTabPagerLayers.kt") + "\n" +
            readProjectFile("src/main/java/com/xmankevin/lightspot/ui/LightSpotHomeTabSettingsDetail.kt")
    }

    /**
     * 防回归（问题 4/5/6）：横屏分栏内的 5 个 overlay 的 `visible` 不得用 `selectedTab` 门控。
     *
     * 根因：横屏下未选中的 TAB Box 已由父级 `alpha=0` 隐藏并 `pointerInput` 吞触摸；若 overlay 的
     * `visible` 再含 `selectedTab == X`，切走→`visible=false`（退场）、切回→`visible=true`（进场），
     * 产生不应有的横向/竖向滑动动画。去门控后 overlay 在切 TAB 期间保持 `visible=true`，仅靠 alpha 显隐。
     *
     * 隐藏 TAB 期间内部 BackHandler 的抢键问题改由 `backHandlingEnabled` 参数（传 `selectedTab == X`）隔离，
     * 与可见性解耦，故本契约只锁 `visible` 不含 `selectedTab`。
     */
    @Test
    fun landscapeOverlays_visibleNotGatedBySelectedTab() {
        val source = lightSpotHomeTabPagerLayersSource()

        // 1) 播客 TAB 子级栈（问题5：资讯从右往左）
        val podcastChildVisible = source
            .substringBefore("label = \"podcastLandscapeChildOverlay\"")
            .substringAfterLast("LandscapeChildPaneStackAnimatedOverlay(")
            .substringAfter("visible =")
            .substringBefore("stack =")
        assertFalse(
            "播客 TAB 子级栈 overlay 的 visible 不得含 selectedTab（切 TAB 往返误放进场动画，问题5）",
            podcastChildVisible.hasCode("selectedTab"),
        )

        // 2) 设置 TAB 子级栈（问题6：推理执行情况 / 各列表打开的资讯等）
        val settingsChildVisible = source
            .substringBefore("label = \"settingsLandscapeChildOverlay\"")
            .substringAfterLast("LandscapeChildPaneStackAnimatedOverlay(")
            .substringAfter("visible =")
            .substringBefore("stack =")
        assertFalse(
            "设置 TAB 子级栈 overlay 的 visible 不得含 selectedTab（问题6）",
            settingsChildVisible.hasCode("selectedTab"),
        )

        // 3) 播客 TAB 播客全屏层（问题4：从下往上）
        val podcastTabFullScreenVisible = source
            .substringAfter("label = \"podcastLandscapeChildOverlay\"")
            .substringAfter("PodcastFullScreenSlideLayer(")
            .substringAfter("visible =")
            .substringBefore("entry =")
        assertFalse(
            "播客 TAB 播客全屏层 visible 不得含 selectedTab（问题4）",
            podcastTabFullScreenVisible.hasCode("selectedTab"),
        )

        // 4) 设置 TAB 播客全屏层（问题4 设置侧）
        val settingsTabFullScreenVisible = source
            .substringAfter("LandscapeSettingsDetailContent(")
            .substringAfter("PodcastFullScreenSlideLayer(")
            .substringAfter("visible =")
            .substringBefore("entry =")
        assertFalse(
            "设置 TAB 播客全屏层 visible 不得含 selectedTab（问题4 设置侧）",
            settingsTabFullScreenVisible.hasCode("selectedTab"),
        )

        // 5) 资讯 TAB 播客全屏层（文件中第一个 PodcastFullScreenSlideLayer 调用）。
        // 旧实现 `visible = panePodcastExpanded`，其定义含 `selectedTab == 0`，文本上不出现 selectedTab，
        // 故改为正向契约：必须改用不含 TAB 的 `expandedPodcastSourceTab == 0`，且不得再用 `panePodcastExpanded`。
        val homeTabFullScreenVisible = source
            .substringAfter("PodcastFullScreenSlideLayer(")
            .substringAfter("visible =")
            .substringBefore("entry =")
        assertFalse(
            "资讯 TAB 播客全屏层 visible 不得用 panePodcastExpanded（其含 selectedTab==0，切 TAB 往返误放进场动画，问题4 资讯侧）",
            homeTabFullScreenVisible.hasCode("panePodcastExpanded"),
        )
        assertFalse(
            "资讯 TAB 播客全屏层 visible 不得含 selectedTab（问题4 资讯侧）",
            homeTabFullScreenVisible.hasCode("selectedTab"),
        )
        assertTrue(
            "资讯 TAB 播客全屏层 visible 须改用不含 TAB 的 expandedPodcastSourceTab == 0",
            homeTabFullScreenVisible.hasCode("expandedPodcastSourceTab == 0"),
        )
    }

    @Test
    fun hiddenTab_providesLocalPaneActiveFromSelectedTab() {
        val source = lightSpotHomeTabPagerLayersSource()
        assertTrue(
            "资讯 TAB 须 provides LocalPaneActive=(selectedTab==0)，alpha=0 时卸 HDR SurfaceView",
            source.hasCode("LocalPaneActive provides (selectedTab == 0)"),
        )
        assertTrue(
            "播客 TAB 须 provides LocalPaneActive=(selectedTab==1)",
            source.hasCode("LocalPaneActive provides (selectedTab == 1)"),
        )
        assertTrue(
            "设置 TAB 须 provides LocalPaneActive=(selectedTab==2)",
            source.hasCode("LocalPaneActive provides (selectedTab == 2)"),
        )
    }

    @Test
    fun portraitChildOverlay_gatedByPortraitActiveFlag_notLandscape() {
        // 竖屏子栈可见性须 !useNavigationRail 才成立；横屏走分栏内 LandscapeChildPaneStackAnimatedOverlay，
        // 避免在 MainActivity 顶层挂全屏子栈盖住左右分栏。
        val vis = readProjectFile("src/main/java/com/xmankevin/lightspot/ui/adaptive/PortraitOverlayVisibility.kt")
        val portraitFlag = vis.substringAfter("val settingsPortraitChildOverlayActive =")
            .substringBefore("val podcastPortraitChildOverlayActive")
        assertTrue(
            "settingsPortraitChildOverlayActive 须以 !useNavigationRail 门控（横屏不挂竖屏全屏子栈）",
            portraitFlag.hasCode("!useNavigationRail"),
        )
        val landscapeFlag = vis.substringAfter("val settingsLandscapeChildOverlayActive =")
            .substringBefore("val settingsChildOverlayActive")
        assertTrue(
            "settingsLandscapeChildOverlayActive 须以 useNavigationRail 门控",
            landscapeFlag.hasCode("useNavigationRail"),
        )
        assertTrue(
            "MainActivity 竖屏设置子栈 overlay 须由 settingsPortraitChildOverlayActive 驱动 visible",
            mainActivitySource().hasCode("visible = settingsPortraitChildOverlayActive"),
        )
    }

    @Test
    fun mainActivity_settingsPortraitChild_usesExternalSlide() {
        val source = mainActivitySource()
        val host = source.substringBefore("visible = settingsPortraitChildOverlayActive").takeLast(160)
        val block = source.substringAfter("visible = settingsPortraitChildOverlayActive")
            .substringBefore("visible = podcastPortraitChildOverlayActive")
        assertTrue(
            "竖屏设置子栈进出场由外层 FluxGrowPage 承担（长出 / 收回播完才卸）",
            host.hasCode("FluxGrowPage("),
        )
        assertTrue("竖屏设置子栈须接跟手返回", block.hasCode("onBack = {"))
        assertTrue(
            "外层承担 slide 后内层须 externalHorizontalTransition = true，避免双重 slide 或 Pop 内容瞬间清空",
            block.hasCode("externalHorizontalTransition = true"),
        )
    }

    @Test
    fun popWithSideEffects_singleArticle_popsThenClosesArticle() {
        val helpers = readProjectFile("src/main/java/com/xmankevin/lightspot/ui/adaptive/ChildPaneStackHelpers.kt")
        val fn = helpers.let { KotlinAst.functionTail(it, "popWithSideEffects") }
        // 当前架构：先 pop() 再按 poppedRoute 处理副作用。
        val popIndex = fn.indexOf("pop()")
        val whenIndex = fn.indexOf("when (poppedRoute)")
        assertTrue("popWithSideEffects 须先 pop() 再分发副作用", popIndex in 0 until whenIndex)
        assertTrue(
            "弹出唯一文章后须释放 ViewModel 文章态（只关本栏打开的那篇，不误关别的栏目正开着的文章）",
            fn.hasCode("val stillHasArticle = stack.any { it is ChildPaneRoute.ArticleFromSettings }") &&
                fn.hasCode("articleSession.closeArticleIfOwnedBy(articlePresentationTab)") &&
                helpers.hasCode("if (presentation == tab) closeArticle()"),
        )
    }

    @Test
    fun childPaneOverlay_externalTransition_rendersOutgoingRoute() {
        val source = childPaneStackOverlaySource()
        assertTrue(
            "外层 slide 期间须以 renderExternalOutgoing 续渲染 lastNonNullHorizontalRoute",
            source.hasCode("val renderExternalOutgoing = externalHorizontalTransition && lastNonNullHorizontalRoute != null"),
        )
        assertTrue(
            "externalHorizontalTransition 分支须直接渲染 HorizontalOverlayRouteContent（不再内层 AnimatedContent Push/Pop）",
            source.hasCode("if (externalHorizontalTransition) {") &&
                source.hasCode("HorizontalOverlayRouteContent("),
        )
        assertFalse(
            "资讯关闭勿用 AnimatedContent(article→null)，会向中间收拢",
            source.hasCode("articleClosingPopAnim"),
        )
    }

    @Test
    fun popWithSideEffects_restoresUnderlyingArticleWhenStillPresent() {
        val helpers = readProjectFile("src/main/java/com/xmankevin/lightspot/ui/adaptive/ChildPaneStackHelpers.kt")
        val fn = helpers.let { KotlinAst.functionTail(it, "popWithSideEffects") }
        assertTrue(
            "栈中仍有文章时须 openArticleByLink 恢复栈顶文章，避免 ViewModel 与栈不同步",
            fn.hasCode("openArticleByLink"),
        )
        assertTrue(
            "回退后栈顶为文章须恢复其状态",
            fn.hasCode("newTop is ChildPaneRoute.ArticleFromSettings"),
        )
    }

    @Test
    fun homeLandscapeAiSearch_growsBackToTheEntry() {
        val source = lightSpotHomeTabPagerLayersSource()
        assertTrue(
            "资讯 Tab 横屏查看更多 / AI 搜索结果须与设置子页同一个长出层，从入口收回",
            source.hasCode("FluxGrowPage(") && source.hasCode("visible = homeNewsL2Visible"),
        )
        assertFalse(
            "查看更多不得再走 detailPopExit 淡出",
            source.hasCode("detailPopExit()"),
        )
        assertFalse(
            "AI 全量结果不得再用 AdaptivePaneAnimatedContent(aiSearchFullPageVisible)",
            source.hasCode("targetState = aiSearchFullPageVisible"),
        )
        assertFalse(
            "资讯右栏须与播客 / 设置一样裁在子栏内，进出场不得盖到父栏上",
            source.hasCode("clipHorizontal = false"),
        )
    }

    @Test
    fun mainActivity_portraitAiSearchOpenArticle_setsReturnToAiSearchResult() {
        val source = portraitHostSource()
        val onOpenBlock = source.substringAfter("onAiSearchOpenArticle = { item")
        assertTrue(
            "AI 搜索结果页打开文章须设 returnToSubPage = \"ai_search_result\"，否则关闭文章会回到推理任务列表（竖屏问题2）",
            onOpenBlock.hasCode("setReturnToSubPage(\"ai_search_result\")"),
        )
    }

    @Test
    fun mainActivity_inferenceToAiSearchNav_doesNotPresetReturnToInference() {
        val source = portraitHostSource()
        val navBlock = source.substringAfter("onNavigateToAiSearchResult = { links ->")
            .substringBefore("onNavigateToAiInsightScope")
        assertFalse(
            "导航 inference→ai_search 不得预设 returnToSubPage=\"inference_tasks\"（返回目标改由打开文章处按当前子页设定）",
            navBlock.hasCode("setReturnToSubPage(\"inference_tasks\")") ||
                navBlock.hasCode("returnToSubPage = \"inference_tasks\""),
        )
    }

    private fun portraitHostSource(): String {
        return readProjectFile("src/main/java/com/xmankevin/lightspot/ui/adaptive/PortraitSettingsL2Host.kt")
    }

    private fun childPaneStackOverlaySource(): String {
        return readProjectFile("src/main/java/com/xmankevin/lightspot/ui/adaptive/ChildPaneStackOverlay.kt")
    }

    private fun mainActivitySource(): String {
        return readProjectFile("src/main/java/com/xmankevin/lightspot/MainActivity.kt")
    }

    private fun readProjectFile(relative: String): String {
        val rel = relative
            .removePrefix("app/src/main/java/com/xmankevin/lightspot/")
            .removePrefix("src/main/java/com/xmankevin/lightspot/")
        return SourceGuard.readFamily(rel)
    }
}
