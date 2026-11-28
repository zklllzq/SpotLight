package com.xmankevin.lightspot.data.insight

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard

import com.xmankevin.lightspot.data.llm.favoritesummary.looksLikeFavoriteTag
import com.xmankevin.lightspot.data.llm.translate.ContentOutputGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

import com.xmankevin.lightspot.data.insight.article.FAVORITE_ONE_LINE_SUMMARY_MAX_CHARS
import com.xmankevin.lightspot.data.insight.article.FAVORITE_ONE_LINE_SUMMARY_MIN_CHARS
import com.xmankevin.lightspot.data.insight.favorite.FavoriteTagCharset
import com.xmankevin.lightspot.data.insight.favorite.filterFavoriteTagsExcludingHidden
class FavoriteTagCharsetTest {

    @Test
    fun slashIsIllegalRawButGuardSanitizesBeforeAccept() {
        assertTrue(FavoriteTagCharset.containsIllegal("科技/AI"))
        assertFalse(looksLikeFavoriteTag("科技/AI"))
        // 校验入口先 sanitize：去掉斜杠后仍可入库，避免云端偶发带 / 的标签整单失败
        val guard = ContentOutputGuard.validateFavoriteTagsOnly(listOf("科技/AI"))
        assertTrue(guard.isSuccess)
        assertEquals(listOf("科技AI"), guard.getOrNull())
    }

    @Test
    fun backslashAndOtherPunctAreSanitizedByGuard() {
        assertTrue(FavoriteTagCharset.containsIllegal("科技\\AI"))
        assertFalse(looksLikeFavoriteTag("科技\\AI"))
        assertTrue(ContentOutputGuard.validateFavoriteTagsOnly(listOf("科技\\AI")).isSuccess)
        assertEquals(listOf("科技AI"), ContentOutputGuard.validateFavoriteTagsOnly(listOf("科技\\AI")).getOrNull())
        assertTrue(FavoriteTagCharset.containsIllegal("芯片_2026"))
        assertEquals(listOf("科技AI"), FavoriteTagCharset.sanitizeStoredTags(listOf("科技\\AI")))
        // 清洗后过短（仅剩数字/被剥光）才失败
        assertTrue(ContentOutputGuard.validateFavoriteTagsOnly(listOf("__/")).isFailure)
    }

    @Test
    fun punctuationIsSanitizedByGuardWhenRemainderValid() {
        assertFalse(looksLikeFavoriteTag("你好，世界"))
        val guard = ContentOutputGuard.validateFavoriteTagsOnly(listOf("你好，世界"))
        assertTrue(guard.isSuccess)
        assertEquals(listOf("你好世界"), guard.getOrNull())
    }

    @Test
    fun sanitizeStripsSlashAndKeepsLegal() {
        assertEquals(listOf("科技AI", "芯片"), FavoriteTagCharset.sanitizeStoredTags(listOf("科技/AI", "芯片")))
    }

    @Test
    fun sanitizeStripsSpacesInEnglishPhrases() {
        assertTrue(FavoriteTagCharset.containsIllegal("Android XR"))
        assertEquals(listOf("AndroidXR"), FavoriteTagCharset.sanitizeStoredTags(listOf("Android XR")))
        assertEquals(
            listOf("AndroidXR", "实时翻译"),
            filterFavoriteTagsExcludingHidden(listOf("Android XR", "实时翻译"), emptySet()),
        )
    }

    @Test
    fun shortSummaryUnderMinCharsStillAccepted() {
        val short = "这是一句不足一百字但仍可收下的收藏总结。"
        assertTrue(short.length < FAVORITE_ONE_LINE_SUMMARY_MIN_CHARS)
        val result = ContentOutputGuard.validateFavoriteSummaryResult(short, listOf("芯片"), "另一篇标题")
        assertTrue(result.isSuccess)
    }

    @Test
    fun promptSourcesMentionMinAndMaxRange() {
        val runner = locate("FavoriteSummaryRunner.kt", "data/llm/favoritesummary")
        assertTrue(runner.hasCode("FAVORITE_ONE_LINE_SUMMARY_MIN_CHARS"))
        assertTrue(runner.hasCode("FAVORITE_ONE_LINE_SUMMARY_MAX_CHARS"))
        assertFalse("不得缩短 LLM 正文", runner.hasCode("finalInput.take("))
    }

    @Test
    fun maxCharsStaysTwoHundred() {
        assertEquals(200, FAVORITE_ONE_LINE_SUMMARY_MAX_CHARS)
        assertEquals(100, FAVORITE_ONE_LINE_SUMMARY_MIN_CHARS)
    }

    private fun locate(name: String, sub: String): String = listOf(
        SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/$sub/$name"),
        File("../app/src/main/java/com/xmankevin/lightspot/$sub/$name"),
    ).firstOrNull { it.isFile }?.readCode() ?: error("找不到 $name")
}
