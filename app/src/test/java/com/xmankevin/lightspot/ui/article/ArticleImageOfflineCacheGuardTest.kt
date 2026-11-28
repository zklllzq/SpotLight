package com.xmankevin.lightspot.ui.article

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 防回归：正文图不得在主线程 getSync 整读 Base64；离线须 warm Coil disk。
 */
class ArticleImageOfflineCacheGuardTest {

    @Test
    fun imageBlockViewUsesExistsSyncNotGetSync() {
        val source = readMain("ui/article/NativeArticleRenderer.kt")
        val fn = source.let { KotlinAst.functionTail(it, "ImageBlockView") }
        assertTrue(fn.hasCode("ArticleImagePipeline.exists"))
        assertFalse(
            "Compose 路径禁止 getSync（整文件 Base64 → young GC）",
            fn.hasCode("getSync("),
        )
        assertTrue(fn.hasCode("ArticleImagePipeline.warmIfCached"))
        assertTrue(fn.hasCode("offlineCoilWarmReady"))
    }

    @Test
    fun articleBodyImageUsesExistsSyncNotGetSyncForLoadPhase() {
        val source = readMain("ui/article/ArticleBodyImage.kt")
        // 资讯范围内嵌静图入口已拆到 ArticleInScopeStillImage.kt；loadPhase 判定仍须 exists 同步探测
        val inScope = readMain("ui/article/ArticleInScopeStillImage.kt")
        assertTrue(inScope.hasCode("ArticleImagePipeline.exists(media, url)"))
        assertFalse(
            source.hasCode("getSync(url).isNullOrBlank()"),
        )
        assertFalse(
            inScope.hasCode("getSync(url).isNullOrBlank()"),
        )
        assertTrue(source.hasCode("enableDataUriCache = false"))
    }

    @Test
    fun coordinatorHasArticleCoilWarmFromRepository() {
        val source = readMain("data/image/ImageCacheCoordinator.kt")
        assertTrue(source.hasCode("fun warmArticleImageCoilFromRepository"))
        assertTrue(source.hasCode("ArticleImageCacheKeys.full"))
        assertTrue(source.hasCode("openEditor"))
    }

    private fun readMain(relative: String): String = SourceGuard.readFamily(relative)

}
