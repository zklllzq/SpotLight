package com.xmankevin.lightspot.data.image

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleVideoCoverCacheKeysTest {

    @Test
    fun repositoryUrl_isStablePerArticleBlock_notCoverUrl() {
        val link = "https://example.com/a"
        val block = "video_0"
        val a = ArticleVideoCoverCacheKeys.repositoryUrl(link, block)
        val b = ArticleVideoCoverCacheKeys.repositoryUrl(link, block)
        assertEquals(a, b)
        assertTrue(ArticleVideoCoverCacheKeys.isRepositoryUrl(a))
        assertFalse(ArticleVideoCoverCacheKeys.isRepositoryUrl("https://cdn.example.com/x.mp4"))
    }

    @Test
    fun persistPolicy_rejectsMp4UrlForVideoCoverDiskKey() {
        val link = "https://example.com/a"
        val block = "video_0"
        val cover = "https://cdn.example.com/x.mp4"
        val diskKey = ArticleVideoCoverCacheKeys.diskKey(link, block, cover)
        assertTrue(ArticleVideoCoverCacheKeys.isVideoCoverDiskCacheKey(diskKey))
        assertFalse(
            ImageCachePersistPolicy.shouldPersistCoilDiskToRepository(cover, diskKey),
        )
        val repo = ArticleVideoCoverCacheKeys.repositoryUrl(link, block)
        assertTrue(
            ImageCachePersistPolicy.shouldPersistCoilDiskToRepository(repo, diskKey),
        )
    }

    @Test
    fun diskKey_differsWhenCoverUrlChanges_repositoryDoesNot() {
        val link = "https://example.com/a"
        val block = "video_0"
        val d1 = ArticleVideoCoverCacheKeys.diskKey(link, block, "https://a/poster.jpg")
        val d2 = ArticleVideoCoverCacheKeys.diskKey(link, block, "https://a/v.mp4")
        assertFalse(d1 == d2)
        assertEquals(
            ArticleVideoCoverCacheKeys.repositoryUrl(link, block),
            ArticleVideoCoverCacheKeys.repositoryUrl(link, block),
        )
    }
}
