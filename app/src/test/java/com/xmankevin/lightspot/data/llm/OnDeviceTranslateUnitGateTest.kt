package com.xmankevin.lightspot.data.llm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.llm.translate.OnDeviceTranslateUnitGate
class OnDeviceTranslateUnitGateTest {

    @Test
    fun blankSource_isStructuralKeepNotFailure() {
        assertTrue(OnDeviceTranslateUnitGate.isBlankSource("<p></p>"))
        assertTrue(OnDeviceTranslateUnitGate.isBlankSource("<p>   </p>"))
        assertFalse(OnDeviceTranslateUnitGate.isBlankSource("<p>Hello.</p>"))
        val v = OnDeviceTranslateUnitGate.evaluate("<p></p>", "", isHtml = true)
        assertTrue(v.committed)
        assertEquals("<p></p>", v.text)
    }

    @Test
    fun emptyDest_failsEmpty() {
        val v = OnDeviceTranslateUnitGate.evaluate(
            "<p>The company announced a quarterly profit and outlined its next product cycle.</p>",
            "",
            isHtml = true,
        )
        assertFalse(v.committed)
        assertEquals(OnDeviceTranslateUnitGate.FailReason.EMPTY, v.reason)
    }

    @Test
    fun structure_emptyTagArtifactsAreStripped() {
        val v = OnDeviceTranslateUnitGate.evaluate(
            "<p><strong>Q: Have you played it yourself yet, and how would you rate it?</strong></p>",
            "<p><>问：您亲自玩过它吗？评分如何？</></p>",
            isHtml = true,
        )
        assertTrue(v.committed)
        assertEquals("<p>问：您亲自玩过它吗？评分如何？</p>", v.text)
    }

    @Test
    fun structure_fakeGlossaryTagIsRejected() {
        val v = OnDeviceTranslateUnitGate.evaluate(
            "<p>Mr. Eguchi pointed out that mobile games account for over 80 percent of the market.</p>",
            "<Eguchi>Eguchi</Eguchi>SonyTatsuo 指出手游占据超过八成市场。",
            isHtml = true,
        )
        assertFalse(v.committed)
        assertEquals(OnDeviceTranslateUnitGate.FailReason.STRUCTURE, v.reason)
    }

    @Test
    fun structure_missingOpenOrClosePIsRepaired() {
        assertEquals(
            "<p>这是一段完整的中文译文，覆盖原文全部信息。</p>",
            OnDeviceTranslateUnitGate.sanitizeUnitHtml("这是一段完整的中文译文，覆盖原文全部信息。</p>"),
        )
        assertEquals(
            "<p>这是一段完整的中文译文，覆盖原文全部信息。</p>",
            OnDeviceTranslateUnitGate.sanitizeUnitHtml("<p>这是一段完整的中文译文，覆盖原文全部信息。"),
        )
        assertEquals(
            "<p>一</p><p>二</p>",
            OnDeviceTranslateUnitGate.sanitizeUnitHtml("<p>一</p><p>二</p>"),
        )
    }

    @Test
    fun structure_trailingTextAfterClosePIsRejected() {
        assertNull(OnDeviceTranslateUnitGate.sanitizeUnitHtml("<p>译文</p> 多余尾巴"))
    }

    @Test
    fun structure_trailingGlossarySpanRunIsStripped() {
        assertEquals(
            "<p>译文正文，信息完整覆盖原文所述内容。</p>",
            OnDeviceTranslateUnitGate.sanitizeUnitHtml(
                "<p>译文正文，信息完整覆盖原文所述内容。</p><span>NextFin</span><span>Sony</span>",
            ),
        )
    }

    @Test
    fun structure_interiorEmptyParagraphIsStripped() {
        // 单元=单段：模型多输出的空 <p></p> 是结构回声，剥掉后正文保留
        assertEquals(
            "<p>译文内容完整，覆盖原文所述全部信息。</p>",
            OnDeviceTranslateUnitGate.sanitizeUnitHtml("<p></p><p>译文内容完整，覆盖原文所述全部信息。</p>"),
        )
        assertEquals(
            "<p>一</p><p>二</p>",
            OnDeviceTranslateUnitGate.sanitizeUnitHtml("<p>一</p><p></p><p>二</p>"),
        )
        assertNull(OnDeviceTranslateUnitGate.sanitizeUnitHtml("<p></p>"))
    }

    @Test
    fun copy_englishVerbatimWithGlossarySpansFails() {
        val source = "<p>We recognized the urgency of the moment. Despite a national holiday in Japan at the time, " +
            "we coordinated with global management to secure immediate inventory reallocation.</p>"
        val dest = "<p>We recognized the urgency of the moment. Despite a national holiday in Japan at the time, " +
            "we coordinated with global management to secure immediate inventory reallocation.</p>" +
            "<span>NextFin</span><span>PlayStation</span>"
        val v = OnDeviceTranslateUnitGate.evaluate(source, dest, isHtml = true)
        assertFalse(v.committed)
        assertEquals(OnDeviceTranslateUnitGate.FailReason.COPY, v.reason)
    }

    @Test
    fun coverage_conciseButCompleteTranslationPasses() {
        // 凝练全译：字数比 0.33 低于 0.35，但句数覆盖完整且句读收尾，不得误杀
        val source = "In the call with investors, Comcast co-CEO Michael Cavanagh said he expects " +
            "Roku’s profitability to improve on an annual basis but vary from quarter to quarter."
        val dest = "在与投资者的通话中，康卡斯特联席首席执行官表示，他预计 Roku 的盈利能力将按年改善，但每季度会有波动。"
        val v = OnDeviceTranslateUnitGate.evaluate(source, dest, isHtml = false)
        assertTrue(v.committed)
    }

    @Test
    fun coverage_truncatedMidWordFails() {
        val source = "<p>NextFin News — When Black Myth: Wukong hit shelves, the executive suite at " +
            "Sony Group’s global headquarters repeatedly echoed a single word: “Phenomenal!”</p>"
        val dest = "<p>NextFin 新闻——当《黑神话：悟空》上架时，索尼集团全球总部高管层里反复回</p>"
        val v = OnDeviceTranslateUnitGate.evaluate(source, dest, isHtml = true)
        assertFalse(v.committed)
        assertEquals(OnDeviceTranslateUnitGate.FailReason.COVERAGE, v.reason)
    }

    @Test
    fun coverage_cjkSourceDroppedSentenceFails() {
        // 两句原文只译一句：过质量门（不算极端短），但句数缺失且字数不足 → 覆盖门判废
        val source = "<p>本文作者为钛媒体专栏作者。本文经授权发布，转载请注明出处。</p>"
        val dest = "<p>钛媒体专栏。</p>"
        val v = OnDeviceTranslateUnitGate.evaluate(source, dest, isHtml = true)
        assertFalse(v.committed)
        assertEquals(OnDeviceTranslateUnitGate.FailReason.COVERAGE, v.reason)
    }

    @Test
    fun quality_runawayChineseExpansionFails() {
        val source = "In the call with investors, Comcast co-CEO Michael Cavanagh said he expects " +
            "Roku’s profitability to improve on an annual basis but vary from quarter to quarter."
        val runaway = "<p>在与投资者的通话中，康卡斯特联席首席执行官表示，他预计 Roku 的盈利能力将按年改善，但每季度会有波动。" +
            "在财报电话会议上，John A.Stankey 指出整体利润率面临挑战。" +
            "此外，流媒体服务虽然用户数量稳步上升，但其单位经济效益仍受高价内容投入的影响较大。" +
            "未来，公司计划通过优化成本结构来提升长期盈利表现。</p>"
        val v = OnDeviceTranslateUnitGate.evaluate("<p>$source</p>", runaway, isHtml = true)
        assertFalse(v.committed)
        assertEquals(OnDeviceTranslateUnitGate.FailReason.QUALITY, v.reason)
    }

    @Test
    fun blankSource_nbspParagraphIsBlank() {
        assertTrue(OnDeviceTranslateUnitGate.isBlankSource("<p>&nbsp;</p>"))
        assertTrue(OnDeviceTranslateUnitGate.isBlankSource("<p>\u00A0</p>"))
    }

    @Test
    fun language_englishParaphraseFails() {
        val source = "<p>I knew Japanese players were familiar with Journey to the West, but I wondered about " +
            "Western audiences. Those doubts evaporated when friends in the U.S. and Germany told me " +
            "they were eagerly playing it. That gave us confidence.</p>"
        val dest = "<p>I knew the Japanese players were already familiar with Journey to the West, but I " +
            "wondered whether Western audiences would understand. Those doubts disappeared when friends " +
            "in America and Germany told me they were eagerly playing it.</p>"
        val v = OnDeviceTranslateUnitGate.evaluate(source, dest, isHtml = true)
        assertFalse(v.committed)
        assertEquals(OnDeviceTranslateUnitGate.FailReason.LANGUAGE, v.reason)
    }

    @Test
    fun language_spaceStrippedBrokenEchoFails() {
        val source = "<p><strong>Tatsuo Eguchi:</strong> Traditional hardware cycles saw declines after four " +
            "years, but the PlayStation 5’s trajectory was altered by initial supply chain constraints " +
            "during the pandemic.</p>"
        val dest = "<p><strong>Tatsuo</strong>: " +
            "Traditionalhardwarecyclessawdeclinesafterfouryears,butthePlayStationtrajectorywasaltered" +
            "byinitialsupplychainconstraintsduringthepandemic.</p>"
        val v = OnDeviceTranslateUnitGate.evaluate(source, dest, isHtml = true)
        assertFalse(v.committed)
        assertEquals(OnDeviceTranslateUnitGate.FailReason.LANGUAGE, v.reason)
    }

    @Test
    fun language_shortLatinHeadingPasses() {
        val v = OnDeviceTranslateUnitGate.evaluate("<p>LMDh</p>", "<p>LMDh</p>", isHtml = true)
        assertTrue(v.committed)
    }

    @Test
    fun coverage_mergedSentencesCompleteTranslationPasses() {
        // 两句英文并成一句中文是合法译法：句读收尾 + 字数不低于阈值 60% → 不误杀
        val source = "<p>Despite initial worries over whether Western audiences would grasp a story rooted " +
            "in Chinese mythology, international reception proved overwhelmingly positive. Players across " +
            "Europe and North America embraced the game.</p>"
        val dest = "<p>尽管最初有人担心西方玩家能否理解植根于中国神话的故事，但国际反响极为积极，欧美玩家纷纷接受了这款游戏。</p>"
        val v = OnDeviceTranslateUnitGate.evaluate(source, dest, isHtml = true)
        assertTrue(v.committed)
    }

    @Test
    fun quality_countryNameTranslatedToChineseIsNotMissingEvidence() {
        // China 译成「中国」不算丢高频专名；保留 PlayStation 不等于主语被偷换
        val source = "<p>The game dismantled longstanding stereotypes surrounding domestic Chinese titles, " +
            "expanded global appetite for China-themed narratives, and drove weekly sales of the " +
            "PlayStation 5 in China to record highs.</p>"
        val dest = "<p>该游戏打破了围绕国产游戏的长期刻板印象，扩大了全球对中国题材叙事的兴趣，" +
            "并推动 PlayStation 5 在中国的周销量创下历史新高。</p>"
        val v = OnDeviceTranslateUnitGate.evaluate(source, dest, isHtml = true)
        assertTrue(v.committed)
    }

    @Test
    fun structure_headingUnitKeepsHeadingTag() {
        // <h3> 单元禁止包进 <p>（Jsoup 会把 <p><h3> 拆成 空p+h3+空p，下游丢 h3 剩空段）
        assertEquals(
            "<h3>更多精彩内容，关注钛媒体微信号</h3>",
            OnDeviceTranslateUnitGate.sanitizeUnitHtml("<h3>更多精彩内容，关注钛媒体微信号</h3>"),
        )
        assertNull(OnDeviceTranslateUnitGate.sanitizeUnitHtml("<h3>未闭合标题"))
    }

    @Test
    fun copy_cjkSourceUnchangedIsNotCopy() {
        // 译成中文时原文里的中文段（推广标题等）：同文是正确译文，不得误判照抄
        val source = "<h3>更多精彩内容，关注钛媒体微信号（ID：taimeiti），或者下载钛媒体App</h3>"
        val v = OnDeviceTranslateUnitGate.evaluate(source, source, isHtml = true)
        assertTrue(v.committed)
    }

    @Test
    fun coverage_colonLeadInPasses() {
        // 列表引导句以冒号收尾是完整句（Ars 短文第 2 段回归）：不得因句读不含冒号而误判覆盖不足
        val source = "Starting in November, Game Pass subscriptions will include the following monthly " +
            "limits on game streaming time:"
        val dest = "从 11 月起，Game Pass 订阅将包含以下每月游戏串流时长上限："
        val v = OnDeviceTranslateUnitGate.evaluate(source, dest, isHtml = false)
        assertTrue(v.committed)
    }

    @Test
    fun goodHtmlTranslation_commitsWithRepairedText() {
        val source = "<p>The company announced a quarterly profit and outlined its next product cycle.</p>"
        val dest = "该公司公布了季度利润，并概述了下一轮产品周期。</p>"
        val v = OnDeviceTranslateUnitGate.evaluate(source, dest, isHtml = true)
        assertTrue(v.committed)
        assertEquals("<p>该公司公布了季度利润，并概述了下一轮产品周期。</p>", v.text)
    }
}
