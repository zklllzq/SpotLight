package com.xmankevin.lightspot.data.cleanup

import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class FeedCacheCleanupPolicyTest {

    @Test
    fun scopeIncludesUserMarksCoilVectorInsightAndRepository() {
        assertTrue(FeedCacheCleanupPolicy.clearTargets.containsAll(
            listOf(
                "feed_list",
                "article_body",
                "favorites",
                "read_links",
                "not_interested",
                "insight",
                "vector_store",
                "coil",
                "image_cache_repository",
                "read_later",
                "inbox_triage",
                "ai_profile",
                "warmup_snapshot",
                "home_feed_filters",
            ),
        ))
        assertTrue(FeedCacheCleanupPolicy.includesImageCacheRepository())
        assertTrue(FeedCacheCleanupPolicy.retainsRssSources())
        assertTrue(FeedCacheCleanupPolicy.resetsHomeFeedFiltersOnSuccess())
    }

    @Test
    fun confirmCopyIsShortAndIrreversible() {
        assertTrue(FeedCacheCleanupPolicy.confirmCopyIsDestructive())
        assertTrue(FeedCacheCleanupPolicy.CONFIRM_COPY.length < 80)
    }

    @Test
    fun countdownIsThreeSeconds() {
        assertEquals(3000L, FeedCacheCleanupPolicy.COUNTDOWN_MS)
    }

    @Test
    fun screenWiresConfirmAndCountdownDialog() {
        // 确认弹窗与倒计时弹窗已按所有权拆到 DataCleanupDialogs.kt，页面 + 弹窗族一起锁
        val src = locate("DataCleanupScreen.kt") + locate("DataCleanupDialogs.kt")
        assertTrue(src.hasCode("FeedCacheCleanupPolicy"))
        assertTrue(src.hasCode("confirmFeedCacheTarget"))
        assertTrue(src.hasCode("FeedCacheCleanupPhase.Working"))
        assertTrue(src.hasCode("FeedCacheCleanupPhase.Countdown"))
        assertTrue(src.hasCode("UnifiedDialog"))
        assertFalse(src.hasCode("restartCountdownVisible"))
        assertFalse(src.hasCode("toastMessage = \"资讯缓存"))
    }

    @Test
    fun orchestratorCancelsThenClearsAndSkipsRss() {
        val src = locateOrchestrator()
        assertTrue(src.hasCode("cancelActiveBatch") || src.hasCode("requestCancelAiInsightBatchFromCleanup"))
        assertTrue(src.hasCode("imageCacheRepository"))
        assertTrue(src.hasCode("inboxTriageDataStore.clearAll"))
        assertTrue(src.hasCode("readLaterDataStore.clearAll"))
        assertTrue(src.hasCode("aiUserProfileDataStore.clearAll"))
        assertTrue(src.hasCode("saveItemsEmptyForCleanup"))
        assertTrue(src.hasCode("clearFeedCacheWarmupAfterCleanup"))
        assertTrue(src.hasCode("setPendingManualRefreshAfterCleanup(true)"))
        assertFalse(src.hasCode("rssSourceDataStore.clearAll"))
        assertTrue(src.hasCode("setLastRefreshCompletedAt(0"))
        assertTrue(src.hasCode("resetHomeFeedFiltersAfterSuccessfulCleanup"))
    }

    @Test
    fun filterResetOnlyOnSuccessAndCoversThreeFilters() {
        assertTrue(HomeFeedFilterResetPolicy.resetsSources)
        assertTrue(HomeFeedFilterResetPolicy.resetsStatus)
        assertTrue(HomeFeedFilterResetPolicy.resetsDate)
        assertTrue(HomeFeedFilterResetPolicy.shouldResetFilters(cleanupSucceeded = true))
        assertFalse(HomeFeedFilterResetPolicy.shouldResetFilters(cleanupSucceeded = false))
    }

    @Test
    fun forceClearWipesRecoveryCandidates() {
        val src = locateFeedCache()
        assertTrue(src.hasCode("fun forceClearAllNewsItems"))
        assertTrue(KotlinAst.functionTail(src, "forceClearAllNewsItems").hasCode("feedItems.clear()"))
        val rows = SourceGuard.read("data/prefs/FeedItemsSqlStore.kt")
        val clear = KotlinAst.functionTail(rows, "clear")
        assertTrue("清空前须先导入并删掉旧文件 / 备份，免得之后被恢复回来", clear.indexOf("legacy.ensure()") in 0 until clear.indexOf("tx.clear(NS_ITEMS)"))
        assertTrue("导入提交后删掉旧主文件、备份与 tmp", rows.hasCode("legacyFiles.deleteAll()"))
        val legacyFiles = SourceGuard.read("data/prefs/FeedCacheItemsFileStore.kt")
        assertFalse("内存不足不得当成没有数据：否则导入会写完成标记并删掉读不动的旧列表", legacyFiles.hasCode("OutOfMemoryError"))
    }

    private fun locate(name: String): String = listOf(
        SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/screens/$name"),
        File("../app/src/main/java/com/xmankevin/lightspot/ui/screens/$name"),
    ).firstOrNull { it.isFile }?.readCode() ?: error("找不到 $name")

    private fun locateOrchestrator(): String = listOf(
        SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/data/cleanup/FeedCacheCleanupOrchestrator.kt"),
        File("../app/src/main/java/com/xmankevin/lightspot/data/cleanup/FeedCacheCleanupOrchestrator.kt"),
    ).firstOrNull { it.isFile }?.readCode() ?: error("找不到 Orchestrator")

    private fun locateFeedCache(): String = listOf(
        SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/data/prefs/FeedCacheDataStore.kt"),
        File("../app/src/main/java/com/xmankevin/lightspot/data/prefs/FeedCacheDataStore.kt"),
    ).firstOrNull { it.isFile }?.readCode() ?: error("找不到 FeedCacheDataStore")
}
