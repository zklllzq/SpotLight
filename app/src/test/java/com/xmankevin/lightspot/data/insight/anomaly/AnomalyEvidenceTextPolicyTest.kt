package com.xmankevin.lightspot.data.insight.anomaly

import com.xmankevin.lightspot.data.remote.websearch.WebSearchResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AnomalyEvidenceTextPolicyTest {
    @Test
    fun queryUsesTheArticleNotTheGenericReversalLabel() {
        val query = AnomalySearchQueryPolicy.fromEvidenceTitles(
            listOf("Anthropic 数学家澄清 Claude 证明黎曼猜想争议"),
        )
        assertTrue(query.contains("Anthropic"))
        assertTrue(query.contains("Claude"))
        assertFalse(query.contains("本批出现结论反转信号"))
    }

    @Test
    fun stockSnippetDoesNotMatchTheArticleQuery() {
        val query = AnomalySearchQueryPolicy.fromEvidenceTitles(
            listOf("Anthropic 数学家澄清 Claude 证明黎曼猜想争议"),
        )
        val stock = WebSearchResult(
            title = "很多人抄底抄在半山腰，却不知道趋势反转需要确认信号.163.com",
            url = "https://www.163.com/a",
            snippet = "2026-06-04 和讯黄蓓",
        )
        assertFalse(AnomalyEvidenceTextPolicy.matches(query, stock))
    }

    @Test
    fun reversalQueryUsesTheLongClauseNotOnlyTheShortTail() {
        val query = AnomalySearchQueryPolicy.fromEvidenceTitles(
            listOf("阿里加速转向国产算力的核心逻辑，被严重误读了"),
        )
        assertTrue(query.contains("阿里加速转向国产"))
        assertTrue(query.contains("算力的核心逻辑"))
        assertFalse(query == "被严重误读了")
    }

    @Test
    fun hashMarkedSnippetKeepsTheTitleAfterTheMark() {
        val raw = "2026 11/27 10:24:34 来源：微言教育微信公众号 # 新版九年级教材有多处错误？"
        assertEquals(
            "新版九年级教材有多处错误？",
            AnomalyEvidenceTextPolicy.displayTitle(raw),
        )
        assertNull(AnomalyEvidenceTextPolicy.displaySummary(raw, "新版九年级教材有多处错误？"))
        assertEquals(
            "新版九年级教材有多处错误？",
            AnomalyEvidenceTextPolicy.displaySummary(raw, "另一条标题"),
        )
    }

    @Test
    fun languageNameHashIsNotASectionMark() {
        assertEquals("C# 14 正式发布新特性", AnomalyEvidenceTextPolicy.displayTitle("C# 14 正式发布新特性"))
    }

    @Test
    fun dropsBrokenSnippetAndStripsGluedHost() {
        assertNull(AnomalyEvidenceTextPolicy.displayTitle("今天datetime: 2026-11-23T20:14:00+08:00.今天收盘"))
        assertEquals(
            "很多人抄底抄在半山腰，却不知道趋势反转需要确认信号",
            AnomalyEvidenceTextPolicy.displayTitle("很多人抄底抄在半山腰，却不知道趋势反转需要确认信号.163.com"),
        )
    }

    @Test
    fun newspaperTitleDropsBylineAndBodyGlue() {
        assertEquals(
            "涉及商业秘密还要过“脱密关”",
            AnomalyEvidenceTextPolicy.displayTitle(
                "涉及商业秘密还要过“脱密关” □ 本报记者 刘中全 办案法官商淼告诉记者",
            ),
        )
        assertEquals(
            "涉及商业秘密还要过“脱密关”",
            AnomalyEvidenceTextPolicy.displayTitle("涉及商业秘密还要过“脱密关” 本报记者 刘中全"),
        )
        assertEquals(
            "记者节当天多家报社推出特刊",
            AnomalyEvidenceTextPolicy.displayTitle("记者节当天多家报社推出特刊"),
        )
    }

    @Test
    fun bylineNeedsARealReporterNotJustASymbol() {
        listOf(
            "iPhone 18 系列 ■ 发布会全程回顾",
            "多家厂商参会 ● 记者会内容整理",
            "优秀新闻工作者 记者节特别报道",
        ).forEach { assertEquals(it, AnomalyEvidenceTextPolicy.withoutBylineTail(it)) }
        assertEquals(
            "多地推进老旧小区改造",
            AnomalyEvidenceTextPolicy.withoutBylineTail("多地推进老旧小区改造 □ 法治日报全媒体记者 张三 近日"),
        )
    }

    @Test
    fun snippetThatIsTitlePlusBylineStillKeepsItsCard() {
        val title = "涉及商业秘密还要过“脱密关”"
        assertEquals(title, AnomalyEvidenceTextPolicy.displaySummary("$title □ 本报记者 刘中全 办案法官告诉记者，", title))
        assertNull(AnomalyEvidenceTextPolicy.displaySummary(title, title))
    }
}
