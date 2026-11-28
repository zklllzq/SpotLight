package com.xmankevin.lightspot.data.image

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageCachePersistPolicyTest {

    @Test
    fun shouldPersist_rejectsArticlePreviewDiskKey() {
        val url = "https://example.com/a.gif"
        val previewKey = ArticleImageCacheKeys.preview(url, 1205)
        assertFalse(ImageCachePersistPolicy.shouldPersistCoilDiskToRepository(url, previewKey))
    }

    @Test
    fun shouldPersist_allowsFullDiskKey() {
        val url = "https://example.com/a.gif"
        assertTrue(
            ImageCachePersistPolicy.shouldPersistCoilDiskToRepository(
                url,
                ArticleImageCacheKeys.full(url),
            ),
        )
    }

    @Test
    fun shouldPersist_allowsFeedCoverKey() {
        val url = "https://cdn.example.com/cover.jpg"
        assertTrue(
            ImageCachePersistPolicy.shouldPersistCoilDiskToRepository(
                url,
                FeedCoverImageCacheKeys.forHttpCoverUrl(url),
            ),
        )
    }

    @Test
    fun shouldResolveRepositoryForArticlePreviewDisplay_neverUsesDataUri() {
        assertFalse(
            "正文栏宽展示禁止 Repository data URI（对齐 Main，避免多图 Base64 GC）",
            ImageCachePersistPolicy.shouldResolveRepositoryForArticlePreviewDisplay(
                "https://cdn.example.com/photo.jpg",
            ),
        )
        assertFalse(
            ImageCachePersistPolicy.shouldResolveRepositoryForArticlePreviewDisplay(""),
        )
    }

    @Test
    fun coilDiskPersistKeyCandidates_skipsPreviewButKeepsFullAndUrl() {
        val url = "https://example.com/a.jpg"
        val preview = ArticleImageCacheKeys.preview(url, 800)
        val keys = ImageCachePersistPolicy.coilDiskPersistKeyCandidates(url, preview)
        assertFalse(keys.contains(preview))
        assertTrue(keys.contains(ArticleImageCacheKeys.full(url)))
        assertTrue(keys.contains(FeedCoverImageCacheKeys.forHttpCoverUrl(url)))
        assertTrue(keys.contains(url))
    }

    @Test
    fun shouldResolveRepositoryForFeedCoverDisplay_allowsHttpOriginalSeparately() {
        val url = "https://cdn.example.com/cover.jpg"
        assertTrue(ImageCachePersistPolicy.shouldResolveRepositoryForFeedCoverDisplay(url))
        assertFalse(
            "封面可解析 Repository；正文展示仍禁止",
            ImageCachePersistPolicy.shouldResolveRepositoryForArticlePreviewDisplay(url),
        )
        assertFalse(ImageCachePersistPolicy.shouldResolveRepositoryForFeedCoverDisplay(""))
    }
}
