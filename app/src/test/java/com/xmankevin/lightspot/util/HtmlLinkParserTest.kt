package com.xmankevin.lightspot.data.llm.translate

import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HtmlLinkParserTest {

    @Test
    fun extractKeepsVisibleAnchorTextAndParagraphBreaks() {
        val html = "<p>First paragraph with <a href=\"https://a.example/x\">Peacock</a>.</p>" +
            "<p>Second paragraph.</p>"
        val parsed = HtmlLinkParser.extractLinksAndReplaceWithPlaceholders(html)
        assertTrue(parsed.textWithPlaceholders.contains("\n\n"))
        assertEquals(1, parsed.links.size)
        assertEquals("Peacock", parsed.links[0].first)
        assertTrue(parsed.textWithPlaceholders.contains("Peacock"))
        assertFalse(parsed.textWithPlaceholders.contains("[LINK:"))
    }

    @Test
    fun applySourceBlockLinks_mergedDestParagraphsStillWrapAllSourceHrefs() {
        val src =
            "<p>On Tuesday the House <a href=\"https://ex/stopgap\">passed a stopgap measure</a> " +
                "through early December and Trump is expected to sign it.</p>" +
                "<p>This is a normal part of recent years and the House adopted the Senate bill.</p>" +
                "<p>From the perspective of scientists that adoption was a very good thing.</p>" +
                "<p>The Senate bill <a href=\"https://ex/august\">passed in early August</a> blocks OMB. " +
                "The rule was <a href=\"https://ex/catastrophic\">widely decried as catastrophic</a> for science.</p>" +
                "<p>Patty Murray and Susan Collins inserted language before December 11.</p>" +
                "<p>The bill passed 90-6 in the Senate and 370-48 in the House.</p>"
        val dest =
            """<div class="ls-translated-html">""" +
                "<p>周二众议院通过了一项临时措施，确保美国政府在 12 月初延续拨款。</p>" +
                "<p>这是近年来美国政府运作的一个正常部分。从科学家角度看这一通过是件好事。</p>" +
                "<p>参议院于 8 月初通过的预算案阻止管理和预算办公室。拟议规则被广泛批评为对科学灾难性的。两位参议员将条款纳入协议。</p>" +
                "<p>该法案以 90-6 的差距通过参议院，以 370-48 的差距通过众议院。</p>" +
                "</div>"
        val out = HtmlLinkParser.applySourceBlockLinksToTranslatedHtml(dest, src)
        val doc = Jsoup.parse(out)
        val stopgap = doc.select("a[href=https://ex/stopgap]").first()?.text().orEmpty()
        val august = doc.select("a[href=https://ex/august]").first()?.text().orEmpty()
        val catastrophic = doc.select("a[href=https://ex/catastrophic]").first()?.text().orEmpty()
        assertTrue(stopgap.contains("临时措施"))
        assertFalse("不得把众议院一并套进 stopgap 锚点", stopgap.contains("众议院"))
        assertTrue(august.contains("8") && august.contains("月"))
        assertFalse("early August 不得套到 OMB 从句", august.contains("OMB") || august.contains("管理和预算"))
        assertTrue("灾难程度词核优先于批评", catastrophic.contains("灾难"))
        assertFalse("不得只套批评而丢掉灾难核", catastrophic == "广泛批评" || catastrophic == "批评")
        assertFalse(
            "catastrophic 不得套到后文组织反对句",
            catastrophic.contains("组织") && catastrophic.contains("反对"),
        )
    }

    @Test
    fun applySourceBlockLinksWrapsCjkAndDropsUntranslatedEnglishAnchor() {
        val src =
            "<p>Peacock raised prices.</p>" +
                "<p>The Select plan went up.</p>" +
                "<p>See the <a href=\"https://example.com/transcript\">transcript</a> of the call.</p>"
        val translated =
            """<div class="ls-translated-html">""" +
                "<p>四年来第四次，孔雀涨价。</p>" +
                "<p>入门套餐上调了月费。</p>" +
                "<p>详见投资者通话记录所述内容。</p>" +
                "</div>"
        val out = HtmlLinkParser.applySourceBlockLinksToTranslatedHtml(translated, src)
        assertTrue(out.contains("""href="https://example.com/transcript""""))
        assertEquals(1, Regex("""<a href="https://example.com/transcript">""").findAll(out).count())
        val visible = Jsoup.parse(out).text()
        assertFalse(visible.contains("transcript", ignoreCase = true))
        val inner = Jsoup.parse(out).select("a[href=https://example.com/transcript]").first()?.text().orEmpty()
        assertTrue(inner.any { it.code in 0x4E00..0x9FFF })
    }

    @Test
    fun applySourceBlockLinksStripsLeftoverEnglishWhenParagraphsMerged() {
        val src =
            "<p><a href=\"https://peacock.example/\">Peacock</a> raised prices.</p>" +
                "<p>See the <a href=\"https://example.com/transcript\">transcript</a> of the call.</p>" +
                "<p>Peacock also gained 2 million subscribers.</p>"
        val translated =
            """<div class="ls-translated-html">""" +
                "<p>四年以来第四次，流媒体服务 Peacock 提高了价格。</p>" +
                "<p>详见投资者通话。 a transcript^ 孔雀第二季度新增 200 万名订阅者。</p>" +
                "</div>"
        val out = HtmlLinkParser.applySourceBlockLinksToTranslatedHtml(translated, src)
        assertTrue(out.contains("""href="https://example.com/transcript""""))
        assertTrue(out.contains("""href="https://peacock.example/""""))
        val visible = Jsoup.parse(out).text()
        assertFalse(visible.contains("transcript", ignoreCase = true))
    }

    @Test
    fun applySourceBlockLinksStripsLeftoverLatinPhraseInsideCjkSentence() {
        val src =
            "<p>The company pays about <a href=\"https://example.com/nba\">50 NBA games exclusively</a> each year.</p>"
        val translated =
            """<div class="ls-translated-html">""" +
                "<p>该公司每年需支付约\$50 NBA games exclusively 美元，以在平台上播放。</p>" +
                "</div>"
        val out = HtmlLinkParser.applySourceBlockLinksToTranslatedHtml(translated, src)
        assertTrue(out.contains("""href="https://example.com/nba""""))
        val visible = Jsoup.parse(out).text()
        assertFalse(visible.contains("NBA games exclusively", ignoreCase = true))
        val inner = Jsoup.parse(out).select("a[href=https://example.com/nba]").first()?.text().orEmpty()
        assertTrue(inner.any { it.code in 0x4E00..0x9FFF })
    }

    @Test
    fun applyLinksOnCjkBodyWrapsCjkAndDropsEnglishAnchor() {
        val links = listOf("Peacock" to "https://a.example/x")
        val translated = "四年中的第四次，Peacock 将其价格上调。"
        val out = HtmlLinkParser.applyLinksToTranslatedBody(translated, links)
        assertTrue(out.contains("""href="https://a.example/x""""))
        assertFalse(out.contains("[LINK:"))
        assertFalse(Jsoup.parse(out).text().contains("Peacock"))
        val inner = Jsoup.parse(out).select("a[href=https://a.example/x]").first()?.text().orEmpty()
        assertTrue(inner.any { it.code in 0x4E00..0x9FFF })
    }

    @Test
    fun applySourceBlockLinks_wrapsTranslatedClauseNotUnrelatedTail() {
        val src =
            "<p>As the CFO told investors on a July call, according to a " +
                "<a href=\"https://example.com/t\">transcript</a>, " +
                "subscription revenue grew more than 50 percent and advertising revenue jumped nearly 70 percent.</p>"
        val translated =
            """<div class="ls-translated-html">""" +
                "<p>正如首席财务官在七月与投资者通话中表示的那样，根据一份录音文本显示，订阅收入增幅超过 50%，广告收入增长近 70%。</p>" +
                "</div>"
        val out = HtmlLinkParser.applySourceBlockLinksToTranslatedHtml(translated, src)
        val inner = Jsoup.parse(out).select("a[href=https://example.com/t]").first()?.text().orEmpty()
        assertTrue(inner.contains("录音"))
        assertFalse(inner.contains("告收入增长近"))
        assertFalse(inner.contains("广告收入"))
    }

    @Test
    fun applySourceBlockLinks_prefersShortCitationClauseOverLaterRevenue() {
        val src =
            "<p>The streaming service posted \$189 million in adjusted EBITDA. " +
                "As the CFO told investors on a July call, according to a " +
                "<a href=\"https://example.com/t\">transcript</a>, " +
                "subscription revenue grew more than 50 percent and advertising revenue jumped nearly 70 percent.</p>"
        val translated =
            """<div class="ls-translated-html">""" +
                "<p>流媒体服务在 2026 年第二季度实现其首个季度盈利，调整后息税折旧摊销前利润（EBITDA）为 1.89 亿美元。" +
                "据一份会议纪要显示，在 7 月投资者电话会议中，康卡斯特首席财务官杰森·阿姆斯特朗表示，" +
                "该季度 Peacock 订阅收入增长了 50%以上，广告收入增长近 70%。</p>" +
                "</div>"
        val out = HtmlLinkParser.applySourceBlockLinksToTranslatedHtml(translated, src)
        val inner = Jsoup.parse(out).select("a[href=https://example.com/t]").first()?.text().orEmpty()
        assertTrue(inner.contains("会议纪要") || inner.contains("电话会议"))
        assertFalse(inner.contains("订阅收入"))
    }

    @Test
    fun applySourceBlockLinks_numberlessAnchorDoesNotWrapStatClause() {
        val src =
            "<p>The service posted \$189 million EBITDA. As the CFO said on a July call, " +
                "according to a <a href=\"https://example.com/t\">transcript</a>, " +
                "subscription revenue grew more than 50 percent and advertising revenue jumped nearly 70 percent.</p>"
        val translated =
            """<div class="ls-translated-html">""" +
                "<p>该流媒体服务经调整 EBITDA 为 1.89 亿美元。据投资者沟通纪要显示，" +
                "康卡斯特首席财务官在 7 月的投资者电话会议中表示，该季度订阅收入增幅超过 50%，广告收入几乎增长 70%。</p>" +
                "</div>"
        val out = HtmlLinkParser.applySourceBlockLinksToTranslatedHtml(
            translated,
            src,
            translatedAnchors = listOf("完整文稿"),
        )
        val inner = Jsoup.parse(out).select("a[href=https://example.com/t]").first()?.text().orEmpty()
        assertTrue(inner.contains("纪要") || inner.contains("沟通"))
        assertFalse(inner.contains("70%"))
        assertFalse(inner.contains("广告收入"))
    }

    @Test
    fun applySourceBlockLinks_usesPreferredTranslatedAnchorWhenPresent() {
        val src =
            "<p>See the <a href=\"https://example.com/t\">transcript</a> after the results.</p>"
        val translated =
            """<div class="ls-translated-html">""" +
                "<p>据一份会议纪要显示，该季度订阅收入增长了 50%以上。</p>" +
                "</div>"
        val out = HtmlLinkParser.applySourceBlockLinksToTranslatedHtml(
            translated,
            src,
            translatedAnchors = listOf("会议纪要"),
        )
        val inner = Jsoup.parse(out).select("a[href=https://example.com/t]").first()?.text().orEmpty()
        assertTrue(inner.contains("会议纪要"))
        assertFalse(inner.contains("订阅收入"))
    }

    @Test
    fun applySourceBlockLinks_wrapsNumberedProperNounNotEarlierMoneyAmount() {
        val src =
            "<p>The company will pay about \$2.5 billion annually for " +
                "<a href=\"https://example.com/n\">50 NBA games exclusively</a> on the service.</p>"
        val translated =
            """<div class="ls-translated-html">""" +
                "<p>公司每年将支付 25 亿美元，以独家播放约 50 场 NBA 比赛，并获得其他分发权。</p>" +
                "</div>"
        val out = HtmlLinkParser.applySourceBlockLinksToTranslatedHtml(translated, src)
        val inner = Jsoup.parse(out).select("a[href=https://example.com/n]").first()?.text().orEmpty()
        assertTrue(inner.contains("50"))
        assertTrue(inner.contains("NBA") || inner.contains("比赛"))
        assertFalse(inner.contains("亿美元") && !inner.contains("50"))
    }

    @Test
    fun applySourceBlockLinks_numberedSpanDoesNotSwallowLeadingPlatform() {
        val src =
            "<p>The firm will pay to air about " +
                "<a href=\"https://example.com/n\">50 NBA games exclusively</a> on the service.</p>"
        val translated =
            """<div class="ls-translated-html">""" +
                "<p>该公司每年需支付 25 亿美元，仅在平台独家转播约 50 场 NBA 比赛，并获得其他分发权。</p>" +
                "</div>"
        val out = HtmlLinkParser.applySourceBlockLinksToTranslatedHtml(translated, src)
        val inner = Jsoup.parse(out).select("a[href=https://example.com/n]").first()?.text().orEmpty()
        assertTrue(inner.contains("50"))
        assertTrue(inner.contains("NBA") || inner.contains("比赛"))
        assertFalse(inner.contains("仅在平台"))
        assertFalse(inner.contains("亿美元"))
    }

    @Test
    fun applySourceBlockLinks_ignoresShiftedParagraphsFromThinkDuplicates() {
        val src =
            "<p>Last year the mid-tier plan rose.</p>" +
                "<p>As the CFO said, according to a <a href=\"https://example.com/t\">transcript</a>, ad revenue jumped 70 percent in 2026.</p>" +
                "<p>Just because it is profitable does not guarantee future success.</p>" +
                "<p>The firm will pay for <a href=\"https://example.com/n\">50 NBA games exclusively</a> each year.</p>"
        val translated =
            """<div class="ls-translated-html">""" +
                "<p>去年中档套餐涨过价。</p>" +
                "<p>据一份会议记录显示，首席财务官称 2026 年广告收入跃升 70%。</p>" +
                "<p>据一份会议记录显示，首席财务官称 2026 年广告收入跃升 70%。</p>" +
                "<p>但仅仅因为现在已经盈利，并不保证未来同样成功。</p>" +
                "<p>公司每年将支付约 50 场 NBA 比赛的转播权。</p>" +
                "</div>"
        val out = HtmlLinkParser.applySourceBlockLinksToTranslatedHtml(translated, src)
        val tInner = Jsoup.parse(out).select("a[href=https://example.com/t]").first()?.text().orEmpty()
        val nInner = Jsoup.parse(out).select("a[href=https://example.com/n]").first()?.text().orEmpty()
        assertTrue(tInner.contains("会议记录") || tInner.contains("70"))
        assertFalse(tInner.contains("中档套餐"))
        assertTrue(nInner.contains("50"))
        assertFalse(nInner.contains("但仅仅因为"))
    }

    @Test
    fun applySourceBlockLinks_dropsContaminatedPreferredAndWrapsAttribution() {
        val src =
            "<p>The CFO said during a call, according to a " +
                "<a href=\"https://example.com/t\">transcript</a>, " +
                "advertising revenue rose nearly 70 percent.</p>" +
                "<p>The firm will air about " +
                "<a href=\"https://example.com/n\">50 NBA games exclusively</a>.</p>"
        val translated =
            """<div class="ls-translated-html">""" +
                "<p>据一份文件显示，7 月在一次投资者电话会议上，广告收入几乎增长了 70%。</p>" +
                "<p>该公司每年专门转播约 50 场 NBA 比赛。</p>" +
                "</div>"
        val out = HtmlLinkParser.applySourceBlockLinksToTranslatedHtml(
            translated,
            src,
            translatedAnchors = listOf("转录脚本，NBA 独家赛况", "4"),
        )
        val tInner = Jsoup.parse(out).select("a[href=https://example.com/t]").first()?.text().orEmpty()
        val nInner = Jsoup.parse(out).select("a[href=https://example.com/n]").first()?.text().orEmpty()
        assertTrue(tInner.contains("文件") || tInner.contains("据"))
        assertFalse(tInner.contains("70%"))
        assertFalse(tInner.contains("广告收入"))
        assertTrue(nInner.contains("50"))
        assertTrue(nInner.contains("NBA") || nInner.contains("比赛"))
    }

    @Test
    fun applySourceBlockLinks_gteProSurvivesExtraDestParagraph() {
        val src =
            "<p>Ford already has four overall wins.</p>" +
                "<p>In 2016, 50 years on from its first win, " +
                "<a href=\"https://example.com/gte\">a class win in the GTE-Pro category</a> " +
                "added some more silverware to the corporate display cabinet.</p>" +
                "<p>The Ford is curvy like the Genesis.</p>"
        val translated =
            """<div class="ls-translated-html">""" +
                "<p>福特已四夺总冠军。</p>" +
                "<p>这一连串胜利直到 1985 年才由奥迪实现突破。</p>" +
                "<p>这四年间不断超越自我。</p>" +
                "<p>在 2016 年，即成立五十年之际，车队在 GTE Pro 组别赢得了胜利，为奖杯柜增添了新的荣耀。</p>" +
                "<p>福特车身线条流畅，类似起亚。</p>" +
                "</div>"
        val out = HtmlLinkParser.applySourceBlockLinksToTranslatedHtml(translated, src)
        assertTrue(out.contains("""href="https://example.com/gte""""))
        val inner = Jsoup.parse(out).select("a[href=https://example.com/gte]").first()?.text().orEmpty()
        assertTrue(inner.isNotBlank())
        assertTrue(
            inner.contains("GTE", ignoreCase = true) ||
                inner.any { it.code in 0x4E00..0x9FFF },
        )
        assertFalse(inner.contains("统治"))
        assertFalse(inner.contains("奖杯柜"))
    }

    @Test
    fun applySourceBlockLinks_gteProDoesNotSwallowDominanceClause() {
        val src =
            "<p>In 2016, 50 years on from its first win, " +
                "<a href=\"https://example.com/gte\">a class win in the GTE-Pro category</a> " +
                "added some more silverware.</p>"
        val translated =
            """<div class="ls-translated-html">""" +
                "<p>在 2016 年赢得首战之后，在 GT 赛道的表现进一步巩固了其在 GT Pro 组别中的统治地位。</p>" +
                "</div>"
        val out = HtmlLinkParser.applySourceBlockLinksToTranslatedHtml(translated, src)
        val inner = Jsoup.parse(out).select("a[href=https://example.com/gte]").first()?.text().orEmpty()
        assertTrue(inner.contains("Pro", ignoreCase = true) || inner.contains("组别"))
        assertFalse(inner.contains("统治地位"))
    }

    @Test
    fun applySourceBlockLinks_doesNotWrapFiftyYearsWhenGteMissing() {
        val src =
            "<p>In 2016, 50 years on from its first win, " +
                "<a href=\"https://example.com/gte\">a class win in the GTE-Pro category</a> " +
                "added some more silverware.</p>"
        val translated =
            """<div class="ls-translated-html">""" +
                "<p>在 2016 年，其首夺冠军后的五十年间，该车型在集团组别中再添一项殊荣。</p>" +
                "</div>"
        val out = HtmlLinkParser.applySourceBlockLinksToTranslatedHtml(translated, src)
        val a = Jsoup.parse(out).select("a[href=https://example.com/gte]").first()
        if (a != null) {
            assertFalse(a.text().contains("五十年"))
        }
    }

    @Test
    fun sanitizeTranslatedAnchorsDropsMergedPhraseAndBareNumber() {
        val cleaned = HtmlLinkParser.sanitizeTranslatedAnchors(
            listOf("转录脚本，NBA 独家赛况", "4"),
            listOf("a transcript", "50 NBA games exclusively"),
        )
        assertEquals(listOf("", ""), cleaned)
    }

    @Test
    fun applyLinksKeepsExistingPlaceholderReplacement() {
        val links = listOf("Peacock" to "https://a.example/x")
        val translated = "四年中的第四次，[LINK:0] 将其价格上调。"
        val out = HtmlLinkParser.applyLinksToTranslatedBody(translated, links)
        assertEquals(1, Regex("""<a href="https://a.example/x">""").findAll(out).count())
    }

    @Test
    fun applySourceBlockLinks_preservesNonParagraphBlocksWithoutDiv() {
        // 无 ls-translated-html 壳时重建不得只挑 <p>：h3 标题块必须保留（钛媒体结尾标题回归）
        val src = "<p>Some closing paragraph with <a href=\"https://ex/a\">a link</a> inside.</p>" +
            "<h3>More content heading</h3>"
        val translated = "<p>结尾段落的译文，包含一个链接。</p><h3>更多精彩内容标题</h3>"
        val out = HtmlLinkParser.applySourceBlockLinksToTranslatedHtml(translated, src)
        assertTrue("h3 块不得被丢弃", out.contains("<h3>更多精彩内容标题</h3>"))
        assertTrue(out.contains("结尾段落的译文"))
    }
}
