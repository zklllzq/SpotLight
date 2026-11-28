package com.xmankevin.lightspot.data.article.autocache

import com.xmankevin.lightspot.test.guard.hasText
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v14810 bug6：自动缓存调度链——force 调度绕过 90s 节流；
 * 已缓存全文的文章仍离线预取媒体，但热/低内存/端侧推理活跃时跳过（用户决策）。
 */
class ArticleAutoCacheForceScheduleTest {

    @Test
    fun `force schedule bypasses min interval`() {
        assertEquals(
            0L,
            ArticleContentAutoCache.nextScheduleDelayMs(
                nowMs = 10_000L,
                lastRunStartedAtMs = 9_500L,
                minIntervalMs = 90_000L,
                force = true,
            ),
        )
    }

    @Test
    fun `non force schedule keeps throttle`() {
        assertEquals(
            89_500L,
            ArticleContentAutoCache.nextScheduleDelayMs(
                nowMs = 10_000L,
                lastRunStartedAtMs = 9_500L,
                minIntervalMs = 90_000L,
                force = false,
            ),
        )
    }

    @Test
    fun `media prefetch for cached article skipped under pressure`() {
        assertFalse(
            ArticleContentAutoCache.shouldPrefetchMediaForCachedArticle(
                thermalThrottled = true, lowMemory = false, onDeviceWorkActive = false,
            ),
        )
        assertFalse(
            ArticleContentAutoCache.shouldPrefetchMediaForCachedArticle(
                thermalThrottled = false, lowMemory = true, onDeviceWorkActive = false,
            ),
        )
        assertFalse(
            "端侧推理/加载活跃时不得抢资源",
            ArticleContentAutoCache.shouldPrefetchMediaForCachedArticle(
                thermalThrottled = false, lowMemory = false, onDeviceWorkActive = true,
            ),
        )
        assertTrue(
            ArticleContentAutoCache.shouldPrefetchMediaForCachedArticle(
                thermalThrottled = false, lowMemory = false, onDeviceWorkActive = false,
            ),
        )
    }

    @Test
    fun `mode change schedules with force`() {
        val src = (
            SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/screens/MoreSettingsScreen.kt")
                .takeIf { it.isFile }
                ?: SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/screens/MoreSettingsScreen.kt")
            ).readCode()
        val applyBlock = KotlinAst.functionTail(src, "applyMode")
        assertTrue(
            "改设置为始终/仅 WLAN 须 force 立即调度",
            applyBlock.hasCode("force = true"),
        )
    }

    @Test
    fun `import completion triggers auto cache`() {
        val src = (
            SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/screens/ConfigImportExportViewModel.kt")
                .takeIf { it.isFile }
                ?: SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/screens/ConfigImportExportViewModel.kt")
            ).readCode()
        assertTrue(
            "导入完成后须立即触发一轮自动缓存",
            src.hasText("config_import"),
        )
    }

    @Test
    fun `imported covers marked as repository cached`() {
        val src = (
            SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/data/prefs/ConfigExportImportStreamImport.kt")
                .takeIf { it.isFile }
                ?: SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/data/prefs/ConfigExportImportStreamImport.kt")
            ).readCode()
        assertTrue(
            "导入保留的封面 URL 须登记 repositoryCached（notifyRepositoryPersisted）",
            src.hasCode("notifyRepositoryPersisted"),
        )
    }
}
