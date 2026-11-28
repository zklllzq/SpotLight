package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.test.guard.hasText
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** 文章页回顶：380ms scroll；顶栏标题立即隐藏；animateItem 抑制单独延长。 */
class ArticleBackToTopMotionSuppressTest {

    @Test
    fun articleScreen_backToTop_hidesTopBarTitleImmediatelyAndKeepsMotionSuppress() {
        val source = readProjectFile("src/main/java/com/xmankevin/lightspot/ui/screens/ArticleScreen.kt")
        assertTrue(source.hasCode("postScrollMotionSuppressMs = 0L"))
        assertTrue(source.hasCode("showTitleInBar = false"))
        assertTrue(source.hasCode("resolveArticleTopBarTitleVisible"))
        assertTrue(source.hasCode("backToTopMotionSuppress"))
        assertTrue(source.hasCode("articleBackToTopBusy"))
        assertTrue(
            source.hasCode("ProvideUnifiedListScroll(listState = nativeListState, surface = \"article\")"),
        )
        val listScroll = readProjectFile("src/main/java/com/xmankevin/lightspot/ui/unified/UnifiedListScroll.kt")
        assertTrue(
            "文章页经 ProvideUnifiedListScroll 仍须建立 ProvideFastScrolling，禁止拆掉快滑会话",
            listScroll.hasCode("ProvideFastScrolling(listState = listState)"),
        )
    }

    @Test
    fun unifiedBackToTopScroll_usesAnimateScrollByWith380msTween() {
        val source = readProjectFile("src/main/java/com/xmankevin/lightspot/ui/unified/UnifiedBackToTopScroll.kt")
        assertTrue(source.hasText("mode=oneShot380"))
        assertTrue(source.hasCode("BackToTopScrollDurationMs = 380"))
        assertTrue(source.hasCode("estimateLazyListScrollDistanceToTopPx"))
    }

    private fun readProjectFile(relative: String): String {
        val rel = relative
            .removePrefix("app/src/main/java/com/xmankevin/lightspot/")
            .removePrefix("src/main/java/com/xmankevin/lightspot/")
        return SourceGuard.read(rel)
    }
}
