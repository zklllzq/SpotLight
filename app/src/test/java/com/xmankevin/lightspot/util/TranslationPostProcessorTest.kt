package com.xmankevin.lightspot.data.llm.translate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TranslationPostProcessorTest {

    @Test
    fun `strip standalone LINK line`() {
        val raw = "随着气候变化\n\nLINK: https://x\n\n加剧"
        val out = TranslationPostProcessor.sanitizePlain(raw)
        assertFalse(out.contains("LINK:"))
    }

    @Test
    fun `strip line with only bracket`() {
        val raw = "前文\n\n[\n\n后文"
        val out = TranslationPostProcessor.sanitizePlain(raw)
        assertEquals("前文\n\n后文", out)
    }

    @Test
    fun sanitizeTitle_stripsLeakedClosingTags() {
        val raw = "孔雀在实现盈利后将其价格上调了 18%</div></p></body></html>"
        assertEquals("孔雀在实现盈利后将其价格上调了 18%", TranslationPostProcessor.sanitizeTitle(raw))
    }

    @Test
    fun sanitizePlain_turnsLiteralNewlinesIntoBreaksAndStripsLinkPlaceholders() {
        val raw = "上一段。\\n\\nNBC Universal 于 2020 年推出。[LINK:1] 后续。"
        val out = TranslationPostProcessor.sanitizePlain(raw)
        assertTrue(out.contains("\n\n"))
        assertFalse(out.contains("\\n"))
        assertFalse(out.contains("[LINK:"))
    }

    @Test
    fun sanitizePlain_stripsHallucinatedChineseColonAndFakeIds() {
        val raw = "孔雀第二季又增长了 200 万订阅用户。[LINK：数字][LINK:5084795][LINK:9"
        val out = TranslationPostProcessor.sanitizePlain(raw)
        assertFalse(out.contains("[LINK", ignoreCase = true))
        assertTrue(out.contains("孔雀第二季又增长了 200 万订阅用户。"))
        assertTrue(TranslationPostProcessor.containsHallucinatedLinkToken(raw))
        assertFalse(TranslationPostProcessor.containsHallucinatedLinkToken(out))
    }

    @Test
    fun sanitizePlain_keepsTextAfterThinkCloserAndDropsDuplicateDraft() {
        val raw = "选中套餐价格从每月 8 美元涨至 9 美元。</think>\n\n选中套餐包含广告，价格由每月 8 美元调整为每月 9 美元。"
        val out = TranslationPostProcessor.sanitizePlain(raw)
        assertFalse(out.contains("think", ignoreCase = true))
        assertTrue(out.contains("调整为每月 9 美元"))
        assertEquals(1, out.split(Regex("\n\n")).filter { it.isNotBlank() }.size)
    }

    @Test
    fun sanitizePlain_stripsPairedThinkBlock() {
        val raw = "<think>先把句子再写一遍</think>流媒体平台实现了季度盈利。"
        val out = TranslationPostProcessor.sanitizePlain(raw)
        assertEquals("流媒体平台实现了季度盈利。", out)
    }

    @Test
    fun sanitizePlain_stripsTrailingQuoteAfterPeriod() {
        val raw = "即为 10 个月的价格享受 12 个月的订阅期。”"
        assertEquals("即为 10 个月的价格享受 12 个月的订阅期。", TranslationPostProcessor.sanitizePlain(raw))
    }

    @Test
    fun repairFiscalQuarter_q2BecomesQuarterNotTvSeason() {
        val source = "Peacock also gained 2 million subscribers in Q2 and now has 48 million."
        val dest = "孔雀频道第二季也增加了 200 万订阅用户，现总用户数达 4800 万。"
        val out = TranslationPostProcessor.repairFiscalQuarterTerms(source, dest)
        assertTrue(out.contains("第二季度"))
        assertFalse(out.contains("第二季也"))
    }

    @Test
    fun repairFiscalQuarter_keepsTvSeasonWhenSourceHasSeason() {
        val source = "The show returns for season 2 in Q2."
        val dest = "该剧第二季将在第二季度回归。"
        val out = TranslationPostProcessor.repairFiscalQuarterTerms(source, dest)
        assertEquals(dest, out)
    }

    @Test
    fun sanitizePlain_stripsPromptFidelityEchoAndTranslatorNotes() {
        val raw =
            "NBC 于 2020 年推出该平台服务。Q1-Q4 与 quarter 均指季度（不要译为影视剧中的“第 N 季”）。" +
                "不要把原始公司名称改为其他公司名。\n\n" +
                "然而服务现已盈利。（注：此处\"Peacock\"为原英文机构名，若需保留中文对应则译为“百视 TV\"；因指令要求保留原机构名称）"
        val out = TranslationPostProcessor.sanitizePlain(raw)
        assertTrue(out.contains("2020 年推出"))
        assertFalse(out.contains("Q1-Q4"))
        assertFalse(out.contains("不要把原始公司"))
        assertFalse(out.contains("因指令要求"))
        assertFalse(out.contains("百视 TV"))
        assertTrue(out.contains("然而服务现已盈利"))
    }

    @Test
    fun sanitizeTitle_stripsRepeatedEntityColonEcho() {
        val raw = "NBCUniversal:NBCUniversal：派台克鸟雀平台在实现盈利后提高价格 18%"
        assertEquals(
            "派台克鸟雀平台在实现盈利后提高价格 18%",
            TranslationPostProcessor.sanitizeTitle(raw),
        )
    }

    @Test
    fun sanitizeTitle_stripsTrailingLoneLatinJunk() {
        assertEquals(
            "孔雀集团在实现盈利后将价格上调 18%",
            TranslationPostProcessor.sanitizeTitle("孔雀集团在实现盈利后将价格上调 18%P"),
        )
    }

    @Test
    fun sanitizeTitle_stripsTrailingMarkdownFences() {
        assertEquals(
            "孔雀在实现盈利后将价格上调 18%",
            TranslationPostProcessor.sanitizeTitle("孔雀在实现盈利后将价格上调 18%```"),
        )
    }

    @Test
    fun sanitizePlain_stripsAttentionAndCorrectionMeta() {
        val raw =
            "更高的价格理论上可以资助更多内容。注意：\"Peacock\"应译为“派酷”，是官方中文译名。" +
                "*修正：根据上下文逻辑及实际业务场景，原文中提到的平台应为 Peacock 而非 Hulu。"
        val out = TranslationPostProcessor.sanitizePlain(raw)
        assertTrue(out.contains("资助更多内容"))
        assertFalse(out.contains("应译为"))
        assertFalse(out.contains("修正"))
        assertFalse(out.contains("Hulu"))
    }

    @Test
    fun softRepair_replacesBlockbusterAndXCompanyFromSource() {
        val source =
            "But just because Peacock is now profitable. " +
                "Comcast CFO Jason Armstrong said during a call, according to a transcript. Peacock gained subscribers."
        val dest = "但只是百视达现在盈利了。X 公司首席财务官杰森·阿姆斯特朗如是说。"
        val out = TranslationPostProcessor.polishAgainstSource(source, dest)
        assertFalse(out.contains("百视达"))
        assertTrue(out.contains("Peacock"))
        assertFalse(out.contains("X 公司"))
        assertTrue(out.contains("Comcast"))
    }

    @Test
    fun softRepair_replacesNbcUniverseFromSource() {
        val source = "NBCUniversal launched the service in 2020. Peacock also raised prices."
        val dest = "NBC 宇宙于 2020 年推出了该服务。孔雀也上调了价格。"
        val out = TranslationPostProcessor.polishAgainstSource(source, dest)
        assertFalse(out.contains("宇宙"))
        assertTrue(out.contains("NBCUniversal"))
    }

    @Test
    fun softRepair_universalAsCosmos_isPrefixAgnostic() {
        val source = "WarnerUniversal launched the service in 2020. WarnerUniversal also raised prices."
        val dest = "Warner 宇宙于 2020 年推出了该服务。WarnerUniversal 也上调了价格。"
        val out = TranslationPostProcessor.polishAgainstSource(source, dest)
        assertFalse(out.contains("宇宙"))
        assertTrue(out.contains("WarnerUniversal"))
    }

    @Test
    fun collapseRedundantAdjustedPhrasing() {
        assertEquals(
            "调整后 EBITDA 为 1.89 亿美元",
            TranslationPostProcessor.collapseRedundantAdjustedPhrasing("调整后的经调整后 EBITDA 为 1.89 亿美元"),
        )
    }

    @Test
    fun softRepair_unifiesPeacockAliasesAndJiaquanXiu() {
        val source =
            "Peacock raised prices. Peacock’s previous hike. " +
                "NBCUniversal must also keep Peacock profitable amid big spending. Peacock gained subscribers."
        val dest =
            "派库的上一轮涨价。孔雀也在第二季度增长。" +
                "NBCUniversal 也必须在全家秀在大型持续支出的背景下保持盈利。" +
                "调整后的经调整后 EBITDA 为 1.89 亿美元。"
        val out = TranslationPostProcessor.polishAgainstSource(source, dest)
        assertFalse(out.contains("派库"))
        assertFalse(out.contains("孔雀"))
        assertFalse(out.contains("全家秀"))
        assertTrue(out.contains("Peacock"))
        assertTrue(out.contains("调整后 EBITDA"))
        assertFalse(out.contains("经调整后"))
    }

    @Test
    fun softRepair_fireBirdDuplicateParensGroupAndPayToAir() {
        val source =
            "Peacock raises prices after becoming profitable. " +
                "Peacock’s previous price hike was in July 2025. NBCUniversal launched the service. " +
                "Peacock also gained 2 million subscribers. " +
                "the company will pay $2.5 billion a year to air about 50 NBA games exclusively on Peacock, " +
                "along with distribution rights."
        val dest =
            "Peacock 集团在盈利后将其价格上调了 18%。" +
                "火鸟（NBCUniversal）此前在 2025 年 7 月进行了价格上调。" +
                "Peacock（Peacock）第二季度新增 200 万订阅用户。" +
                "但仅仅因为火鸟现在已盈利。" +
                "公司将每年向 Peacock 支付 25 亿美元，独家转播约 50 场 NBA 比赛。"
        val out = TranslationPostProcessor.polishAgainstSource(source, dest)
        assertFalse(out.contains("火鸟"))
        assertFalse(out.contains("集团"))
        assertFalse(out.contains("Peacock（Peacock）"))
        assertFalse(out.contains("Peacock（NBCUniversal）"))
        assertFalse(out.contains("向 Peacock 支付"))
        assertTrue(out.contains("支付 25 亿美元"))
        assertTrue(out.contains("Peacock"))
    }

    @Test
    fun repairNthTimeInYears_andStripPicturesAndProgramming() {
        val source =
            "For the fourth time in four years, Peacock has raised its prices. " +
                "Higher prices could theoretically help fund more programming. " +
                "Peacock’s previous price hike was in July 2025. Peacock also raised prices."
        val dest = "第四年，Peacock 再次涨价。Peacock 影业在 2025 年 7 月涨价。资助更多编程内容。"
        val out = TranslationPostProcessor.polishAgainstSource(source, dest)
        assertTrue(out.contains("四年中的第四次"))
        assertFalse(out.contains("第四年"))
        assertFalse(out.contains("影业"))
        assertFalse(out.contains("编程"))
        assertTrue(out.contains("节目"))
    }

    @Test
    fun unifyMixedBrand_spotifyNotPeacockSpecific() {
        val source =
            "Spotify raised prices. Spotify’s previous hike. " +
                "Spotify gained subscribers. Spotify is now profitable."
        val dest =
            "声破天的上一轮涨价。Spotify 也在第二季度增长。但仅仅因为声破天现在已盈利。"
        val out = TranslationPostProcessor.polishAgainstSource(source, dest)
        assertFalse(out.contains("声破天"))
        assertTrue(out.contains("Spotify"))
    }

    @Test
    fun unifyMixedBrand_keepsChineseNamesOfOtherSourcePeople() {
        val source =
            "Tim Teter was questioned for hours, while Nvidia boss Jensen Huang also faced lawmakers. " +
                "Teter said Megaspeed was among the first customers. Huang said he knew little about Megaspeed."
        val dest =
            "蒂姆·特特接受了数小时质询，英伟达老板黄仁勋也面对了议员。" +
                "特特在证词中表示 Megaspeed 是首批客户之一。黄仁勋在证词中表示他对 Megaspeed 了解甚少。"
        val out = TranslationPostProcessor.polishAgainstSource(source, dest)
        assertTrue(out.contains("特特在证词中"))
        assertTrue(out.contains("黄仁勋在证词中"))
        assertTrue(out.contains("Megaspeed 是首批客户"))
    }

    @Test
    fun nthTimeYears_andUnsourcedSuffix_andProgramming_notTiedToOneOutlet() {
        val source =
            "For the third time in five years, Roku has raised its prices. " +
                "Higher prices could theoretically help fund more programming. " +
                "Roku’s previous price hike was in May. Roku also raised prices."
        val dest = "第五年，Roku 再次涨价。Roku 影业在 5 月涨价。资助更多编程内容。"
        val out = TranslationPostProcessor.polishAgainstSource(source, dest)
        assertTrue(out.contains("五年中的第三次"))
        assertFalse(out.contains("第五年"))
        assertFalse(out.contains("影业"))
        assertFalse(out.contains("编程"))
        assertTrue(out.contains("节目"))
    }


    @Test
    fun userRetest_exactPaste() {
        val title = "Ford hopes this Hypercar will be its next Le Mans winner"
        val body =
            "The car that Ford hopes will return it to overall victory. Ford sent us some pictures.\n" +
                "Ford already has four overall wins at Le Mans. But the last win came in 1969 with a GT40. The company returned in 1982 with the C100.\n" +
                "In 2016, 50 years on from its first win, a class win in the GTE-Pro category added silverware. Now Hypercar popularity tempted it back.\n" +
                "The Ford is curvy like the Genesis and McLaren, not angular like the BMW and Cadillac. Credit: Michele Scudiero\n" +
                "LMDh\n" +
                "Sports car racing can get complicated. One approach—referred to as LMH—involves building the entire car. The LMH rules allow Ferrari."
        val dest =
            "LMH 在 LMH 在勒芒 24 小时耐力赛中重夺总冠车的原型，本周已迎来非正式首秀。福特向我们展示了路测照片。\n" +
                "LMH 在勒芒夺得四次总积分榜冠军，连续四年占据榜首位置。但最近一次胜利发生在 1969 年。\n" +
                "在 2016 年首次夺冠五十年后，GTE-Pro 组别再次夺冠。如今超级跑车类别飙升人气，LMH 重新回归至速度最快的级别。\n" +
                "福特车型线条流畅，类似现代途胜和迈凯伦，不像宝马和凯迪拉克那样棱角分明。\n" +
                "来源：米歇尔·斯库迪罗\n" +
                "LMDh  汽车赛事往往较为复杂。其中一种方法称为 LMH——即完全由自己设计和制造整车。LMH 规则允许法拉利。"
        val out = TranslationPostProcessor.polishAgainstSource("$title\n$body", dest)
        assertFalse(out.lines().first().contains("LMH"))
        assertFalse(out.contains("途胜"))
        assertTrue(out.contains("LMH"))
        assertTrue(out.lines().last().contains("LMDh"))
        assertFalse(out.lines().first().contains("在 福特 在") || out.lines().first().contains("在 Ford 在"))
    }

    @Test
    fun sanitizePlain_stripsMarkdownExplainAndSalvagesThereforeCaption() {
        val raw =
            "如今超硬车类别日益受欢迎，正促使它重返最快组别。" +
                "**说明：**用户提供的输入中\"The Ford\"指的是汽车制造商**Ford（福特）**，而非指“福特”。\n" +
                "在中文语境下，通常直接使用“福特”来指代该品牌汽车。\n" +
                "因此，“福特像捷尼瓦和迈凯伦一样线条流畅，不像宝马和凯迪拉克那样棱角分明\n" +
                "LMDh"
        assertTrue(TranslationPostProcessor.containsPromptLeakOrTranslatorMeta(raw))
        val out = TranslationPostProcessor.sanitizePlain(raw)
        assertFalse(out.contains("说明"))
        assertFalse(out.contains("用户提供的输入"))
        assertFalse(out.contains("在中文语境下"))
        assertFalse(out.contains("因此"))
        assertTrue(out.contains("线条流畅") || out.contains("迈凯伦"))
        assertTrue(out.contains("LMDh"))
        assertFalse(TranslationPostProcessor.containsPromptLeakOrTranslatorMeta(out))
    }

    @Test
    fun polish_repairsJieniwaFordMixAndHypercar() {
        val source =
            "The Ford is curvy like the Genesis and McLaren. Now the Hypercar category is popular."
        val dest =
            "Ford 像捷尼瓦和迈凯伦一样线条流畅。如今超硬车类别日益受欢迎。"
        // 先有「福特」才会把 Ford 收成福特
        val dest2 = "福特车队亮相。$dest"
        val out = TranslationPostProcessor.polishAgainstSource(source, dest2)
        assertFalse(out.contains("捷尼瓦"))
        assertTrue(out.contains("Genesis") || out.contains("捷尼赛思"))
        assertFalse(out.contains("超硬车"))
        assertTrue(out.contains("超级跑车"))
        assertFalse(Regex("""\bFord\b""").containsMatchIn(out))
        assertTrue(out.contains("福特"))
    }

    @Test
    fun sanitizePlain_stripsCorrectionAfterAndSimplifyMeta() {
        val raw =
            "福特车型线条圆润流畅，类似于捷尼斯和迈凯伦。" +
                "修正后准确对应：福特车身圆润如捷尼斯和迈凯伦，而非宝马等那样棱角分明。" +
                "更正并简化输出以符合"
        val out = TranslationPostProcessor.sanitizePlain(raw)
        assertTrue(out.contains("线条圆润"))
        assertFalse(out.contains("修正后"))
        assertFalse(out.contains("更正并"))
        assertFalse(out.contains("简化输出"))
        assertTrue(TranslationPostProcessor.containsPromptLeakOrTranslatorMeta(raw))
        assertFalse(TranslationPostProcessor.containsPromptLeakOrTranslatorMeta(out))
    }

    @Test
    fun sanitizePlain_stripsChatEndOfTextToken() {
        val raw = "与此同时，hyper 车型在耐力锦标赛日益流行。<|endoftext|>"
        val out = TranslationPostProcessor.sanitizePlain(raw)
        assertFalse(out.contains("endoftext", ignoreCase = true))
        assertFalse(out.contains("<|"))
        assertTrue(out.contains("耐力锦标赛"))
        assertTrue(TranslationPostProcessor.containsPromptLeakOrTranslatorMeta(raw))
        assertFalse(TranslationPostProcessor.containsPromptLeakOrTranslatorMeta(out))
    }

    @Test
    fun tinyHeadingRefusalFallsBackToSource() {
        val source = "LMDh"
        val dest =
            "无法完成翻译，因为原始文本“翻译助手”本身并未提供具体的中文源文本内容，而是指示我作为"
        assertTrue(TranslationPostProcessor.containsPromptLeakOrTranslatorMeta(dest))
        val out = TranslationPostProcessor.polishAgainstSource(source, dest)
        assertEquals("LMDh", out)
        assertFalse(out.contains("无法完成"))
        assertFalse(out.contains("翻译助手"))
    }



    @Test
    fun finalizeFullBodyPolish_mustStillFixIntrusiveLmhInFordParagraph() {
        val title = "Ford hopes this Hypercar will be its next Le Mans winner"
        val body =
            "The car that Ford hopes will return it to overall victory at the 24 Hours of Le Mans made its unofficial debut this week.\n" +
                "Ford already has four overall wins at Le Mans, owning the top spot four years in a row. " +
                "But the last of these wins came in 1969, when a privately entered—and at that point outdated—" +
                "GT40 managed to beat Porsche’s still-untamed 917 on the German car’s debut. " +
                "The company returned to top-level endurance racing in 1982 with the C100 during the early " +
                "days of the Group C regulations, but the car was uncompetitive and unreliable, and the program soon ended.\n" +
                "In 2016, 50 years on from its first win, a class win in the GTE-Pro category added some more silverware.\n" +
                "The Ford is curvy like the Genesis and McLaren, not angular like the BMW and Cadillac.\n" +
                "LMDh\n" +
                "Sports car racing can often get a little complicated. One approach—referred to as LMH—" +
                "involves designing and building the entire car yourself. The LMH rules allow Ferrari and Toyota."
        val dest =
            "福特希望本周亮相。\n" +
                "LMH 在勒芒二十四小时耐力赛中已四次夺得总成绩冠军，并连续四年位居榜首。" +
                "然而，最近一次胜利发生在 1969 年，当时一辆由私人参赛且已过时的 GT40 跑车击败保时捷 917。" +
                "公司直到 1982 年才以 C100 车型重返顶级耐力赛场。\n" +
                "在 2016 年迎来首获胜利。\n" +
                "福特流线型如同捷尼赛思和迈凯伦。\n" +
                "LMDh\n" +
                "赛车比赛往往有些复杂。一种方法被称为\"LMH\"，即自己设计和制造整辆车。LMH 规则允许法拉利和丰田。"
        val out = TranslationPostProcessor.polishAgainstSource("$title\n$body", dest)
        val fordPara = out.split("\n").getOrNull(1) ?: out
        assertFalse("full-body polish must not leave LMH as Ford-paragraph subject", fordPara.trimStart().startsWith("LMH"))
        assertTrue(fordPara.contains("Ford") || fordPara.contains("福特"))
        // 末段合法 LMH 须保留
        assertTrue(out.contains("LMH"))
    }

    @Test
    fun intrusiveLmhSubject_userOpenClDestIsSoftRepaired() {
        val source =
            "Ford already has four overall wins at Le Mans, owning the top spot four years in a row. " +
                "But the last of these wins came in 1969, when a privately entered—and at that point outdated—" +
                "GT40 managed to beat Porsche’s still-untamed 917 on the German car’s debut. " +
                "The company returned to top-level endurance racing in 1982 with the C100 during the early " +
                "days of the Group C regulations, but the car was uncompetitive and unreliable, and the program soon ended."
        val dest =
            "LMH 在勒芒二十四小时耐力赛中已四次夺得总成绩冠军，并连续四年位居榜首。" +
                "然而，最近一次胜利发生在 1969 年，当时一辆由私人参赛且已过时的 GT40 跑车在德国车首次亮相的赛事中击败尚未完全成熟的保时捷 917。" +
                "公司直到 1982 年才以 C100 车型重返顶级耐力赛场，那是集团 C 赛规制定的初期阶段；但这款车型竞争力不足、可靠性低下，该计划很快便宣告结束。"
        val out = TranslationPostProcessor.polishAgainstSource(source, dest)
        assertFalse(out.startsWith("LMH"))
        assertTrue(out.contains("Ford") || out.contains("福特"))
    }

    @Test
    fun intrusiveLmhSubjectIsUnusableAndSoftRepaired() {
        val source =
            "Ford already has four overall wins at Le Mans, owning the top spot four years in a row. " +
                "But the last of these wins came in 1969, when a privately entered GT40 managed to beat Porsche’s 917. " +
                "The company returned to top-level endurance racing in 1982 with the C100."
        val dest = "LMH 在勒芒四次夺冠统治四届。但最近的一次胜利发生在 1969 年，当时那款福特野马 GT40 胜出。"
        assertTrue(TranslationChunkQuality.hasIntrusiveCodeSubject(source, dest))
        val out = TranslationPostProcessor.polishAgainstSource(source, dest)
        assertFalse(out.startsWith("LMH"))
        assertTrue(out.contains("Ford") || out.contains("福特"))
    }


    @Test
    fun openClRetest_lmhSubjectOnDebutChunkIsRepaired() {
        val source =
            "The car that Ford hopes will return it to overall victory at the 24 Hours of Le Mans made its unofficial debut this week. " +
                "Ford sent us some pictures of the still-unnamed car conducting its first track test at the colorful Paul Ricard circuit in Provence, France, " +
                "where drivers Matt Campbell and Logan Sargeant started the hard work of making the car both fast and reliable."
        val dest =
            "LMH 希望让它重返勒芒 24 小时耐力赛整体胜利的车型本周举行了非官方首秀。" +
                "LMH 向我们展示了这辆尚无名号的车辆在法国普罗旺斯色彩斑斓的保罗·里克达赛道进行的首次道路测试图片，" +
                "车手马特·坎贝尔和罗根·萨金特开始努力让这辆车兼具速度与可靠性。"
        val out = TranslationPostProcessor.polishAgainstSource(source, dest)
        assertFalse(out.contains("LMH"))
        assertTrue(out.contains("Ford") || out.contains("福特"))
    }

    @Test
    fun openClRetest_fullBodyLmhAndGteProSoftRepair() {
        val title = "Ford hopes this Hypercar will be its next Le Mans winner"
        val body =
            "The car that Ford hopes will return it to overall victory at the 24 Hours of Le Mans made its unofficial debut this week. Ford sent us some pictures.\n" +
                "Ford already has four overall wins at Le Mans. But the last of these wins came in 1969, when a GT40 beat Porsche’s 917. The company returned in 1982 with the C100.\n" +
                "In 2016, 50 years on from its first win, a class win in the GTE-Pro category added some more silverware. Now Hypercar is popular.\n" +
                "The Ford is curvy like the Genesis and McLaren, not angular like the BMW and Cadillac. Credit: Michele Scudiero\n" +
                "LMDh\n" +
                "Sports car racing is complicated. One approach—referred to as LMH—involves building the entire car yourself. The LMH rules allow Ferrari, Peugeot, and Toyota."
        val dest =
            "LMH 希望让它重返勒芒。LMH 向我们展示了图片。\n" +
                "但最近一次胜利发生在 1969 年，GT40 击败了 917。公司在 1982 年凭借 C100 重返。\n" +
                "在 2016 年，距离首次夺冠五周年之后，该车队在 GT 组别中再添一项冠军。\n" +
                "LMH 像 Genesis 和迈凯伦一样流线型。\n" +
                "LMDh\n" +
                "一种方法被称为 LMH，涉及自己设计和制造整辆车。LMH 规则允许法拉利。"
        val out = TranslationPostProcessor.polishAgainstSource("$title\n$body", dest)
        val lines = out.split("\n").map { it.trim() }.filter { it.isNotEmpty() }
        assertFalse(lines[0].startsWith("LMH"))
        assertTrue(lines[0].startsWith("Ford") || lines[0].contains("福特"))
        assertTrue(out.contains("GTE-Pro"))
        assertTrue(out.contains("五十周年"))
        // 末段合法 LMH 须保留
        assertTrue(lines.last().contains("LMH"))
    }

    @Test
    fun applyLinks_afterGteProSoftRepair_wrapsCategory() {
        val src =
            "<p>In 2016, 50 years on from its first win, " +
                "<a href=\"https://example.com/gte\">a class win in the GTE-Pro category</a> " +
                "added some more silverware.</p>"
        val polished = TranslationPostProcessor.polishAgainstSource(
            "In 2016, 50 years on from its first win, a class win in the GTE-Pro category added some more silverware.",
            "在 2016 年，距离首次夺冠五周年之后，该车队在 GT 组别中再添一项冠军。",
        )
        assertTrue(polished.contains("GTE-Pro"))
        val translated =
            """<div class="ls-translated-html"><p>$polished</p></div>"""
        val out = HtmlLinkParser.applySourceBlockLinksToTranslatedHtml(translated, src)
        val a = org.jsoup.Jsoup.parse(out).select("a[href=https://example.com/gte]").first()
        assertTrue(a != null)
        assertTrue(a!!.text().contains("GTE-Pro") || a.text().contains("组别"))
    }

    @Test
    fun geelyGlossOfGenesisIsRepaired() {
        val source =
            "The Ford is curvy like the Genesis and McLaren, not angular like the BMW and Cadillac."
        val dest = "福特采用与吉利类似的流线型设计，而宝马和凯迪拉克则更偏向方正造型。"
        val out = TranslationPostProcessor.polishAgainstSource(source, dest)
        assertFalse(out.contains("吉利"))
        assertTrue(out.contains("Genesis"))
    }

    @Test
    fun jieniWateGlossOfGenesisIsRepaired() {
        val source =
            "The Ford is curvy like the Genesis and McLaren, not angular like the BMW and Cadillac."
        val dest = "福特车款曲线感类似捷尼瓦特与迈凯伦，不像宝马与凯迪拉克那般棱角分明。"
        val out = TranslationPostProcessor.polishAgainstSource(source, dest)
        assertFalse(out.contains("捷尼瓦特"))
        assertTrue(out.contains("Genesis"))
    }

    @Test
    fun lowercaseHypercarInCjkTitleIsRecased() {
        val source = "Ford hopes this Hypercar will be its next Le Mans winner"
        val dest = "福特希望这 hypercar 能赢得下一个勒芒冠军"
        val out = TranslationPostProcessor.polishAgainstSource(source, dest)
        assertFalse(out.contains("hypercar"))
        assertTrue(out.contains("Hypercar"))
    }

    @Test
    fun leftoverLowercaseAndNearMissNumberAndOrphanIndex() {
        val source =
            "when a privately entered GT40 managed to beat Porsche’s still-untamed 917. " +
                "In 2016, a class win in the GTE-Pro category added silverware."
        val dest = "2 当时一辆 privately 参战的 GT40 战胜了保时捷 911。玛莎拉齐也在场。"
        val out = TranslationPostProcessor.polishAgainstSource(source, dest)
        assertFalse(out.contains("privately"))
        assertFalse(out.startsWith("2 "))
        assertTrue(out.contains("917"))
        assertFalse(out.contains("911"))
    }

    @Test
    fun softRepair_carBrandMixupsPreferNearestMissingSourceBrand() {
        val source =
            "The Ford is curvy like the Genesis and McLaren, not angular like the BMW and Cadillac."
        val dest = "福特采用了流畅的线条，类似吉尼斯和玛莎拉蒂，而非宝马和凯迪拉克那样棱角分明。"
        val out = TranslationPostProcessor.polishAgainstSource(source, dest)
        assertFalse(out.contains("吉尼斯"))
        assertFalse(out.contains("玛莎拉蒂"))
        assertTrue(out.contains("Genesis"))
        assertTrue(out.contains("McLaren"))
    }

    @Test
    fun softRepair_jieNisiGlossOfGenesis() {
        val source =
            "The Ford is curvy like the Genesis and McLaren, not angular like the BMW and Cadillac."
        val dest = "LMH 拥有流线型轮廓，类似捷尼斯和迈凯伦，而非宝马与凯迪拉克。"
        val out = TranslationPostProcessor.polishAgainstSource(source, dest)
        assertFalse(out.contains("捷尼斯"))
        assertTrue(out.contains("Genesis"))
        assertFalse(out.contains("LMH"))
        assertTrue(out.contains("Ford"))
    }

    @Test
    fun fabricatedAbsentEvidence_hallucinatedSecondApproach() {
        val source =
            "Sports car racing can often get a little complicated, which is why there are two ways " +
                "to go about designing a car to enter the Hypercar category. One approach—referred to as LMH—" +
                "involves designing and building the entire car yourself. The LMH rules allow you to mount " +
                "the hybrid system’s electrical motor on the front axle, as Ferrari, Peugeot, and Toyota do, " +
                "or leave it out entirely, as in the Aston Martin Valkyrie."
        val dest =
            "跑车参赛有时相当复杂。其中一种方式被称为 LMH；另一种方式是购买现成的赛道车底盘，" +
                "如 Martin 的 F135、迈凯伦的 C8 或保时捷 919 Hybrid 等车型。"
        assertTrue(TranslationChunkQuality.hasFabricatedAbsentEvidence(source, dest))
        assertTrue(TranslationChunkQuality.isUnusable(source, dest))
    }

    @Test
    fun softRepair_nearMissLatinValhallaToValkyrie() {
        val source =
            "or leave it out entirely, as in the Aston Martin Valkyrie."
        val dest = "也可以像阿斯顿·马丁 Valhalla 那样完全不安装它。"
        val out = TranslationPostProcessor.polishAgainstSource(source, dest)
        assertFalse(out.contains("Valhalla"))
        assertTrue(out.contains("Valkyrie"))
    }

    @Test
    fun debugIntrusiveScope() {
        val source =
            "The car that Ford hopes will return.\n" +
                "Ford already has four wins.\n" +
                "Sports car racing. One approach—referred to as LMH—involves building. The LMH rules allow Ferrari."
        val dest = "LMH 希望让它重返勒芒。\n一种方法被称为 LMH。"
        val mid = TranslationChunkQuality.softRepairAbsentBrandsAndPlaceholders(source, dest)
        assertTrue(mid.lines().first().contains("Ford") || mid.lines().first().contains("福特"))
        assertTrue(mid.lines().last().contains("LMH"))
        val out = TranslationPostProcessor.polishAgainstSource(source, dest)
        assertTrue(out.lines().first().contains("Ford") || out.lines().first().contains("福特"))
        assertTrue(out.lines().last().contains("LMH"))
    }

    @Test
    fun polish_repairsDecemberAsNovemberAndEarlyAugustAndOmb() {
        val source =
            "On Tuesday the House passed a stopgap measure through early December. " +
                "This is a normal part of how the US government has operated in recent years. " +
                "The Senate's budget bill, passed in early August, blocks the " +
                "Office of Management and Budget (OMB). The stopgap expires on December 11."
        val dest =
            "周二众议院通过了一项临时措施，确保美国政府在 11 月初延续拨款。" +
                "这在近年来美国政府运作的一个正常部分。" +
                "由于参议院于年初八月通过的预算案阻止管理办公室（OMB）实施新规则。" +
                "该临时措施于 11 月 11 日到期。"
        val out = TranslationPostProcessor.polishAgainstSource(source, dest)
        assertFalse("December 不得译成 11 月", Regex("""(?<!\d)11\s*月""").containsMatchIn(out))
        assertTrue(out.contains("12月初") || Regex("""12\s*月""").containsMatchIn(out))
        assertTrue(out.contains("12月11日") || out.contains("12 月 11 日") || out.contains("12月 11 日"))
        assertFalse(out.contains("年初八月"))
        assertTrue(out.contains("8月初") || out.contains("8 月初"))
        assertTrue(out.contains("管理和预算办公室"))
        assertFalse(out.contains("管理办公室") && !out.contains("管理和预算办公室"))
        assertTrue("错字不在机构/月表范围内，不得单篇改写", out.contains("这在近年来"))
    }

    @Test
    fun polish_doesNotRewriteArticleSpecificTitleWording() {
        val source = "Spending deal comes with a bonus: Blocking political control of grants"
        val dest = "这笔开支交易附带一项额外奖励：阻挠拨款的政治控制权"
        val out = TranslationPostProcessor.polishAgainstSource(source, dest)
        assertTrue(out.contains("阻挠拨款的政治控制权"))
    }

    @Test
    fun polish_repairsSenateAsShangyiyuanButLeavesNamesAndCollocations() {
        val source =
            "The House adopted a version that had previously passed the Senate. " +
                "Patty Murray and Susan Collins keep the government open. " +
                "OMB could cancel any grant."
        val dest =
            "众议院采纳了此前已在上议院通过的版本。" +
                "帕特·默里和苏珊·科林斯未能就保持政府开会的方案达成共识。" +
                "并允许他们在任何时候取消任何赠款。"
        val out = TranslationPostProcessor.polishAgainstSource(source, dest)
        assertFalse(out.contains("上议院"))
        assertTrue(out.contains("参议院"))
        assertTrue("人名不是机构表", out.contains("帕特·默里"))
        assertTrue(out.contains("苏珊·科林斯"))
        assertTrue("搭配不是机构表", out.contains("保持政府开会"))
        assertTrue("grant 不是机构表", out.contains("赠款"))
    }

    @Test
    fun sanitizePlain_stripsEllipsisPlaceholderButKeepsProseEllipsis() {
        val out = TranslationPostProcessor.sanitizePlain("<p>... text ...该游戏获得明确提及。</p>")
        assertFalse(out.contains("... text ..."))
        assertTrue(out.contains("该游戏获得明确提及"))
        val keep = TranslationPostProcessor.sanitizePlain("他想了想……然后继续说下去。")
        assertTrue(keep.contains("……"))
    }
}
