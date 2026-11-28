package com.xmankevin.lightspot.data.feed

import com.xmankevin.lightspot.test.guard.hasText
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 两档清理：列表移除 / 清资讯缓存同时删文章+Feed 副本；
 * 单篇重载只走 deleteArticleBlockCaches，不得无条件删 Feed 副本。
 */
class FeedDisplayCopySidecarLifecycleGuardTest {

    @Test
    fun deleteArticleBlockCaches_doesNotDeleteFeedSidecar() {
        val src = locate("data/prefs/FeedCacheDataStore.kt")
        val block = src.let { KotlinAst.functionTail(it, "deleteArticleBlockCaches") }
        assertTrue(block.hasCode("articleDisplayCopySidecarStore.deleteForLinks"))
        assertFalse(block.hasCode("feedDisplayCopySidecarStore"))
    }

    @Test
    fun listRemovalAndCleanup_deleteBothSidecars() {
        val repo = locate("data/source/FeedRepository.kt")
        assertTrue(repo.hasCode("deleteFeedDisplayCopySidecars"))
        val prune = repo.let { KotlinAst.functionTail(it, "pruneOldCache") }
        assertTrue(prune.hasCode("deleteArticleBlockCaches"))
        assertTrue(prune.hasCode("deleteFeedDisplayCopySidecars"))

        val purgePast = repo.let { KotlinAst.functionTail(it, "purgeFeedCacheLinksPastRetention") }
        assertTrue(purgePast.hasCode("deleteFeedDisplayCopySidecars") || purgePast.hasCode("purgeListRemovedSideCaches"))

        val orchestrator = locate("data/cleanup/FeedCacheCleanupOrchestrator.kt")
        assertTrue(orchestrator.hasCode("deleteFeedDisplayCopySidecars") || orchestrator.hasCode("purgeListRemovedSideCaches"))
        assertTrue(orchestrator.hasCode("purgeArticleSideCaches"))
    }

    @Test
    fun reloadArticle_onlyPurgesArticleSidecar() {
        val repo = locate("data/source/FeedRepository.kt")
        val reload = repo.substringAfter("suspend fun clearArticleAssociatedCaches")
            .substringBefore("suspend fun")
        assertTrue(reload.hasCode("purgeArticleSideCaches"))
        assertFalse(reload.hasCode("deleteFeedDisplayCopySidecars"))
    }

    @Test
    fun cleanupConfirmCopyUnchanged() {
        val policy = locate("data/cleanup/FeedCacheCleanupPolicy.kt")
        assertTrue(policy.hasText("将清空本机资讯和阅读记录（收藏、已读、分流、习惯），不可恢复。订阅源会保留。"))
        assertTrue(policy.hasCode("const val COUNTDOWN_MS = 3000L"))
        assertFalse(policy.hasCode("Coil"))
    }

    private fun locate(rel: String): String = listOf(
        SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/$rel"),
        File("../app/src/main/java/com/xmankevin/lightspot/$rel"),
    ).firstOrNull { it.isFile }?.readCode() ?: error("找不到 $rel")
}
