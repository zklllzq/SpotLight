package com.xmankevin.lightspot.data.article

import com.xmankevin.lightspot.data.prefs.ArticleBlockCacheEntry
import com.xmankevin.lightspot.data.prefs.FeedCacheItemsPersistence
import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtBinaryExpression
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtNameReferenceExpression

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v14810 bug5：正文缓存命中唯一门槛——只改块格式的旧版本缓存走迁移（升级重存），不得直接判 miss 联网；
 * 早于解析兼容版本的缓存是旧解析器抽出的正文，必须 miss；原网页备份完整时在本机重解析，截断或没有才联网重抓。
 */
class ArticleBlockCachePolicyTest {

    @Test
    fun `current version with content is hit`() {
        assertEquals(
            ArticleBlockCachePolicy.CacheAction.Hit,
            ArticleBlockCachePolicy.actionFor(ARTICLE_BLOCK_CACHE_VERSION, "{}"),
        )
    }

    @Test
    fun `format only bump with content migrates`() {
        assertEquals(
            ArticleBlockCachePolicy.CacheAction.Migrate,
            ArticleBlockCachePolicy.actionFor(8, "{\"blocks\":[]}", currentVersion = 9, compatibleSinceVersion = 7),
        )
        assertEquals(
            ArticleBlockCachePolicy.CacheAction.Migrate,
            ArticleBlockCachePolicy.actionFor(7, "x", currentVersion = 9, compatibleSinceVersion = 7),
        )
    }

    @Test
    fun `cache from older parser is miss`() {
        assertEquals(
            ArticleBlockCachePolicy.CacheAction.Miss,
            ArticleBlockCachePolicy.actionFor(ArticleBlockCachePolicy.ParserCompatibleSinceVersion - 1, "{\"blocks\":[]}"),
        )
        assertEquals(ArticleBlockCachePolicy.CacheAction.Miss, ArticleBlockCachePolicy.actionFor(1, "x"))
        assertTrue(ArticleBlockCachePolicy.ParserCompatibleSinceVersion <= ARTICLE_BLOCK_CACHE_VERSION)
    }

    @Test
    fun `blank content is miss regardless of version`() {
        assertEquals(ArticleBlockCachePolicy.CacheAction.Miss, ArticleBlockCachePolicy.actionFor(ARTICLE_BLOCK_CACHE_VERSION, ""))
        assertEquals(ArticleBlockCachePolicy.CacheAction.Miss, ArticleBlockCachePolicy.actionFor(ARTICLE_BLOCK_CACHE_VERSION, null))
        assertEquals(ArticleBlockCachePolicy.CacheAction.Miss, ArticleBlockCachePolicy.actionFor(3, null))
    }

    @Test
    fun `isReadable follows policy action`() {
        assertTrue(ArticleBlockCachePolicy.isReadable(ARTICLE_BLOCK_CACHE_VERSION, "{}"))
        assertTrue(ArticleBlockCachePolicy.isReadable(ArticleBlockCachePolicy.ParserCompatibleSinceVersion, "{}"))
        assertFalse(ArticleBlockCachePolicy.isReadable(ArticleBlockCachePolicy.ParserCompatibleSinceVersion - 1, "{}"))
        assertFalse(ArticleBlockCachePolicy.isReadable(ARTICLE_BLOCK_CACHE_VERSION, ""))
        assertFalse(ArticleBlockCachePolicy.isReadable(ARTICLE_BLOCK_CACHE_VERSION, null))
    }

    @Test
    fun `stale full text with complete backup reparses locally`() {
        val stale = ArticleBlockCacheEntry(
            blockJson = "{\"blocks\":[]}",
            blockVersion = ArticleBlockCachePolicy.ParserCompatibleSinceVersion - 1,
            rawContentBackup = "<html><body><p>正文</p></body></html>",
            isFullTextVersion = true,
        )
        assertTrue(ArticleBlockCachePolicy.canReparseFromBackup(stale))
    }

    @Test
    fun `truncated or missing backup still refetches`() {
        val stale = ArticleBlockCacheEntry(
            blockJson = "{\"blocks\":[]}",
            blockVersion = ArticleBlockCachePolicy.ParserCompatibleSinceVersion - 1,
            isFullTextVersion = true,
        )
        val truncated = "x".repeat(FeedCacheItemsPersistence.MAX_FEED_DESCRIPTION_HTML_CHARS)
        assertFalse(ArticleBlockCachePolicy.canReparseFromBackup(stale.copy(rawContentBackup = truncated)))
        assertFalse(ArticleBlockCachePolicy.canReparseFromBackup(stale.copy(rawContentBackup = null)))
        assertFalse(ArticleBlockCachePolicy.canReparseFromBackup(stale.copy(rawContentBackup = " ")))
    }

    @Test
    fun `readable or summary entries are not reparsed`() {
        val current = ArticleBlockCacheEntry(
            blockJson = "{\"blocks\":[]}",
            blockVersion = ARTICLE_BLOCK_CACHE_VERSION,
            rawContentBackup = "<p>x</p>",
            isFullTextVersion = true,
        )
        assertFalse(ArticleBlockCachePolicy.canReparseFromBackup(current))
        val summary = current.copy(blockVersion = ArticleBlockCachePolicy.ParserCompatibleSinceVersion - 1, isFullTextVersion = false)
        assertFalse(ArticleBlockCachePolicy.canReparseFromBackup(summary))
    }

    @Test
    fun `open path reparses backup before network`() {
        val file = KotlinAst.parseMain("data/article/ArticleContentEngine.kt")
        val calls = KotlinAst.collect<KtCallExpression>(KotlinAst.function(file, "fetchAndMergeFullTextIfNeeded"))
        fun offsetOf(name: String) = calls.firstOrNull { it.calleeExpression?.text == name }?.textOffset ?: -1
        val reparse = offsetOf("reparseFromBackup")
        val network = offsetOf("fetchFullTextFromNetworkAttempt")
        assertTrue("打开补全文须先本地重解析再联网", reparse in 0 until network)
    }

    /** 读点自比版本号会绕过解析兼容门槛（旧解析器抽的正文被当成可读），版本比较只许在策略里做。 */
    @Test
    fun `block version is only compared inside policy`() {
        val comparisons = setOf(KtTokens.LT, KtTokens.LTEQ, KtTokens.GT, KtTokens.GTEQ, KtTokens.EQEQ, KtTokens.EXCLEQ)
        val versionNames = setOf("blockVersion", "ARTICLE_BLOCK_CACHE_VERSION")
        val offenders = KotlinAst.mainFiles()
            .filterKeys { !it.endsWith("data/article/ArticleBlockCachePolicy.kt") }
            .flatMap { (path, file) ->
                KotlinAst.collect<KtBinaryExpression>(file)
                    .filter { it.operationToken in comparisons }
                    .filter { expr ->
                        KotlinAst.collect<KtNameReferenceExpression>(expr).any { it.getReferencedName() in versionNames }
                    }
                    .map { "$path: ${it.text}" }
            }
        assertTrue("正文缓存版本比较须走 ArticleBlockCachePolicy：$offenders", offenders.isEmpty())
    }

    @Test
    fun `engine routes through central policy`() {
        val src = SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/data/article/ArticleContentEngine.kt").readCode()
        assertTrue(
            "ArticleContentEngine 命中判定须走 ArticleBlockCachePolicy",
            src.hasCode("ArticleBlockCachePolicy.actionFor"),
        )
        assertTrue(
            "迁移路径须升级重存（saveArticleBlockCache）",
            src.hasCode("saveArticleBlockCache"),
        )
    }
}
