package com.xmankevin.lightspot.ui.business.media

import android.content.Context
import com.xmankevin.lightspot.data.cache.SvgMarkupSidecarStore
import com.xmankevin.lightspot.data.cache.SvgRasterCache
import com.xmankevin.lightspot.data.media.ArticleMediaSidecarStore
import com.xmankevin.lightspot.data.prefs.VideoCoverCachedItem
import com.xmankevin.lightspot.data.ithome.IthomeEventRepository
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleImagePipelineTest {

    @Test
    fun exists_nilEmptyAndException_areFalse() {
        val ok = FakeArticleMedia(exists = true)
        assertFalse(ArticleImagePipeline.exists(ok, null))
        assertFalse(ArticleImagePipeline.exists(ok, ""))
        assertFalse(ArticleImagePipeline.exists(ok, "   "))
        assertFalse(ArticleImagePipeline.exists(FakeArticleMedia(existsThrows = true), "https://a/b.jpg"))
        assertTrue(ArticleImagePipeline.exists(ok, "https://a/b.jpg"))
        assertFalse(ArticleImagePipeline.exists(FakeArticleMedia(exists = false), "https://a/b.jpg"))
    }

    @Test
    fun warmIfCached_nilEmptyMissingAndException_areFalse() = runBlocking {
        val ctx = mockk<Context>(relaxed = true)
        val cached = FakeArticleMedia(exists = true, warmResult = true)
        assertFalse(ArticleImagePipeline.warmIfCached(cached, ctx, null))
        assertFalse(ArticleImagePipeline.warmIfCached(cached, ctx, ""))
        assertFalse(
            ArticleImagePipeline.warmIfCached(
                FakeArticleMedia(exists = false, warmResult = true),
                ctx,
                "https://a/b.jpg",
            ),
        )
        assertFalse(
            ArticleImagePipeline.warmIfCached(
                FakeArticleMedia(exists = true, warmThrows = true),
                ctx,
                "https://a/b.jpg",
            ),
        )
        assertTrue(ArticleImagePipeline.warmIfCached(cached, ctx, "https://a/b.jpg"))
    }

    @Test
    fun isHdrCapable_exceptionIsFalse() {
        assertFalse(ArticleImagePipeline.isHdrCapable(FakeArticleMedia(hdrThrows = true)))
        assertFalse(ArticleImagePipeline.isHdrCapable(FakeArticleMedia(hdr = false)))
        assertTrue(ArticleImagePipeline.isHdrCapable(FakeArticleMedia(hdr = true)))
    }

    @Test
    fun sidecar_nilEmptyAndException_areNull() {
        val entry = ArticleMediaSidecarStore.Entry(
            imageUrl = "https://a/b.jpg",
            fetchUrl = "https://cdn/b.jpg",
            pairedVideoUrl = "https://cdn/b.mp4",
        )
        val ok = FakeArticleMedia(sidecar = entry)
        assertNull(ArticleImagePipeline.sidecarEntry(ok, null, "https://a/b.jpg"))
        assertNull(ArticleImagePipeline.sidecarEntry(ok, "", "https://a/b.jpg"))
        assertNull(ArticleImagePipeline.sidecarEntry(ok, "https://article", null))
        assertNull(ArticleImagePipeline.sidecarEntry(ok, "https://article", ""))
        assertNull(
            ArticleImagePipeline.sidecarEntry(
                FakeArticleMedia(sidecarThrows = true),
                "https://article",
                "https://a/b.jpg",
            ),
        )
        assertEquals(entry, ArticleImagePipeline.sidecarEntry(ok, "https://article", "https://a/b.jpg"))
        assertEquals("https://cdn/b.jpg", ArticleImagePipeline.sidecarFetchUrl(ok, "https://article", "https://a/b.jpg"))
        assertEquals(
            "https://cdn/b.mp4",
            ArticleImagePipeline.sidecarPairedVideoUrl(ok, "https://article", "https://a/b.jpg"),
        )
    }

    private class FakeArticleMedia(
        private val exists: Boolean = false,
        private val warmResult: Boolean = true,
        private val hdr: Boolean = false,
        private val sidecar: ArticleMediaSidecarStore.Entry? = null,
        private val existsThrows: Boolean = false,
        private val warmThrows: Boolean = false,
        private val hdrThrows: Boolean = false,
        private val sidecarThrows: Boolean = false,
    ) : ArticleMediaFacade {
        override fun existsSync(url: String): Boolean {
            if (existsThrows) error("exists")
            return exists
        }

        override suspend fun warmArticleImageCoilFromRepository(context: Context, url: String): Boolean {
            if (warmThrows) error("warm")
            return warmResult
        }

        override fun isHdrCapable(): Boolean {
            if (hdrThrows) error("hdr")
            return hdr
        }

        override fun peekArticleMediaSidecarEntry(
            articleLink: String,
            imageUrl: String,
        ): ArticleMediaSidecarStore.Entry? {
            if (sidecarThrows) error("sidecar")
            return sidecar
        }

        override fun getSync(url: String): String? = null
        override suspend fun get(url: String): String? = null
        override fun svgMarkupSidecarStore(): SvgMarkupSidecarStore = error("unused")
        override fun svgRasterCache(): SvgRasterCache = error("unused")
        override fun ithomeEventRepository(): IthomeEventRepository = error("unused")
        override suspend fun getVideoCoverUrlForBlock(link: String, blockKey: String): String? = null
        override suspend fun upsertArticleVideoCoverItem(link: String, item: VideoCoverCachedItem) = Unit
    }
}
