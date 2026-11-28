package com.xmankevin.lightspot.ui

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 防回归（问题2「文章盖在 AI 搜索之上时返回顺序反转」）：
 *
 * 根因：AdaptiveScaffold 对 pager 内容延迟子组合（SubcomposeLayout），使 pager 内注册的 BackHandler
 * 在「声明位置更靠后但非子组合」的顶层文章覆盖层处理器之后才进入 OnBackPressedDispatcher，优先级反而偏高；
 * 当文章盖在 AI 搜索之上时若 AI 搜索仍消费返回键，就会先收起 AI 搜索而非先关文章。
 *
 * 约定：可被更上层叠层覆盖的层级返回处理器统一改用 [com.xmankevin.lightspot.ui.unified.LayeredBackHandler]，
 * 由调用方传入 `coveredByUpperLayer`（上层是否在场）。本测试锁住：
 * 1) LayeredBackHandler 被覆盖时不消费返回；
 * 2) AiSearchResultScreen 经 UnifiedPageBackHandler（跟手返回）在被覆盖时让位，且不再保留无条件 BackHandler；
 * 3) 首页横/竖屏、设置横/竖屏四处 AI 搜索叠层均按「文章/子栈路由在上」传入 coveredByUpperLayer。
 */
class AiSearchBackHandlerYieldGuardTest {

    @Test
    fun layeredBackHandler_yieldsWhenCoveredByUpperLayer() {
        val source = readProjectFile("src/main/java/com/xmankevin/lightspot/ui/unified/UnifiedBackHandler.kt")
        val fn = source.substringAfter("fun LayeredBackHandler")
        assertTrue(
            "LayeredBackHandler 须在被上层覆盖时让位：enabled = enabled && !coveredByUpperLayer",
            fn.hasCode("enabled = enabled && !coveredByUpperLayer"),
        )
    }

    @Test
    fun aiSearchResultScreen_usesLayeredBackHandler_notUnconditionalBackHandler() {
        val source = readProjectFile("src/main/java/com/xmankevin/lightspot/ui/screens/AiSearchResultScreen.kt")
        assertTrue(
            "AiSearchResultScreen 整页返回须经跟手返回 UnifiedPageBackHandler，并在被上层覆盖时让位",
            source.hasCode("UnifiedPageBackHandler(enabled = !coveredByUpperLayer, onBack = onBack)"),
        )
        assertFalse(
            "不得保留无条件 BackHandler(onBack = onBack)，否则文章在上时仍会抢先收起 AI 搜索（问题2）",
            source.hasCode("BackHandler(onBack = onBack)"),
        )
    }

    @Test
    fun homeLandscapeAiSearch_yieldsWhenArticleOnTop() {
        assertTrue(
            "首页横屏（navRail）AI 搜索叠层须在文章在场时让位：selectedArticle != null，实际：${aiSearchCoveredExpr()}",
            aiSearchCoveredExpr().contains("selectedArticle != null"),
        )
    }

    @Test
    fun homePortraitAiSearch_yieldsWhenArticleOverlayShown() {
        assertTrue(
            "首页竖屏 AI 搜索叠层须在文章覆盖层显示时让位：showArticleOverlay，实际：${aiSearchCoveredExpr()}",
            aiSearchCoveredExpr().contains("showArticleOverlay"),
        )
    }

    /**
     * aiSearchContent 已改为 movableContentOf 跨横竖屏保留实例，横竖屏不再各有一处调用，
     * 而是同一处按 useNavRail 分支。故契约改为锁这一行三元表达式同时覆盖两侧条件。
     */
    private fun aiSearchCoveredExpr(): String =
        homeNewsL2Source().lineSequence()
            .map { it.trim() }
            .firstOrNull { it.startsWith("coveredByUpperLayer = if (useNavRail)") }
            ?: error("未找到 AiSearchResultScreen 的 coveredByUpperLayer 赋值")

    @Test
    fun settingsLandscapeAiSearch_yieldsWhenChildStackRouteOnTop() {
        // 设置 L2 内容已抽到 ui/adaptive/SettingsL2Content.kt
        val source = settingsL2Source()
        val block = aiSearchLayerBlock(source)
        assertTrue(
            "设置横屏推理→AI 搜索叠层须在子栈路由（文章/播客）在上时让位：" +
                "coveredByUpperLayer = settingsChildStack.overlayRouteOrNull() != null",
            block.hasCode("coveredByUpperLayer = settingsChildStack.overlayRouteOrNull() != null"),
        )
        assertTrue(
            "AI 搜索长出层的跟手返回同样在子栈路由在上时让位",
            block.hasCode("backEnabled = inSearchResult && settingsChildStack.overlayRouteOrNull() == null"),
        )
    }

    @Test
    fun settingsPortraitAiSearch_yieldsWhenChildStackRouteOnTop() {
        val source = settingsL2Source()
        val block = aiSearchLayerBlock(source)
        assertTrue(
            "设置竖屏 AI 搜索结果页须在子栈路由在上时让位：" +
                "coveredByUpperLayer = settingsChildStack.overlayRouteOrNull() != null",
            block.hasCode("coveredByUpperLayer = settingsChildStack.overlayRouteOrNull() != null"),
        )
    }

    @Test
    fun homeScreen_exitSearch_usesLayeredBackHandler_yieldWhenCovered() {
        val home = readProjectFile("src/main/java/com/xmankevin/lightspot/ui/screens/HomeScreen.kt")
        val searchBack = readProjectFile("src/main/java/com/xmankevin/lightspot/ui/screens/home/HomeSearchBack.kt")
        assertTrue(
            "首页「退出搜索」须经 HomeSearchBackHandler 让位：isSearchMode + searchCoveredByUpperLayer",
            home.hasCode("if (searchState.isSearchMode)") &&
                home.hasCode("HomeSearchBackHandler(") &&
                home.hasCode("coveredByUpperLayer = searchCoveredByUpperLayer"),
        )
        assertTrue(
            "搜索返回须经 LayeredBackHandler 让位",
            searchBack.hasCode("LayeredBackHandler(") &&
                searchBack.hasCode("coveredByUpperLayer = coveredByUpperLayer"),
        )
        assertTrue(
            "收起键盘当帧须让位 IME，不得 clearSearch",
            searchBack.hasCode("if (imeBack.consume)") &&
                searchBack.hasCode("onExitSearch()"),
        )
        assertFalse(
            "不得保留旧的无让位 BackHandler(enabled = searchState.isSearchMode && ...)，否则文章覆盖时仍会抢先退出搜索（问题2）",
            home.hasCode("BackHandler(enabled = searchState.isSearchMode &&"),
        )
    }

    /**
     * homeContent 已改为 movableContentOf 跨横竖屏保留实例，HomeScreen 只剩唯一调用点。
     * 契约相应改为：调用点唯一，且该处必须传 searchCoveredByUpperLayer。
     * 若日后有人新增第二处 HomeScreen 调用，本测试会失败，提醒同步补传该参数。
     */
    @Test
    fun homeScreenCallSites_passSearchCoveredByArticleOverlay() {
        val source = pagerSource()
        val callSites = Regex("""HomeScreen\(""").findAll(source).count()
        assertEquals(
            "HomeScreen 应只有 movableContent 内唯一调用点；新增调用点须同步传 searchCoveredByUpperLayer",
            1,
            callSites,
        )
        assertTrue(
            "唯一的 HomeScreen 调用须传 searchCoveredByUpperLayer，否则文章覆盖时仍会抢先退出搜索（问题2）",
            source.hasCode("searchCoveredByUpperLayer = showArticleOverlayRef"),
        )
    }

    private fun homeNewsL2Source(): String =
        readProjectFile("src/main/java/com/xmankevin/lightspot/ui/HomeNewsL2Overlay.kt")

    private fun pagerSource(): String =
        readProjectFile("src/main/java/com/xmankevin/lightspot/ui/LightSpotHomeTabPagerLayers.kt")

    private fun settingsL2Source(): String =
        readProjectFile("src/main/java/com/xmankevin/lightspot/ui/adaptive/SettingsL2Content.kt")

    /** 推理任务分支里搜索结果长出层：从 `visible = inSearchResult` 到 `AiSearchResultScreen(` 调用结束。 */
    private fun aiSearchLayerBlock(source: String): String {
        val start = source.indexOf("visible = inSearchResult")
        check(start >= 0) { "SettingsL2Content 未找到 AI 搜索长出层（visible = inSearchResult）" }
        val screen = source.indexOf("AiSearchResultScreen(", start)
        check(screen >= 0) { "AI 搜索长出层内未找到 AiSearchResultScreen(" }
        val end = source.indexOf("listState = scroll.aiSearchResult", screen)
        check(end >= 0) { "AiSearchResultScreen 调用未以 listState = scroll.aiSearchResult 结束" }
        return source.substring(start, end)
    }

    private fun readProjectFile(relative: String): String {
        val rel = relative
            .removePrefix("app/src/main/java/com/xmankevin/lightspot/")
            .removePrefix("src/main/java/com/xmankevin/lightspot/")
        return SourceGuard.readFamily(rel)
    }
}
