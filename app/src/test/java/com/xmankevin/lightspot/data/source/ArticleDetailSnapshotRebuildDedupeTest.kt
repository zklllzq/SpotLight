package com.xmankevin.lightspot.data.source

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.article.ArticleDetailSnapshotRepository
/**
 * v14810 任务 9.5：快照重建在途去重（同 link 重复 schedule 不堆积协程）；
 * getArticleBlockCacheMap 全扫仅迁移路径使用（首帧/批量任务不得调）。
 */
class ArticleDetailSnapshotRebuildDedupeTest {

    @Test
    fun `rebuild schedule dedupes in-flight links`() {
        val src = SourceGuard.read("data/article/ArticleDetailSnapshotRepository.kt")
        assertTrue(
            "scheduleRebuild 须在途去重（inFlight 集合）",
            src.hasCode("inFlightRebuild") || src.hasCode("rebuildInFlight"),
        )
    }

    @Test
    fun `block cache full scan stays out of hot paths`() {
        // 全目录扫只允许迁移工厂使用
        val offenders = mutableListOf<String>()
        listOf(
            "ui/screens/HomeViewModel.kt",
            "ui/screens/ArticleScreen.kt",
            "data/article/autocache/ArticleContentAutoCache.kt",
            "data/article/ArticleContentEngine.kt",
        ).forEach { rel ->
            val f = SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/$rel")
            if (f.isFile && f.readCode().hasCode("getArticleBlockCacheMap")) offenders += rel
        }
        assertTrue("首帧/批量路径不得调 getArticleBlockCacheMap：$offenders", offenders.isEmpty())
    }
}
