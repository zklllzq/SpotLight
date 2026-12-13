package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.ui.article.isRepeatableArticleToast
import com.xmankevin.lightspot.ui.article.isTranslationOrLanguageToast
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeToastDedupTest {

    @Test
    fun dedupState_blocksSameMessageTwice() {
        val dedup = HomeToastDedupState()
        val msg = "已标记为不感兴趣"
        assertTrue(dedup.shouldShow(msg))
        dedup.markShown(msg)
        assertFalse(dedup.shouldShow(msg))
    }

    @Test
    fun dedupState_allowsMessageAgainAfterDifferentMessageShown() {
        val dedup = HomeToastDedupState()
        val first = "已标记为不感兴趣"
        val second = "已移出不感兴趣"
        dedup.markShown(first)
        assertTrue(dedup.shouldShow(second))
        dedup.markShown(second)
        assertTrue(dedup.shouldShow(first))
    }

    @Test
    fun dedupState_sharedBetweenFavoriteAndGeneralChannels() {
        val dedup = HomeToastDedupState()
        val shared = "已加入收藏"
        dedup.markShown(shared)
        assertFalse(dedup.shouldShow(shared))
        assertFalse(shouldShowHomeFeedToastMessage(shared, dedup))
    }

    @Test
    fun shouldShowHomeFeedToastMessage_filtersTranslationToasts() {
        val dedup = HomeToastDedupState()
        assertFalse(shouldShowHomeFeedToastMessage("正在翻译，请稍后", dedup))
        assertFalse(shouldShowHomeFeedToastMessage("已完成翻译", dedup))
        assertFalse(shouldShowHomeFeedToastMessage("翻译模型已部署但加载失败：内存不足", dedup))
    }

    @Test
    fun shouldShowHomeFeedToastMessage_allowsGeneralToastWhenNotFiltered() {
        val dedup = HomeToastDedupState()
        assertTrue(shouldShowHomeFeedToastMessage("未找到新的 AI 搜索结果", dedup))
    }

    @Test
    fun isTranslationOrLanguageToast_matchesHomeScreenAllowlist() {
        val pdf = "这份 PDF 没有可识别的文字，不支持翻译"
        assertTrue(isTranslationOrLanguageToast(pdf))
        assertFalse(shouldShowHomeFeedToastMessage(pdf, HomeToastDedupState()))
        assertTrue(isTranslationOrLanguageToast("当前内容语言与系统语言一致"))
        assertTrue(isTranslationOrLanguageToast("请先在设置中部署翻译模型"))
        assertFalse(isTranslationOrLanguageToast("已标记为不感兴趣"))
        assertTrue(isRepeatableArticleToast(pdf))
        assertFalse(isRepeatableArticleToast("已完成翻译"))
    }
}
