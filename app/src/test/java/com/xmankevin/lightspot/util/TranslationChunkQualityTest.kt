package com.xmankevin.lightspot.data.llm.translate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TranslationChunkQualityTest {

    @Test
    fun charRepeatDetectsSingleAndRunOfFire() {
        assertTrue(TranslationChunkQuality.isCharRepeatGarbage("火"))
        assertTrue(TranslationChunkQuality.isCharRepeatGarbage("火火火火火"))
        assertFalse(TranslationChunkQuality.isCharRepeatGarbage("孔雀在第二季度新增 200 万订阅用户。"))
    }

    @Test
    fun shortEnglishParagraphRejectsEightCharGarbage() {
        val source = "Peacock also gained 2 million subscribers in Q2 and now has 48 million."
        assertTrue(TranslationChunkQuality.isUnusable(source, "火"))
        assertTrue(TranslationChunkQuality.isUnusable(source, "火火火火火"))
        assertFalse(
            TranslationChunkQuality.isUnusable(
                source,
                "孔雀在第二季度也获得了 200 万订阅用户，目前总订阅数达到 4800 万。",
            ),
        )
    }

    @Test
    fun bodyHealthRejectsFireParagraphAmongOtherwiseLongText() {
        val body = """
            四年第四次，流媒体涨价了。这段需要足够长以满足最短有效字符数。
            火
            尽管现在已经盈利，也不能指望下一季度同样成功。这段同样需要足够长度。
        """.trimIndent()
        assertEquals(
            TranslationBodyHealth.UnhealthyMetric.CHAR_REPEAT,
            TranslationBodyHealth.evaluateUnhealthyMetric(body),
        )
    }

    @Test
    fun introducesAbsentFamousBrandWhenDestHasNetflixButSourceDoesNot() {
        val source = "NBCUniversal must also keep Peacock profitable amid live events."
        assertTrue(
            TranslationChunkQuality.introducesAbsentFamousBrand(
                source,
                "奈飞环球集团还必须保持 Peacock 的盈利能力。",
            ),
        )
        assertFalse(
            TranslationChunkQuality.introducesAbsentFamousBrand(
                "Netflix raised prices.",
                "奈飞涨价了。",
            ),
        )
        assertTrue(
            TranslationChunkQuality.introducesAbsentFamousBrand(
                "Peacock’s previous price hike was in July 2025.",
                "喜加戏去年七月份的涨价是上一次。",
            ),
        )
        assertTrue(
            TranslationChunkQuality.introducesAbsentFamousBrand(
                "But with Peacock only recently becoming profitable.",
                "但由于 Hulu 刚刚实现盈利。",
            ),
        )
        assertTrue(
            TranslationChunkQuality.introducesAbsentFamousBrand(
                "But just because Peacock is now profitable.",
                "但百视达如今虽有盈利。",
            ),
        )
        assertTrue(
            TranslationChunkQuality.introducesAbsentFamousBrand(
                "NBCUniversal must also keep Peacock profitable.",
                "还必须在全家秀背景下保持盈利。",
            ),
        )
        assertTrue(
            TranslationChunkQuality.introducesAbsentFamousBrand(
                "Peacock’s previous price hike was in July.",
                "奈飞的上一轮涨价发生在七月。",
            ),
        )
    }

    @Test
    fun runawayEnglishAfterChineseIsUnusableAndStripped() {
        val source =
            "Peacock’s previous price hike was in July 2025. NBCUniversal launched the service in 2020."
        val dest =
            "孔雀的上一次涨价发生在 2025 年 7 月。NBCUniversal 于 2020 年推出了该平台服务。\n" +
                "The price increase for both tiers is a significant change for many subscribers. " +
                "Additionally, users may face longer billing cycles due to the timing of the update cycle. " +
                "Some reports suggest that while the cost increase reflects higher production costs, " +
                "it could impact user retention rates in the long term."
        assertTrue(TranslationChunkQuality.hasRunawayEnglishContinuation(dest))
        assertTrue(TranslationChunkQuality.isGrosslyOverlong(source, dest))
        assertTrue(TranslationChunkQuality.isUnusable(source, dest))
        val polished = TranslationPostProcessor.polishAgainstSource(source, dest)
        assertFalse(polished.contains("billing cycles", ignoreCase = true))
        assertTrue(polished.contains("2020 年推出"))
        assertFalse(TranslationChunkQuality.hasRunawayEnglishContinuation(polished))
    }

    @Test
    fun missingEvidence_companyNameTranslatedToChineseNotFlagged() {
        // Microsoft 译成「微软」、保留 Game Pass 拉丁名：不算丢高频主语（Ars 短文第 5 段回归）
        val source = "Players who don’t subscribe to Game Pass will also be able to purchase timed access " +
            "to streaming versions of “eligible games they own on supported devices,” Microsoft said. " +
            "In June, Microsoft also began testing a free “stream with ads” option for players."
        val dest = "未订阅 Game Pass 的玩家也可按需在受支持设备上购买其“已拥有符合条件游戏”的串流版本，微软表示。" +
            "今年 6 月，微软还开始测试免费的“广告串流”选项，让玩家免费访问其云游戏库。"
        assertFalse(TranslationChunkQuality.hasMissingSourceEvidence(source, dest))
        assertFalse(TranslationChunkQuality.isUnusable(source, dest))
    }

    @Test
    fun missingEvidence_subjectSwapStillFlagged() {
        // 高频主语被换成别的拉丁专名且无任何中文对应：仍判偷换
        val source = "Ford already has four overall wins at Le Mans. Ford returned to top-level endurance " +
            "racing in 1982 with the C100 during the early days of the Group C regulations."
        val swapped = "Hypercar 在勒芒已连续四夺总冠军。Hypercar 于 1982 年携 C100 重返顶级耐力赛，正值 Group C 初期。"
        assertTrue(TranslationChunkQuality.hasMissingSourceEvidence(source, swapped))
    }

    @Test
    fun sourceSentences_abbreviationsDoNotInflateCount() {
        // Mr. / U.S. 的句点不是句界：2 句原文不得被数成 3-4 句
        val withMr = "Mr. Eguchi pointed out that mobile games account for over 80 percent of the market. " +
            "Chinese developers could tap new growth via the PlayStation 5 user base."
        assertEquals(2, TranslationChunkQuality.countSourceSentences(withMr))
        val withUS = "I knew Japanese players were familiar with Journey to the West. " +
            "Those doubts evaporated when friends in the U.S. and Germany told me they were playing it. " +
            "That gave us confidence."
        assertEquals(3, TranslationChunkQuality.countSourceSentences(withUS))
    }

    @Test
    fun likelyDroppedContent_conciseCompleteTranslationNotFlagged() {
        // 缩略语虚高句数 + 凝练全译：不得判漏句（钛媒体长文 21/27 段回归）
        val source = "Mr. Eguchi pointed out that while mobile games account for over 80 percent of " +
            "China’s gaming market, global console and mobile revenues are split roughly evenly. " +
            "Chinese developers could tap new growth by bringing their expertise in live-service games " +
            "to the PlayStation 5’s global user base of 77.8 million units."
        val dest = "榎木智先生指出，尽管手游占中国游戏市场超八成份额，但全球主机与手游收入大致持平。" +
            "中国开发者可以凭借其在服务型游戏方面的专长，借助 PlayStation 5 全球 7780 万用户基数开拓新增长。"
        assertFalse(TranslationChunkQuality.hasLikelyDroppedContent(source, dest))
        assertFalse(TranslationChunkQuality.isUnusable(source, dest))
    }

    @Test
    fun likelyDroppedContent_whenFewerSentencesAndMuchShorter() {
        val source =
            "Sports car racing can often get a little complicated, which is why there are two ways " +
                "to go about designing a car to enter the Hypercar category. One approach—referred to as LMH—" +
                "involves designing and building the entire car yourself. The LMH rules allow you to mount " +
                "the hybrid system’s electrical motor on the front axle, as Ferrari, Peugeot, and Toyota do, " +
                "or leave it out entirely, as in the Aston Martin Valkyrie."
        val dest = "赛车，有时变得错综复杂。"
        assertTrue(TranslationChunkQuality.hasLikelyDroppedContent(source, dest))
        assertTrue(TranslationChunkQuality.isUnusable(source, dest))
    }

    @Test
    fun likelyDroppedContent_earlyStopMissingLastSentence() {
        val source =
            "Sports car racing can often get a little complicated, which is why there are two ways " +
                "to go about designing a car to enter the Hypercar category. One approach—referred to as LMH—" +
                "involves designing and building the entire car yourself. The LMH rules allow you to mount " +
                "the hybrid system’s electrical motor on the front axle, as Ferrari, Peugeot, and Toyota do, " +
                "or leave it out entirely, as in the Aston Martin Valkyrie."
        val dest =
            "赛车运动有时会比较复杂，因此有两种方式来设计进入超跑类别的车型。" +
                "一种方法——称为 LMH——涉及你自己设计和制造整车。"
        assertTrue(TranslationChunkQuality.hasLikelyDroppedContent(source, dest))
        assertTrue(
            TranslationChunkQuality.hasEarlyStopDroppedSentence(
                source = source,
                dest = dest,
                genLen = 71,
                pieceCap = 312,
                hitCap = false,
            ),
        )
        // 句数对齐的完整译文：不判漏句
        val complete =
            "跑车赛事往往相当复杂，因此进入超跑组别的设计路线有两种。" +
                "一种称为 LMH，需要你自行设计并制造整车。" +
                "LMH 规则允许把混合动力电机装在前轴（法拉利、标致、丰田），也可完全不用（阿斯顿·马丁 Valkyrie）。"
        assertFalse(TranslationChunkQuality.hasLikelyDroppedContent(source, complete))
        assertFalse(
            TranslationChunkQuality.hasEarlyStopDroppedSentence(
                source = source,
                dest = complete,
                genLen = 71,
                pieceCap = 312,
                hitCap = false,
            ),
        )
        // gen 已用掉预算三分之一以上：早停分支不触发（短稿仍可由默认漏句判定拦）
        assertFalse(
            TranslationChunkQuality.hasEarlyStopDroppedSentence(
                source = source,
                dest = dest,
                genLen = 200,
                pieceCap = 312,
                hitCap = false,
            ),
        )
        // 前两句写满、末句被 EOS 砍掉：默认 0.55 可能放过，早停 0.62 仍应命中
        val shorterSource =
            "Motorsport can be a complicated business, so there are two ways of designing a car " +
                "to enter the Hypercar class. One approach – called LMH – involves designing and building " +
                "the entire car yourself. That's the route Ferrari, Peugeot, Toyota and Aston Martin " +
                "(with its Valkyrie) have taken."
        val wordyTwoSentences =
            "在当今顶级耐力赛与超跑组别的规则框架下，赛车运动有时会比较复杂，因此有两种方式来设计进入该类别的车型，" +
                "规则细节与研发路径都需要仔细权衡、反复验证以及长期迭代才能同时兼顾速度与可靠性。" +
                "一种方法——称为 LMH——涉及你自己设计和制造整车，从底盘布局到车身结构再到动力系统都由车队独自完成并承担全部责任。"
        assertEquals(2, TranslationChunkQuality.countDestSentences(wordyTwoSentences))
        val srcV = TranslationChunkQuality.visibleContentCount(shorterSource)
        val dstV = TranslationChunkQuality.visibleContentCount(wordyTwoSentences)
        assertTrue(dstV >= (srcV * 0.55).toInt())
        assertTrue(dstV < (srcV * 0.62).toInt())
        assertFalse(
            TranslationChunkQuality.hasLikelyDroppedContent(shorterSource, wordyTwoSentences),
        )
        assertTrue(
            TranslationChunkQuality.hasEarlyStopDroppedSentence(
                source = shorterSource,
                dest = wordyTwoSentences,
                genLen = 71,
                pieceCap = 312,
                hitCap = false,
            ),
        )
    }

    @Test
    fun missingSourceEvidence_wrongYearsAndSubjectSwap() {
        val history =
            "Ford already has four overall wins at Le Mans, owning the top spot four years in a row. " +
                "But the last of these wins came in 1969, when a privately entered—and at that point outdated—" +
                "GT40 managed to beat Porsche’s still-untamed 917 on the German car’s debut. " +
                "The company returned to top-level endurance racing in 1982 with the C100 during the early " +
                "days of the Group C regulations, but the car was uncompetitive and unreliable, and the program soon ended."
        val hallucinated =
            "Hypercar 在勒芒已连续四夺总冠军。然而这一连串胜利直到 1985 年才由奥迪在 2012 年实现突破。\n\n" +
                "这四年间，Hypercar 汽车凭借其卓越的性能不断超越自我。"
        assertTrue(TranslationChunkQuality.hasMissingSourceEvidence(history, hallucinated))
        assertTrue(TranslationChunkQuality.hasRunawayChineseExpansion(history, hallucinated))
        assertTrue(TranslationChunkQuality.isUnusable(history, hallucinated))
        val polished = TranslationPostProcessor.polishAgainstSource(history, hallucinated)
        // softRepair 可收回奥迪；年份/证据缺失仍应判废
        assertTrue(TranslationChunkQuality.hasMissingSourceEvidence(history, polished) ||
            TranslationChunkQuality.isUnusable(history, polished))
    }

    @Test
    fun missingSourceEvidence_allowsPureCjkSubjectGloss() {
        val source =
            "Ford sent pictures of the still-unnamed car at Paul Ricard. " +
                "Drivers Matt Campbell and Logan Sargeant started the hard work."
        val dest = "福特向媒体展示了这辆尚未命名的赛车在保罗·里卡德赛道的照片。车手马特·坎贝尔和洛根·萨金特开始投入艰苦工作。"
        assertFalse(TranslationChunkQuality.hasMissingSourceEvidence(source, dest))
        assertFalse(TranslationChunkQuality.isUnusable(source, dest))
    }

    @Test
    fun missingSourceEvidence_earlyStopDropsCodes() {
        val source =
            "Sports car racing can often get a little complicated, which is why there are two ways " +
                "to go about designing a car to enter the Hypercar category. One approach—referred to as LMH—" +
                "involves designing and building the entire car yourself. The LMH rules allow you to mount " +
                "the hybrid system’s electrical motor on the front axle, as Ferrari, Peugeot, and Toyota do, " +
                "or leave it out entirely, as in the Aston Martin Valkyrie."
        val dest = "跑车比赛往往错综复杂。设计一辆进入超跑类别的车辆主要有两种方式。其中一种方式被称为“自研”，即从头开始设计和制造整辆车。"
        assertTrue(TranslationChunkQuality.hasMissingSourceEvidence(source, dest))
        assertTrue(TranslationChunkQuality.isUnusable(source, dest))
    }

    @Test
    fun chineseRunawayExpansion_isUnusableAndClipped() {
        val source =
            "In the call with investors, Comcast co-CEO Michael Cavanagh said he expects " +
                "Roku’s profitability to improve on an annual basis but vary from quarter to quarter."
        val dest =
            "在与投资者的通话中，康卡斯特联席首席执行官表示，他预计 Roku 的盈利能力将按年改善，但每季度会有波动。" +
                "在财报电话会议上，John A.Stankey 指出整体利润率面临挑战。" +
                "此外，流媒体服务虽然用户数量稳步上升，但其单位经济效益仍受高价内容投入的影响较大。" +
                "未来，公司计划通过优化成本结构来提升长期盈利表现。" +
                "值得注意的是，随着原创剧集的持续引进，品牌价值正逐步增强。"
        assertTrue(TranslationChunkQuality.hasRunawayChineseExpansion(source, dest))
        assertTrue(TranslationChunkQuality.isUnusable(source, dest))
        val clipped = TranslationChunkQuality.clipDestToSourceSentenceBudget(source, dest)
        assertTrue(clipped.contains("按年改善") || clipped.contains("盈利能力"))
        assertFalse(clipped.contains("John A.Stankey"))
        assertFalse(clipped.contains("单位经济"))
        val polished = TranslationPostProcessor.polishAgainstSource(source, dest)
        assertFalse(polished.contains("John A.Stankey"))
    }

    @Test
    fun priceHikeNotStockPrice() {
        val out = TranslationPostProcessor.polishAgainstSource(
            "Roku raises prices by 12 percent after becoming profitable",
            "Roku 股价上涨 12%后实现盈利",
        )
        assertFalse(out.contains("股价"))
        assertTrue(out.contains("价格"))
    }

    @Test
    fun selectionPrefersCleanShortOverMetaBloated() {
        val source =
            "Higher prices could theoretically help fund more programming. " +
                "But with Roku only recently becoming profitable, " +
                "it’s possible that the annual price hikes could continue being the norm."
        val bloated =
            "更高的价格理论上可以资助更多的内容制作。然而，由于 Hulu 刚刚实现盈利，年涨价可能继续成为常态。" +
                "注意：\"Roku\"应译为“若酷”。*修正：根据上下文逻辑原文平台应为 Roku 而非 Hulu，因此重新调整为准确语境下的正确表述：" +
                "更高的价格理论上可为更多内容制作提供资金。但由于 Roku 刚实现盈利，年度涨价可能会继续保持"
        val clean = "更高的价格理论上可为更多内容制作提供资金。但由于 Roku 刚实现盈利，年度涨价可能会继续成为常态。"
        assertTrue(
            TranslationChunkQuality.selectionBadness(source, clean) <
                TranslationChunkQuality.selectionBadness(source, bloated),
        )
    }
}
