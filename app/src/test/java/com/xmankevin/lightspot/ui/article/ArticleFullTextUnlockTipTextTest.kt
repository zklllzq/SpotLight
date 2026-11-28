package com.xmankevin.lightspot.ui.article

import org.junit.Assert.assertEquals
import org.junit.Test

class ArticleFullTextUnlockTipTextTest {

    @Test
    fun remainingBudget_reportsCountdown() {
        assertEquals("正在通过源站验证并加载全文，预计还需 58 秒", articleFullTextUnlockTipText(58))
    }

    @Test
    fun lastSecond_stillReportsCountdown() {
        assertEquals("正在通过源站验证并加载全文，预计还需 1 秒", articleFullTextUnlockTipText(1))
    }

    @Test
    fun budgetExhausted_dropsCountdown() {
        val expected = "正在通过源站验证并加载全文，请稍候"
        assertEquals(expected, articleFullTextUnlockTipText(0))
        assertEquals(expected, articleFullTextUnlockTipText(-3))
    }

    @Test
    fun clientRender_usesRenderWording_notSourceVerification() {
        assertEquals("正在渲染原网页并加载全文，预计还需 20 秒", articleFullTextUnlockTipText(20, clientRender = true))
        assertEquals("正在渲染原网页并加载全文，请稍候", articleFullTextUnlockTipText(0, clientRender = true))
    }
}
