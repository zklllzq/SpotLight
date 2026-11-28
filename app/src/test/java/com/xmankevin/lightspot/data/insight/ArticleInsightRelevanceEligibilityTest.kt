package com.xmankevin.lightspot.data.insight

import com.xmankevin.lightspot.data.model.FeedItem
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.insight.store.articleInsightRelevanceEligibleForDisplay
class ArticleInsightRelevanceEligibilityTest {

    private fun item(title: String, description: String = "") = FeedItem(
        title = title,
        link = "https://example.com/t",
        description = description,
        pubDate = "Thu, 02 Apr 2026 10:00:00 +0800",
        source = "s",
    )

    @Test
    fun eligibility_requiresStrongEnoughLiteralMatch() {
        val tagToTopic = mapOf("英伟达" to "AI芯片", "索尼" to "消费电子")
        val custom = setOf("算力链条")
        assertTrue(
            articleInsightRelevanceEligibleForDisplay(
                item("英伟达发布新卡", "算力与云厂商"),
                tagToTopic,
                custom,
            ),
        )
        assertTrue(
            articleInsightRelevanceEligibleForDisplay(
                item("索尼与英伟达合作", ""),
                tagToTopic,
                custom,
            ),
        )
        assertFalse(
            articleInsightRelevanceEligibleForDisplay(
                item("索尼耳机新品", ""),
                tagToTopic,
                custom,
            ),
        )
    }

    @Test
    fun genericHit_doesNotQualify() {
        val tagToTopic = mapOf("科技" to "泛主题")
        assertFalse(
            articleInsightRelevanceEligibleForDisplay(
                item("科技行业动态", "公司发布财报"),
                tagToTopic,
                emptySet(),
            ),
        )
    }
}
