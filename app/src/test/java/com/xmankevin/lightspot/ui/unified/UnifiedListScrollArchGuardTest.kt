package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * v14802 统一列表滚动会话守卫：入口存在、Settings 接入、禁滑动保护窗。
 */
class UnifiedListScrollArchGuardTest {

    private fun locate(relative: String): File {
        val candidates = listOf(SourceGuard.repoFile(relative))
        return candidates.firstOrNull { it.isFile } ?: error("找不到 $relative")
    }

    @Test
    fun provideUnifiedListScroll_existsInUnifiedPackage() {
        val f = locate("app/src/main/java/com/xmankevin/lightspot/ui/unified/UnifiedListScroll.kt")
        val text = f.readCode()
        assertTrue(
            "须声明 ProvideUnifiedListScroll(",
            text.hasCode("fun ProvideUnifiedListScroll("),
        )
    }

    @Test
    fun settingsScreen_usesUnifiedListScrollEntry() {
        val text = locate("app/src/main/java/com/xmankevin/lightspot/ui/screens/SettingsScreen.kt").readCode()
        assertTrue(
            "Settings 主列表须经 ProvideUnifiedListScroll",
            text.hasCode("ProvideUnifiedListScroll("),
        )
    }

    @Test
    fun settingsSubpageLazy_usesUnifiedListScrollEntry() {
        val text = locate(
            "app/src/main/java/com/xmankevin/lightspot/ui/unified/SettingsSubpageScaffold.kt",
        ).readCode()
        val lazyBody = text.substringAfter("fun SettingsSubpageLazyScaffold")
            .substringBefore("\nfun ")
        assertTrue(
            "SettingsSubpageLazyScaffold 须经 ProvideUnifiedListScroll",
            lazyBody.hasCode("ProvideUnifiedListScroll("),
        )
    }

    @Test
    fun newsAndPodcastWrappers_delegateToUnifiedEntry() {
        val news = locate(
            "app/src/main/java/com/xmankevin/lightspot/ui/screens/home/NewsFeedListScroll.kt",
        ).readCode()
        val podcast = locate(
            "app/src/main/java/com/xmankevin/lightspot/ui/screens/PodcastListScroll.kt",
        ).readCode()
        assertTrue(news.hasCode("ProvideUnifiedListScroll("))
        assertTrue(podcast.hasCode("ProvideUnifiedListScroll("))
    }

    @Test
    fun unifiedListScroll_forbidsUiPerformanceProtected() {
        val files = listOf(
            "app/src/main/java/com/xmankevin/lightspot/ui/unified/UnifiedListScroll.kt",
            "app/src/main/java/com/xmankevin/lightspot/ui/screens/home/NewsFeedListScroll.kt",
            "app/src/main/java/com/xmankevin/lightspot/ui/screens/PodcastListScroll.kt",
        )
        files.forEach { path ->
            val text = locate(path).readCode()
            assertFalse(
                "$path 禁止 setUiPerformanceProtected",
                text.hasCode("setUiPerformanceProtected"),
            )
        }
    }

    @Test
    fun mainActivity_doesNotKeepDeadToolbarVisibleState() {
        val text = locate("app/src/main/java/com/xmankevin/lightspot/MainActivity.kt").readCode()
        assertFalse(
            "须移除 toolbarVisibleState 死写读",
            text.hasCode("toolbarVisibleState"),
        )
    }

    @Test
    fun unifiedListScroll_hasDebugDiagnosticsTag() {
        val diag = locate(
            "app/src/main/java/com/xmankevin/lightspot/ui/unified/UnifiedListScrollDiagnostics.kt",
        ).readCode()
        assertTrue(diag.hasCode("""TAG = "UnifiedListScrollDiag""""))
        assertTrue(diag.hasCode("UnifiedHostHookStore.debugDiagnostics"))
        assertTrue(
            "统一层调试诊断开关须由宿主按 BuildConfig.DEBUG 装配",
            locate("app/src/main/java/com/xmankevin/lightspot/ui/UnifiedHostHookBinding.kt").readCode()
                .hasCode("UnifiedHostHookStore.debugDiagnostics = BuildConfig.DEBUG"),
        )
        val entry = locate(
            "app/src/main/java/com/xmankevin/lightspot/ui/unified/UnifiedListScroll.kt",
        ).readCode()
        assertTrue(entry.hasCode("UnifiedListScrollDiagnosticsEffect"))
    }
}
