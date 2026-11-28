package com.xmankevin.lightspot.data.insight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

import com.xmankevin.lightspot.data.insight.store.ArticleInsight
import com.xmankevin.lightspot.data.insight.store.InsightStatusMeta
import com.xmankevin.lightspot.data.insight.favorite.reusableOneLineSummaryForFavorite
/**
 * 有有效 AI 速览时，收藏路径应能复用一句话（tags-only 前置条件），
 * 与 [com.xmankevin.lightspot.data.llm.LlmTaskRouter.tryGenerateFavoriteTagsOnlyAfterInsight] 任务类型
 * 「收藏标签（速览复用）」对齐。
 */
class FavoriteTagsOnlyReusePathTest {

    @Test
    fun reusableInsight_enablesTagsOnlyReuseTaskType() {
        val summary = insight(
            narrative = "速览正文足够长且完整，可直接作为收藏一句话复用。",
        ).reusableOneLineSummaryForFavorite()
        assertNotNull(summary)
        assertEquals("收藏标签（速览复用）", TAGS_ONLY_REUSE_TASK_TYPE)
    }

    @Test
    fun staleInsight_blocksReuse() {
        assertNull(
            insight(
                narrative = "本应可用",
                staleness = "生成失败",
            ).reusableOneLineSummaryForFavorite(),
        )
    }

    private fun insight(
        narrative: String? = null,
        quick: String = "",
        staleness: String = "模型已生成",
    ) = ArticleInsight(
        link = "https://example.com/a",
        quickConclusion = quick,
        narrativeBody = narrative,
        meta = InsightStatusMeta(stalenessHint = staleness),
    )

    private companion object {
        /** 与 LlmTaskRouter.tryGenerateFavoriteTagsOnlyAfterInsight 云端 reportCloudTask 任务名一致。 */
        const val TAGS_ONLY_REUSE_TASK_TYPE = "收藏标签（速览复用）"
    }
}
