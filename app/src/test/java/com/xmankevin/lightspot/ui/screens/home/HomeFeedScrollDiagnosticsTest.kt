package com.xmankevin.lightspot.ui.screens.home

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeFeedScrollDiagnosticsTest {

    @Test
    fun extractFeedLinkFromLazyKey_parsesDateGroupedKey() {
        val link = "https://www.ithome.com/0/972/460.htm"
        val key = "feed_今天_$link"
        assertEquals(link, HomeFeedScrollDiagnostics.extractFeedLinkFromLazyKey(key))
    }

    @Test
    fun extractFeedLinkFromLazyKey_nonFeed_returnsNull() {
        assertNull(HomeFeedScrollDiagnostics.extractFeedLinkFromLazyKey("summary_section"))
        assertNull(HomeFeedScrollDiagnostics.extractFeedLinkFromLazyKey("header_今天"))
    }

    @Test
    fun jankCallback_onlyLogsWhileListScrolling() {
        val cwd = SourceGuard.repoFile("app")
        val candidates = listOf(
            java.io.File(cwd, "src/main/java/com/xmankevin/lightspot/ui/screens/home/HomeFeedScrollDiagnostics.kt"),
            java.io.File(cwd, "app/src/main/java/com/xmankevin/lightspot/ui/screens/home/HomeFeedScrollDiagnostics.kt"),
        )
        val source = candidates.first { it.isFile }.readCode()
        assertTrue(source.hasCode("listState.isScrollInProgress"))
        assertTrue(source.hasCode("Lifecycle.Event.ON_PAUSE"))
        assertTrue(source.hasCode("active: Boolean"))
        assertTrue(source.hasCode("!HomeFeedScrollDiagnostics.enabled || !active"))
        assertTrue(source.hasCode("DisposableEffect(listState, lifecycleOwner, scrolling)"))
        assertTrue(source.hasCode("if (!scrolling) return@DisposableEffect onDispose { }"))
        assertFalse("idle Home 不得每 vsync 挂 Choreographer", source.hasCode("ON_RESUME -> start()"))
        assertFalse(
            "jank 回调禁止 formatVisibleItems：拼接可见 key 会把诊断本身打进掉帧",
            source.let { KotlinAst.functionTail(it, "doFrame") }
                .hasCode("formatVisibleItems"),
        )
        val scrollCollect = source.substringAfter("LaunchedEffect(listState)").substringBefore("val lifecycleOwner")
        assertFalse(
            "scroll 诊断 snapshotFlow 禁止观察 layoutInfo，否则每帧布局都触发 collect",
            scrollCollect.hasCode("listState.layoutInfo,"),
        )
        assertTrue(scrollCollect.hasCode("listState.isScrollInProgress"))
    }

    @Test
    fun homeScreen_disablesDiagnosticsWhileArticleOpenOrClosing() {
        val cwd = SourceGuard.repoFile("app")
        val candidates = listOf(
            java.io.File(cwd, "src/main/java/com/xmankevin/lightspot/ui/screens/HomeScreen.kt"),
            java.io.File(cwd, "app/src/main/java/com/xmankevin/lightspot/ui/screens/HomeScreen.kt"),
        )
        val source = candidates.first { it.isFile }.readCode()
        val effect = source.substringAfter("HomeFeedScrollDiagnosticsEffect(")
            .substringBefore("HomeFeedLazySection(")
        assertTrue(effect.hasCode("active = articleMeta.selectedArticle == null"))
        assertTrue(effect.hasCode("!articleMeta.isArticleClosing"))
        assertTrue(effect.hasCode("!LocalListUnderOverlayActive.current"))
    }
}
