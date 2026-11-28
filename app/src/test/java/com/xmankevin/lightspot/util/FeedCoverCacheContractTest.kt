package com.xmankevin.lightspot.util

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard

import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.util.image.FeedCoverLoadCoordinator
/**
 * v14810 bug5：封面缓存命中契约——
 * 网络加载成功 ≠ 仓库命中（双语义拆分）；persist 落盘完成才标 repositoryCached；
 * 仓库检查未完成前不得对封面 URL 发网络请求。
 */
class FeedCoverCacheContractTest {

    @After
    fun tearDown() {
        FeedCoverLoadCoordinator.resetForTest()
    }

    @Test
    fun `network load success marks available but not repository cached`() {
        val url = "https://cdn.example/cover.jpg"
        FeedCoverLoadCoordinator.notifyCoverNetworkLoadSucceeded(url)
        val snap = FeedCoverLoadCoordinator.snapshot.value
        assertTrue(url in snap.availableUrls)
        assertFalse("网络成功不得标 repositoryCached（persist 落盘后才标）", url in snap.repositoryCachedUrls)
    }

    @Test
    fun `repository persist completion marks repository cached`() {
        val url = "https://cdn.example/cover.jpg"
        FeedCoverLoadCoordinator.notifyCoverNetworkLoadSucceeded(url)
        FeedCoverLoadCoordinator.notifyRepositoryPersisted(url)
        val snap = FeedCoverLoadCoordinator.snapshot.value
        assertTrue(url in snap.repositoryCachedUrls)
    }

    @Test
    fun `repository warm path still marks cached`() {
        val url = "https://cdn.example/cover.jpg"
        FeedCoverLoadCoordinator.notifyRepositoryCoverWarmed(url)
        assertTrue(url in FeedCoverLoadCoordinator.snapshot.value.repositoryCachedUrls)
    }

    @Test
    fun `coil success listener uses network success semantics`() {
        val src = (
            SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/business/feed/FeedCardMedia.kt")
                .takeIf { it.isFile }
                ?: SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/business/feed/FeedCardMedia.kt")
            ).readCode()
        val listenerBlock = src.substringAfter("onSuccess = { _, _ ->").substringBefore("onError")
        assertTrue(
            "Coil 网络成功回调须走 notifyCoverNetworkLoadSucceeded（非 repository 语义）",
            listenerBlock.hasCode("notifyCoverNetworkLoadSucceeded"),
        )
        assertFalse(
            "Coil 网络成功回调不得再调 notifyRepositoryCoverWarmed",
            listenerBlock.hasCode("notifyRepositoryCoverWarmed"),
        )
    }

    @Test
    fun `cover request fires immediately with network disabled while repository check pending`() {
        val src = (
            SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/business/feed/FeedCardMedia.kt")
                .takeIf { it.isFile }
                ?: SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/business/feed/FeedCardMedia.kt")
            ).readCode()
        assertTrue(
            "仓库检查 pending 期须禁网（repositoryCheckPending 入禁网判定）",
            src.hasCode("repositoryCheckPending"),
        )
        assertTrue(
            "pending 期 Coil 盘/内存命中须照常显示（首帧即给 http 模型，不得 null 门黑块）",
            src.hasCode("resolveInitialCoverModel(displayUrlOrPath)"),
        )
        assertTrue(
            "pending 期禁网 miss 不得标失败",
            src.hasCode("if (repositoryCheckPending) {"),
        )
    }

    @Test
    fun `pending miss forces painter recreation when network re-enabled`() {
        val src = (
            SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/business/feed/FeedCardMedia.kt")
                .takeIf { it.isFile }
                ?: SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/business/feed/FeedCardMedia.kt")
            ).readCode()
        assertTrue(
            "pending 期禁网 miss 须记录 pendingCoverMissed（Coil3 相等委托不含 networkCachePolicy，放行后不会自动重发）",
            src.hasCode("pendingCoverMissed = true"),
        )
        assertTrue(
            "pending 放行后 / Referer 重试须 key(coverRequestRevision) 重建 painter 强制重发请求",
            src.hasCode("key(coverRequestRevision)"),
        )
        assertTrue(
            "coverRequestRevision 须覆盖 Referer 重试分支（headers 变化同样不触发 Coil 重发）",
            src.hasCode("coverRetryWithReferer -> 2"),
        )
    }
}
