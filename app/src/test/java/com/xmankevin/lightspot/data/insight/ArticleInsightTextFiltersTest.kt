package com.xmankevin.lightspot.data.insight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.insight.article.ARTICLE_INSIGHT_JSON_MAX_NEW_TOKENS
import com.xmankevin.lightspot.data.insight.article.ARTICLE_INSIGHT_NARRATIVE_MAX_CHARS
import com.xmankevin.lightspot.data.insight.article.FAVORITE_ONE_LINE_SUMMARY_MAX_CHARS
import com.xmankevin.lightspot.data.insight.article.FAVORITE_ONE_LINE_SUMMARY_MAX_NEW_TOKENS
import com.xmankevin.lightspot.data.insight.article.INSIGHT_DISPLAY_MAX_NON_TAG_CHARS
import com.xmankevin.lightspot.data.insight.article.buildFeedAiPreviewPlainText
import com.xmankevin.lightspot.data.insight.article.buildFusedInsightNarrative
import com.xmankevin.lightspot.data.insight.article.hasUnbalancedInsightLineQuotes
import com.xmankevin.lightspot.data.insight.article.isChangeSummaryQuotedFragmentGarbage
import com.xmankevin.lightspot.data.insight.article.isInsightArtifactLine
import com.xmankevin.lightspot.data.insight.article.isLowQualityInsightKeyPointLine
import com.xmankevin.lightspot.data.insight.article.limitInsightTextLinesToMaxChars
import com.xmankevin.lightspot.data.insight.article.looksLikePlausibleCompleteEnglishKeyPoint
import com.xmankevin.lightspot.data.insight.article.sanitizeInsightNarrativeForDisplay
import com.xmankevin.lightspot.data.insight.article.shouldDisplayArticleInsightRelevanceReason
import com.xmankevin.lightspot.data.insight.article.shouldSuppressChangeSummaryLine
import com.xmankevin.lightspot.data.insight.article.shouldSuppressGenericRelevanceReason
import com.xmankevin.lightspot.data.insight.article.shouldSuppressWeakRelevanceReason
class ArticleInsightTextFiltersTest {

    @Test
    fun buildFusedInsightNarrative_blendsAvailableSignalsIntoNarrativeBody() {
        val narrative = buildFusedInsightNarrative(
            narrativeBody = "英伟达把下一代推理芯片发布时间提前，云厂商采购节奏也随之上修，短期内算力链条情绪继续偏强。",
            quickConclusion = "英伟达把下一代推理芯片发布时间提前",
            relevanceReason = "延续你昨天读过的英伟达与算力链条",
            changeSummary = "相比上周，厂商下单预期进一步前移",
            estimatedReadMinutes = 4,
            suitableFor = "深读",
            relevanceAnchorTagToTopic = mapOf("英伟达" to "AI芯片"),
            relevanceAnchorCustomTopics = setOf("算力链条"),
        )

        assertTrue(narrative.contains("英伟达把下一代推理芯片发布时间提前"))
        assertTrue(narrative.contains("延续你昨天读过的英伟达与算力链条"))
        assertTrue(narrative.contains("相比上周，厂商下单预期进一步前移"))
        assertTrue(narrative.contains("预计需要4分钟"))
        assertFalse(narrative.contains("\n"))
        assertFalse(narrative.contains("可信度："))
        assertFalse(narrative.contains("阅读成本："))
    }

    @Test
    fun buildFusedInsightNarrative_skipsGenericOrEmptySignals() {
        val narrative = buildFusedInsightNarrative(
            narrativeBody = "美元走强，风险资产承压。",
            quickConclusion = "美元走强，风险资产承压",
            relevanceReason = "与你最近关注的主题相关",
            changeSummary = "暂无明显变化",
            estimatedReadMinutes = 0,
            suitableFor = "",
        )

        assertTrue(narrative.contains("美元走强，风险资产承压"))
        assertFalse(narrative.contains("与你最近关注的主题相关"))
        assertFalse(narrative.contains("暂无明显变化"))
        assertFalse(narrative.contains("分钟"))
    }

    @Test
    fun buildFeedAiPreviewPlainText_blendsSignalsNaturallyWhenTheyCarryInformation() {
        val preview = buildFeedAiPreviewPlainText(
            quickConclusion = "英伟达把下一代推理芯片发布时间提前",
            relevanceReason = "延续你昨天读过的英伟达与算力链条",
            changeSummary = "相比上周，厂商下单预期进一步前移",
            relevanceAnchorTagToTopic = mapOf("英伟达" to "AI芯片"),
            relevanceAnchorCustomTopics = setOf("算力链条"),
        )

        assertTrue(preview.contains("英伟达把下一代推理芯片发布时间提前"))
        assertTrue(preview.contains("延续你昨天读过的英伟达与算力链条"))
        assertTrue(preview.contains("相比上周，厂商下单预期进一步前移"))
        assertFalse(preview.contains("预计需要"))
        assertFalse(preview.contains("更适合"))
        assertFalse(preview.contains("\n"))
        assertFalse(preview.contains("可信度："))
        assertFalse(preview.contains("阅读成本："))
    }

    @Test
    fun buildFeedAiPreviewPlainText_skipsEmptyAndGenericParts() {
        val preview = buildFeedAiPreviewPlainText(
            quickConclusion = "美元走强，风险资产承压",
            relevanceReason = "与你最近关注的主题相关",
            changeSummary = "暂无明显变化",
        )

        assertTrue(preview.contains("美元走强，风险资产承压"))
        assertFalse(preview.contains("与你最近关注的主题相关"))
        assertFalse(preview.contains("暂无明显变化"))
        assertFalse(preview.contains("分钟"))
    }

    @Test
    fun buildFeedAiPreviewPlainText_truncatesToMaxNonTagChars() {
        val long = "测".repeat(120)
        val preview = buildFeedAiPreviewPlainText(
            quickConclusion = long,
            relevanceReason = null,
            changeSummary = null,
        )
        assertEquals(INSIGHT_DISPLAY_MAX_NON_TAG_CHARS, preview.length)
        assertTrue(preview.endsWith("⋯"))
    }

    @Test
    fun limitInsightTextLinesToMaxChars_accumulatesAcrossLines() {
        val lines = listOf("一二三四五六七八九十".repeat(3), "尾句")
        val limited = limitInsightTextLinesToMaxChars(lines, maxChars = 30)
        assertTrue(limited.joinToString("").length <= 30)
    }

    @Test
    fun buildFusedInsightNarrative_suppressesGarbageChangeSummaryBoilerplate() {
        val narrative = buildFusedInsightNarrative(
            narrativeBody = "锂电池回收政策要点。",
            quickConclusion = "锂电池回收政策要点",
            relevanceReason = null,
            changeSummary = "相较列表里《麦当劳》，补充「日消息」变化。",
            estimatedReadMinutes = 2,
            suitableFor = "快速浏览",
        )
        assertTrue(narrative.contains("锂电池回收政策要点"))
        assertFalse(narrative.contains("相较列表"))
        assertFalse(narrative.contains("麦当劳"))
    }

    @Test
    fun shouldSuppressChangeSummaryLine_flagsDoubleGuillemet() {
        assertTrue(
            shouldSuppressChangeSummaryLine("相较列表里《《阿凡达》》，补充「现汇率约合」变化。"),
        )
    }

    @Test
    fun isChangeSummaryQuotedFragmentGarbage_flagsBoilerplateAndDisplayMarkers() {
        assertTrue(isChangeSummaryQuotedFragmentGarbage("日消息"))
        assertTrue(isChangeSummaryQuotedFragmentGarbage("以上"))
        assertTrue(isChangeSummaryQuotedFragmentGarbage("OLED"))
        assertFalse(isChangeSummaryQuotedFragmentGarbage("厂商下单预期进一步前移"))
    }

    @Test
    fun shouldSuppressGenericRelevanceReason_flagsHitYourFollowTemplate() {
        assertTrue(shouldSuppressGenericRelevanceReason("命中你关注主题「AI芯片」（共5项）"))
    }

    @Test
    fun shouldSuppressWeakRelevanceReason_flagsHedging() {
        assertTrue(shouldSuppressWeakRelevanceReason("与算力主题弱相关，可作背景参考。"))
        assertFalse(shouldSuppressWeakRelevanceReason("延续你关注的英伟达与算力链条主线。"))
    }

    @Test
    fun shouldDisplayArticleInsightRelevanceReason_requiresConfiguredAnchor() {
        val tag = mapOf("英伟达" to "AI芯片")
        val topics = setOf("算力链条")
        assertTrue(
            shouldDisplayArticleInsightRelevanceReason("延续你昨天读过的英伟达与算力链条", tag, topics),
        )
        assertFalse(
            shouldDisplayArticleInsightRelevanceReason("与你近期阅读兴趣略有交集", tag, topics),
        )
        assertFalse(
            shouldDisplayArticleInsightRelevanceReason("延续你昨天读过的英伟达与算力链条", emptyMap(), emptySet()),
        )
    }

    @Test
    fun sanitizeInsightNarrativeForDisplay_extractsNarrativeFromEmbeddedJsonObject() {
        val raw = """{"narrativeBody":"凯迪拉克推出全新车色","quickConclusion":"车讯"}"""
        assertEquals("凯迪拉克推出全新车色", sanitizeInsightNarrativeForDisplay(raw))
    }

    @Test
    fun sanitizeInsightNarrativeForDisplay_stripsMarkdownFencePrefix() {
        val raw = "```json\n{\"narrativeBody\":\"正文一句。\"}\n```"
        assertEquals("正文一句。", sanitizeInsightNarrativeForDisplay(raw))
    }

    @Test
    fun sanitizeInsightNarrativeForDisplay_recoversFromSmartQuotesAndTrailingFields() {
        val raw = "{\u201cnarrativeBody\u201d:\u201c本周M4 Mac mini 首次缺货。\u201d,\u201cestimatedReadMinutes\u201d:2}"
        val out = sanitizeInsightNarrativeForDisplay(raw)
        assertEquals("本周M4 Mac mini 首次缺货。", out)
    }

    @Test
    fun isLowQualityInsightKeyPointLine_flagsTruncatedEnglish() {
        assertTrue(isLowQualityInsightKeyPointLine("""After several tests of unusual "nest"""))
        assertTrue(
            isLowQualityInsightKeyPointLine(
                "After several tests of unusual “nest。",
            ),
        )
        assertTrue(
            isLowQualityInsightKeyPointLine(
                "US Space Command: Russia is now oper。",
            ),
        )
    }

    @Test
    fun isInsightArtifactLine_flagsContentLengthOnlyJson() {
        assertTrue(isInsightArtifactLine("""{"contentLength": 76}"""))
        assertTrue(isInsightArtifactLine("""{"contentLength": 76, "estimatedReadMinutes": 2}"""))
    }

    @Test
    fun hasUnbalancedInsightLineQuotes_detectsUnclosedAsciiOrCurly() {
        assertTrue(hasUnbalancedInsightLineQuotes("""He said "only open"""))
        assertTrue(hasUnbalancedInsightLineQuotes("He said \u201copen"))
    }

    @Test
    fun isLowQualityInsightKeyPointLine_allowsDecentChinesePoint() {
        assertFalse(
            isLowQualityInsightKeyPointLine(
                "英伟达将下一代芯片日程前移，云厂商加单预期上修。",
            ),
        )
    }

    @Test
    fun looksLikePlausibleCompleteEnglishKeyPoint_acceptsFullSentenceWithPeriod() {
        assertTrue(
            looksLikePlausibleCompleteEnglishKeyPoint(
                "The Federal Reserve held rates steady while signaling a slower path for future cuts.",
            ),
        )
    }

    @Test
    fun isLowQualityInsightKeyPointLine_keepsPlausibleCompleteEnglish() {
        assertFalse(
            isLowQualityInsightKeyPointLine(
                "The company announced a new line of products that will ship in the second quarter.",
            ),
        )
    }

    @Test
    fun generationLengthTargets_narrativeAndFavoriteSummaryAlignedAt200() {
        assertEquals(200, ARTICLE_INSIGHT_NARRATIVE_MAX_CHARS)
        assertEquals(ARTICLE_INSIGHT_NARRATIVE_MAX_CHARS, FAVORITE_ONE_LINE_SUMMARY_MAX_CHARS)
        assertTrue(FAVORITE_ONE_LINE_SUMMARY_MAX_NEW_TOKENS >= FAVORITE_ONE_LINE_SUMMARY_MAX_CHARS)
        assertTrue(ARTICLE_INSIGHT_JSON_MAX_NEW_TOKENS >= ARTICLE_INSIGHT_NARRATIVE_MAX_CHARS)
    }

    @Test
    fun isInsightArtifactLine_flagsJsonMarkdownLeakage() {
        assertTrue(isInsightArtifactLine("```json"))
        assertTrue(isInsightArtifactLine("```json。"))
        assertTrue(isInsightArtifactLine("{"))
        assertTrue(isInsightArtifactLine(""" "narrativeBody": "凯迪拉克 XT5 于4月3日"""))
        assertFalse(isInsightArtifactLine("凯迪拉克 XT5 于4月3日晚推出全新车色。"))
    }
}
