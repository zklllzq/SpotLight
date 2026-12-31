package com.xmankevin.lightspot.data.source

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 冷启动双刷新丢卡：仓库必须单飞 + 对最新缓存提交；VM 的 resume 必须占用 refreshJob。
 */
class FeedRefreshArchitectureGuardTest {

    @Test
    fun fetchAndMergeFeeds_joinsInFlight_andCommitsAgainstLatestCache() {
        val round = locate("data/source/FeedRepositoryFetchRound.kt")
        val block = round.let { KotlinAst.functionTail(it, "fetchAndMergeFeedRound") }
        assertTrue(block.hasCode("fetchAndMergeSingleFlight.joinOrRun"))
        assertTrue(block.hasCode("mergeFetchedIntoLatestCache"))
        assertTrue(block.hasCode("withFeedListMutation"))
        assertTrue(block.hasCode("getCachedItems()"))
        assertTrue("一轮刷新须有总时限", block.hasCode("withTimeoutOrNull(roundTimeoutMs)"))
        val latestRead = block.substringAfter("withFeedListMutation")
        assertTrue(latestRead.hasCode("getCachedItems()"))
    }

    @Test
    fun listMutations_useSharedGate() {
        val repo = locate("data/source/FeedRepository.kt")
        assertTrue(repo.hasCode("private val feedListMutationMutex"))
        val prune = repo.let { KotlinAst.functionTail(it, "pruneOldCache") }
        assertTrue(prune.hasCode("withFeedListMutation"))
        assertTrue(prune.hasCode("deleteArticleBlockCaches"))
        assertTrue(prune.hasCode("deleteFeedDisplayCopySidecars"))
    }

    @Test
    fun autoRefreshOnResume_sharesRefreshJob() {
        val vm = locate("ui/screens/HomeFeedRefresh.kt")
        val resume = vm.let { KotlinAst.functionTail(it, "autoRefreshOnResume") }
        assertTrue(resume.hasCode("refreshJob?.isActive"))
        assertTrue(resume.hasCode("runSharedNetworkRefresh"))
        assertTrue(resume.hasCode("hasAutoRefreshed = true"))
    }

    private fun locate(relative: String): String = listOf(
        SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/$relative"),
        File("../app/src/main/java/com/xmankevin/lightspot/$relative"),
    ).firstOrNull { it.isFile }?.readCode() ?: error("找不到 $relative")
}
