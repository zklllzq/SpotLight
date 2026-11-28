package com.xmankevin.lightspot.data.source

import androidx.test.core.app.ApplicationProvider
import com.xmankevin.lightspot.data.article.ARTICLE_BLOCK_CACHE_VERSION
import com.xmankevin.lightspot.data.json.LightSpotJsonEngine
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.ArticleBlockCacheEntry
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryEntry
import com.xmankevin.lightspot.data.prefs.PodcastEntry
import com.xmankevin.lightspot.data.prefs.TranslationCacheEntry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

import com.xmankevin.lightspot.data.article.ArticleDetailSnapshot
import com.xmankevin.lightspot.data.article.ArticleDetailSnapshotRebuildDeps
import com.xmankevin.lightspot.data.article.ArticleDetailSnapshotRepository
@RunWith(RobolectricTestRunner::class)
class ArticleDetailSnapshotRepositoryTest {

    @Test
    fun `writeSnapshot and read roundtrip`() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val repo = ArticleDetailSnapshotRepository(ctx, LightSpotJsonEngine.shared, StubArticleDetailSnapshotRebuildDeps(), scope)
        val link = "https://example.com/article-detail-snap-1"
        val snap = ArticleDetailSnapshot(
            link = link,
            title = "T",
            source = "S",
            pubDate = "Mon, 01 Jan 2026 00:00:00 GMT",
            blockJson = """[{"type":"paragraph","spans":[{"type":"text","text":"hi"}]}]""",
            blockVersion = ARTICLE_BLOCK_CACHE_VERSION,
            isFullTextVersion = false,
            translatedTitle = "",
            translatedBody = "",
            translationGeneratedAt = null,
            hasTranslation = false,
            showOriginal = true,
            snapshotVersion = ArticleDetailSnapshot.CURRENT_SNAPSHOT_VERSION,
            updatedAt = 42L,
        )
        repo.writeSnapshot(snap)
        val readBack = repo.read(link)
        assertEquals(link, readBack?.link)
        assertEquals(ARTICLE_BLOCK_CACHE_VERSION, readBack?.blockVersion)
        assertTrue(readBack?.blockJson?.contains("paragraph") == true)
    }

    @Test
    fun `prune drops stale non-favorite, keeps favorite and fresh`() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val repo = ArticleDetailSnapshotRepository(ctx, LightSpotJsonEngine.shared, StubArticleDetailSnapshotRebuildDeps(), scope)
        val dir = java.io.File(ctx.filesDir, "article_detail_snapshots").apply { mkdirs() }

        fun snap(link: String) = ArticleDetailSnapshot(
            link = link, title = "T", source = "S", pubDate = null,
            blockJson = """[{"type":"paragraph","spans":[{"type":"text","text":"x"}]}]""",
            blockVersion = ARTICLE_BLOCK_CACHE_VERSION, isFullTextVersion = false, translatedTitle = "", translatedBody = "",
            translationGeneratedAt = null, hasTranslation = false, showOriginal = true,
            snapshotVersion = ArticleDetailSnapshot.CURRENT_SNAPSHOT_VERSION, updatedAt = 1L,
        )
        val favLink = "https://example.com/fav"
        val staleLink = "https://example.com/stale"
        val freshLink = "https://example.com/fresh"
        repo.writeSnapshot(snap(favLink))
        repo.writeSnapshot(snap(staleLink))
        repo.writeSnapshot(snap(freshLink))

        // 把 fav 与 stale 文件的 mtime 调到很久以前（超龄）
        val old = System.currentTimeMillis() - 100L * 24 * 60 * 60 * 1000
        dir.listFiles()?.forEach { f -> if (!f.name.contains(".tmp.")) f.setLastModified(old) }
        // fresh 重写一次，刷新 mtime 为现在
        repo.writeSnapshot(snap(freshLink))

        val removed = repo.prune(favoriteLinks = setOf(favLink), maxAgeDays = 7)
        assertTrue(removed >= 1)
        assertTrue(repo.read(favLink) != null)   // 收藏保留
        assertTrue(repo.read(freshLink) != null) // 新的保留
        assertNull(repo.read(staleLink))         // 超龄非收藏删除
    }

    @Test
    fun `deleteForLinks removes only requested snapshots`() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val repo = ArticleDetailSnapshotRepository(ctx, LightSpotJsonEngine.shared, StubArticleDetailSnapshotRebuildDeps(), scope)
        fun snap(link: String) = ArticleDetailSnapshot(
            link = link, title = "T", source = "S", pubDate = null,
            blockJson = """[{"type":"paragraph","spans":[{"type":"text","text":"x"}]}]""",
            blockVersion = ARTICLE_BLOCK_CACHE_VERSION, isFullTextVersion = false, translatedTitle = "", translatedBody = "",
            translationGeneratedAt = null, hasTranslation = false, showOriginal = true,
            snapshotVersion = ArticleDetailSnapshot.CURRENT_SNAPSHOT_VERSION, updatedAt = 1L,
        )
        val a = "https://example.com/a"
        val b = "https://example.com/b"
        repo.writeSnapshot(snap(a))
        repo.writeSnapshot(snap(b))
        val deleted = repo.deleteForLinks(listOf(a))
        assertEquals(1, deleted)
        assertNull(repo.read(a))
        assertTrue(repo.read(b) != null)
    }

    @Test
    fun `read returns null for corrupt file`() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val repo = ArticleDetailSnapshotRepository(ctx, LightSpotJsonEngine.shared, StubArticleDetailSnapshotRebuildDeps(), scope)
        val link = "https://example.com/corrupt-snap"
        val dir = java.io.File(ctx.filesDir, "article_detail_snapshots")
        dir.mkdirs()
        val md = java.security.MessageDigest.getInstance("SHA-256")
        val hex = md.digest(link.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
        val f = java.io.File(dir, "$hex.json")
        f.writeText("{ not json")
        assertNull(repo.read(link))
        assertTrue(!f.exists())
    }

    @Test
    fun `rebuildForLink deletes snapshot when article block cache is missing`() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val deps = StubArticleDetailSnapshotRebuildDeps(articleBlockCache = null)
        val repo = ArticleDetailSnapshotRepository(ctx, LightSpotJsonEngine.shared, deps, scope)
        val link = "https://example.com/no-block-cache"
        val snap = ArticleDetailSnapshot(
            link = link,
            title = "T",
            source = "S",
            pubDate = null,
            blockJson = """[{"type":"paragraph","spans":[{"type":"text","text":"x"}]}]""",
            blockVersion = ARTICLE_BLOCK_CACHE_VERSION,
            isFullTextVersion = false,
            translatedTitle = "",
            translatedBody = "",
            translationGeneratedAt = null,
            hasTranslation = false,
            showOriginal = null,
            favoriteOneLine = "",
            favoriteTags = emptyList(),
            podcastStatus = null,
            podcastScriptPreview = "",
            nativeArticleEnabled = true,
            snapshotVersion = ArticleDetailSnapshot.CURRENT_SNAPSHOT_VERSION,
            updatedAt = 1L,
        )
        repo.writeSnapshot(snap)
        assertTrue(repo.read(link) != null)
        repo.rebuildForLink(link)
        assertNull(repo.read(link))
        assertTrue(!snapshotFile(ctx, link).exists())
    }

    @Test
    fun `clearTranslationFieldsInAllSnapshots strips derived translation keeps blocks`() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val repo = ArticleDetailSnapshotRepository(ctx, LightSpotJsonEngine.shared, StubArticleDetailSnapshotRebuildDeps(), scope)
        val link = "https://example.com/snap-trans-strip"
        val snap = ArticleDetailSnapshot(
            link = link,
            title = "T",
            source = "S",
            pubDate = null,
            blockJson = """[{"type":"paragraph","spans":[{"type":"text","text":"hi"}]}]""",
            blockVersion = ARTICLE_BLOCK_CACHE_VERSION,
            isFullTextVersion = true,
            translatedTitle = "旧标题译文",
            translatedBody = "旧正文译文",
            translationGeneratedAt = 99L,
            hasTranslation = true,
            showOriginal = false,
            snapshotVersion = ArticleDetailSnapshot.CURRENT_SNAPSHOT_VERSION,
            updatedAt = 1L,
        )
        repo.writeSnapshot(snap)
        assertTrue(repo.clearTranslationFieldsInAllSnapshots() >= 1)
        val readBack = repo.read(link)
        assertEquals(false, readBack?.hasTranslation)
        assertEquals("", readBack?.translatedBody)
        assertEquals("", readBack?.translatedTitle)
        assertTrue(readBack?.blockJson?.contains("paragraph") == true)
    }

    @Test
    fun `clearTranslationFieldsForLink strips one snapshot keeps others`() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val repo = ArticleDetailSnapshotRepository(ctx, LightSpotJsonEngine.shared, StubArticleDetailSnapshotRebuildDeps(), scope)
        fun snap(link: String, body: String) = ArticleDetailSnapshot(
            link = link, title = "T", source = "S", pubDate = null,
            blockJson = """[{"type":"paragraph","spans":[{"type":"text","text":"x"}]}]""",
            blockVersion = ARTICLE_BLOCK_CACHE_VERSION, isFullTextVersion = true,
            translatedTitle = "译题", translatedBody = body,
            translationGeneratedAt = 1L, hasTranslation = true, showOriginal = false,
            snapshotVersion = ArticleDetailSnapshot.CURRENT_SNAPSHOT_VERSION, updatedAt = 1L,
        )
        val a = "https://example.com/strip-one-a"
        val b = "https://example.com/strip-one-b"
        repo.writeSnapshot(snap(a, "译文A"))
        repo.writeSnapshot(snap(b, "译文B"))
        assertTrue(repo.clearTranslationFieldsForLink(a))
        assertEquals("", repo.read(a)?.translatedBody)
        assertEquals(false, repo.read(a)?.hasTranslation)
        assertEquals("译文B", repo.read(b)?.translatedBody)
    }

    @Test
    fun `rebuildForLink ignores ui gate when requested`() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val block = ArticleBlockCacheEntry(
            blockJson = """[{"type":"paragraph","spans":[{"type":"text","text":"x"}]}]""",
            blockVersion = ARTICLE_BLOCK_CACHE_VERSION,
            isFullTextVersion = true,
        )
        val deps = StubArticleDetailSnapshotRebuildDeps(
            articleBlockCache = block,
            uiPerformanceProtected = true,
        )
        val repo = ArticleDetailSnapshotRepository(ctx, LightSpotJsonEngine.shared, deps, scope)
        val link = "https://example.com/rebuild-ui-gate"
        repo.writeSnapshot(
            ArticleDetailSnapshot(
                link = link, title = "T", source = "S", pubDate = null,
                blockJson = block.blockJson, blockVersion = ARTICLE_BLOCK_CACHE_VERSION, isFullTextVersion = true,
                translatedTitle = "旧题", translatedBody = "旧译",
                translationGeneratedAt = 9L, hasTranslation = true, showOriginal = false,
                snapshotVersion = ArticleDetailSnapshot.CURRENT_SNAPSHOT_VERSION, updatedAt = 1L,
            ),
        )
        repo.rebuildForLink(link)
        assertEquals("旧译", repo.read(link)?.translatedBody)
        repo.rebuildForLink(link, ignoreUiProtection = true)
        assertEquals("", repo.read(link)?.translatedBody)
        assertEquals(false, repo.read(link)?.hasTranslation)
    }

    @Test
    fun `read rejects missing required snapshot fields and deletes file`() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val repo = ArticleDetailSnapshotRepository(ctx, LightSpotJsonEngine.shared, StubArticleDetailSnapshotRebuildDeps(), scope)
        val link = "https://example.com/missing-required-field"
        val f = snapshotFile(ctx, link)
        f.parentFile?.mkdirs()
        f.writeText(
            """
            {
              "link":"$link",
              "snapshot":{
                "link":"$link",
                "snapshotVersion":1,
                "blockVersion":4
              }
            }
            """.trimIndent()
        )
        assertNull(repo.read(link))
        assertTrue(!f.exists())
    }

    @Test
    fun `read rejects stale block version from older cache schema`() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val repo = ArticleDetailSnapshotRepository(ctx, LightSpotJsonEngine.shared, StubArticleDetailSnapshotRebuildDeps(), scope)
        val link = "https://example.com/stale-block-version"
        val f = snapshotFile(ctx, link)
        f.parentFile?.mkdirs()
        f.writeText(
            """
            {
              "link":"$link",
              "snapshot":{
                "link":"$link",
                "blockJson":"[{\"type\":\"paragraph\",\"spans\":[{\"type\":\"text\",\"text\":\"legacy\"}]}]",
                "blockVersion":2,
                "snapshotVersion":1
              }
            }
            """.trimIndent()
        )
        assertNull(repo.read(link))
    }

    @Test
    fun `read rejects malformed snapshot envelope and deletes file`() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val repo = ArticleDetailSnapshotRepository(ctx, LightSpotJsonEngine.shared, StubArticleDetailSnapshotRebuildDeps(), scope)
        val link = "https://example.com/malformed-envelope"
        val f = snapshotFile(ctx, link)
        f.parentFile?.mkdirs()
        f.writeText("""{"link":"$link","snapshot":"bad-shape"}""")
        assertNull(repo.read(link))
        assertTrue(!f.exists())
    }
}

private fun snapshotFile(ctx: android.content.Context, link: String): java.io.File {
    val md = java.security.MessageDigest.getInstance("SHA-256")
    val hex = md.digest(link.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    return java.io.File(java.io.File(ctx.filesDir, "article_detail_snapshots"), "$hex.json")
}

private class StubArticleDetailSnapshotRebuildDeps(
    private val articleBlockCache: ArticleBlockCacheEntry? = null,
    private val uiPerformanceProtected: Boolean = false,
) : ArticleDetailSnapshotRebuildDeps {
    override fun isUiPerformanceProtected(): Boolean = uiPerformanceProtected

    override suspend fun getArticleBlockCache(link: String): ArticleBlockCacheEntry? = articleBlockCache

    override suspend fun getCachedFeedItems(): List<FeedItem> = emptyList()

    override suspend fun getFeedItemForLink(link: String): FeedItem? = null

    override suspend fun getTranslationCache(link: String): TranslationCacheEntry? = null

    override suspend fun getShowOriginal(link: String): Boolean? = null

    override suspend fun getFavoriteLinks(): Set<String> = emptySet()

    override suspend fun getFavoriteAutoSummary(link: String): FavoriteAutoSummaryEntry? = null

    override suspend fun getPodcastByArticleLink(link: String): PodcastEntry? = null

    override suspend fun isNativeArticleEnabled(): Boolean = true
}
