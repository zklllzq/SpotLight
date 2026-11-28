package com.xmankevin.lightspot.ui.article

import com.xmankevin.lightspot.data.article.ArticleEnterIdleCommitGate

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleEnterIdleCommitGateTest {

    @Test
    fun `关闭中不应提交 merge`() {
        assertFalse(
            ArticleEnterIdleCommitGate.shouldCommitMerge(
                stateLink = "https://example.com/a",
                targetLink = "https://example.com/a",
                isArticleClosing = true,
            ),
        )
    }

    @Test
    fun `换篇后不应提交旧 link merge`() {
        assertFalse(
            ArticleEnterIdleCommitGate.shouldCommitMerge(
                stateLink = "https://example.com/b",
                targetLink = "https://example.com/a",
                isArticleClosing = false,
            ),
        )
    }

    @Test
    fun `进场 idle 且未关闭时应允许 merge`() {
        assertTrue(
            ArticleEnterIdleCommitGate.shouldCommitMerge(
                stateLink = "https://example.com/a",
                targetLink = "https://example.com/a",
                isArticleClosing = false,
            ),
        )
    }
}
