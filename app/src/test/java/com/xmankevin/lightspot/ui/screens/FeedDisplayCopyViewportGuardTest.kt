package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedDisplayCopyViewportGuardTest {

    @Test
    fun homeViewModel_noViewportPreheat() {
        val source = readMain("ui/screens/HomeViewModel.kt")
        assertFalse(source.hasCode("fun updateFeedDisplayCopyViewport("))
        assertFalse(source.hasCode("itemsForFormattedTitleBudget("))
        assertFalse(source.hasCode("mergeLiveFormattedTitles("))
        assertFalse(source.hasCode("feedDisplayCopyViewport"))
    }

    @Test
    fun homeScreen_doesNotReportViewportToDisplayCopy() {
        val source = readMain("ui/screens/HomeScreen.kt")
        assertFalse(source.hasCode("updateFeedDisplayCopyViewport"))
    }

    @Test
    fun feedCard_neverFallsBackToRawOrScrollDegradedPrecomputed() {
        val source = readMain("ui/business/feed/FeedCard.kt")
        val feedCard = source.substringAfter("internal fun FeedCard(")
        assertFalse(feedCard.hasCode("formattedTitle ?: displayTitleBase"))
        assertFalse(feedCard.hasCode("formattedTitle ?: item.title"))
        assertFalse(feedCard.hasCode("titlePrecomputed = formattedTitle != null || scrollDegraded"))
        assertFalse(feedCard.hasCode("if (scrollDegraded) formatPubDateDisplay"))
        assertFalse(feedCard.hasCode("if (scrollDegraded) rawPreview"))
        assertTrue(feedCard.hasCode("titlePrecomputed = true") || feedCard.hasCode("precomputed = true"))
    }

    @Test
    fun homeViewModel_displayCopyMergesAndDoesNotBlockFirstScreenOnTranslations() {
        val source = listOf(
            "ui/screens/HomeViewModel.kt",
            "ui/screens/HomeUiModels.kt",
            "ui/screens/HomeViewModelInitFeed.kt",
            "ui/screens/HomeFeedRefreshApply.kt",
        ).joinToString("\n") { readMain(it) }
        assertTrue(source.hasCode("current.formattedTitles + maps.formattedTitles"))
        assertTrue(source.hasCode("buildInitialDisplayCopyForFeed(deps.coldStart.coldStartFormattedTitles)"))
        assertTrue(source.hasCode("stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), _state.value.displayCopy)"))
        val collect = source.substringAfter(".collect { inputs ->")
            .substringBefore("scheduleFeedDisplayCopyTranslationBackfill(inputs)")
        assertFalse(collect.hasCode("getTranslationsForLinks("))
        assertFalse(collect.hasCode("persistMissingTranslatedTitles("))
        assertTrue(source.hasCode("scheduleFeedDisplayCopyTranslationBackfill(inputs)"))
        assertTrue(source.hasCode("feedItemsForDisplayCopyRefresh("))
        assertTrue(source.hasCode("readDisplayMapsEnsuringSidecar("))
        assertTrue(source.hasCode("readFirstScreenMaps("))
        assertTrue(source.hasCode("extrasOutsideFirstScreen("))
        assertTrue(source.hasCode("heapItemsForDisplayCopy("))
        assertTrue(source.hasCode("fillFromDisk = false"))
        val bootstrap = readMain("core/startup/ColdStartFeedBootstrap.kt")
        assertFalse(bootstrap.hasCode("putIfAbsent(item.link, item.title)"))
        assertFalse(bootstrap.hasCode("?: item.title"))
        assertTrue(bootstrap.hasCode("withHeapSidecarTitles"))
        assertTrue(bootstrap.hasCode("withRetainedExtraTitles"))
        assertTrue(bootstrap.hasCode("withoutRawExtraTitles"))
        val factory = readMain("ui/screens/HomeViewModelFactoryDependencies.kt")
        assertFalse(factory.hasCode("overlayFactoryHeapSidecarTitles"))
        assertFalse(factory.hasCode("fillFromDisk = true"))
        val host = readMain("core/startup/ColdStartFeedHost.kt")
        assertFalse(host.hasCode("overlayHeapSidecarTitles"))
        assertTrue(host.hasCode("overlayHeapIndexTitles"))
        assertTrue(host.hasCode("fillFromDisk = false"))
    }

    @Test
    fun rememberDisplayCopyState_removed() {
        val source = readMain("ui/business/feed/FeedSidecarDisplayCopy.kt")
        assertFalse(source.hasCode("fun rememberDisplayCopyState("))
        val callers = listOf(
            "ui/screens/ReadLaterScreen.kt",
            "ui/screens/TopicClassificationScreen.kt",
            "ui/screens/NotInterestedScreen.kt",
            "ui/screens/AiSearchResultScreen.kt",
            "ui/screens/MyAiProfileScreen.kt",
            "ui/components/UnifiedPanel.kt",
            "ui/business/panel/InfoSelectionPanelContent.kt",
            "ui/business/panel/AiInsightScopePanelContent.kt",
        )
        callers.forEach { rel ->
            val src = readMain(rel)
            assertFalse("$rel 仍调用 rememberDisplayCopyState", src.hasCode("rememberDisplayCopyState"))
        }
    }

    @Test
    fun myAiProfileScreen_passesFormattedTitleFromSidecar() {
        val source = readMain("ui/screens/MyAiProfileScreen.kt")
        assertTrue(source.hasCode("rememberFeedSidecarDisplayCopy(feedItemsForCopy)"))
        assertTrue(source.hasCode("formattedTitle = resolveReadingFactFormattedTitle("))
        assertTrue(source.hasCode("sidecarTitle = displayCopy.rememberForLink(entry.feedItem.link).formattedTitle"))
        val feedRow = source.let { KotlinAst.functionTail(it, "MyAiProfileReadingFeedRow") }
        assertTrue(feedRow.hasCode("formattedTitle: String,"))
        assertTrue(feedRow.hasCode("formattedTitle = formattedTitle,"))
    }

    @Test
    fun feedCardCallSites_mustPassFormattedTitle() {
        val missing = mutableListOf<String>()
        var callCount = 0
        for (file in listMainKtFiles()) {
            val text = file.readCode()
            var searchFrom = 0
            while (true) {
                val feedIdx = text.indexOf("FeedCard(", searchFrom)
                val swipeIdx = text.indexOf("SwipeActionCard(", searchFrom)
                val next = when {
                    feedIdx < 0 && swipeIdx < 0 -> -1
                    feedIdx < 0 -> swipeIdx
                    swipeIdx < 0 -> feedIdx
                    else -> minOf(feedIdx, swipeIdx)
                }
                if (next < 0) break
                val name = if (next == swipeIdx) "SwipeActionCard" else "FeedCard"
                val lineStart = text.lastIndexOf('\n', next).let { if (it < 0) 0 else it + 1 }
                val linePrefix = text.substring(lineStart, next)
                // 跳过函数定义：`fun FeedCard(` / `fun SwipeActionCard(`
                if (Regex("""\bfun\s+$name\s*$""").containsMatchIn(linePrefix.trimEnd()) ||
                    Regex("""\bfun\s+$name\(""").containsMatchIn(text.substring(lineStart, next + name.length + 1))
                ) {
                    searchFrom = next + name.length
                    continue
                }
                val openParen = next + name.length
                require(text.getOrNull(openParen) == '(') { "${file.name}:$name 解析失败" }
                val closeParen = matchingCloseParen(text, openParen)
                val block = text.substring(next, closeParen + 1)
                callCount++
                if (!block.hasCode("formattedTitle =") && !block.hasCode("formattedTitle=")) {
                    val lineNo = text.take(next).count { it == '\n' } + 1
                    missing += "${relPath(file)}:$lineNo $name("
                }
                searchFrom = closeParen + 1
            }
        }
        assertTrue("未找到任何 FeedCard/SwipeActionCard 调用点", callCount > 0)
        assertTrue(
            "以下调用未传 formattedTitle=（DCS 后会空标题）:\n" + missing.joinToString("\n"),
            missing.isEmpty(),
        )
        // 与全库扫描基线对齐，防止漏扫整目录却误以为通过
        assertTrue("调用点偏少（当前 $callCount），请确认扫描范围", callCount >= 10)
    }

    private fun matchingCloseParen(text: String, openIndex: Int): Int {
        var depth = 0
        var i = openIndex
        while (i < text.length) {
            when (text[i]) {
                '(' -> depth++
                ')' -> {
                    depth--
                    if (depth == 0) return i
                }
                '"', '\'' -> {
                    val quote = text[i]
                    i++
                    while (i < text.length && text[i] != quote) {
                        if (text[i] == '\\') i++
                        i++
                    }
                }
            }
            i++
        }
        error("未找到匹配右括号，openIndex=$openIndex")
    }

    private fun listMainKtFiles(): List<File> {
        val cwd = SourceGuard.repoFile("app")
        val roots = listOf(
            File(cwd, "src/main/java/com/xmankevin/lightspot"),
            File(cwd, "app/src/main/java/com/xmankevin/lightspot"),
        )
        val root = roots.firstOrNull { it.isDirectory }
            ?: error("找不到 main/java 源码根目录")
        return root.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
    }

    private fun relPath(file: File): String {
        val marker = "/com/xmankevin/lightspot/"
        val path = file.absolutePath.replace('\\', '/')
        val idx = path.indexOf(marker)
        return if (idx >= 0) path.substring(idx + marker.length) else file.name
    }

    private fun readMain(relative: String): String = SourceGuard.readFamily(relative)

}
