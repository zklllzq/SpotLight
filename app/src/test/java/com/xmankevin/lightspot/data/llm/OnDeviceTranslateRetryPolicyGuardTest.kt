package com.xmankevin.lightspot.data.llm

import com.xmankevin.lightspot.test.guard.hasText
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.data.llm.translate.TranslationChunkQuality
import com.xmankevin.lightspot.data.llm.translate.TranslationPostProcessor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.llm.engine.generateWithTimeout
import com.xmankevin.lightspot.data.llm.favoritesummary.FavoriteSummaryRunner
import com.xmankevin.lightspot.data.llm.translate.OnDeviceTranslateDraft
import com.xmankevin.lightspot.data.llm.translate.OnDeviceTranslateDraftStore
import com.xmankevin.lightspot.data.llm.translate.OnDeviceTranslatePackPolicy
import com.xmankevin.lightspot.data.llm.translate.OnDeviceTranslateRetryPolicy
import com.xmankevin.lightspot.data.llm.translate.OnDeviceTranslateUnitGate
import com.xmankevin.lightspot.data.llm.translate.TranslateChunkPacing
import com.xmankevin.lightspot.data.llm.translate.TranslationParagraphCommit
import com.xmankevin.lightspot.data.llm.translate.TranslationRunner
class OnDeviceTranslateRetryPolicyGuardTest {

    @Test
    fun articleWideAttempts_isSinglePass() {
        assertEquals(1, OnDeviceTranslateRetryPolicy.ARTICLE_WIDE_ATTEMPTS)
        assertEquals(0 until 1, OnDeviceTranslateRetryPolicy.articleWideAttemptRange())
    }

    @Test
    fun onDeviceTranslateLoops_usePolicyRange_notHardcodedTriple() {
        val runner = SourceGuard.read("data/llm/translate/TranslationRunner.kt")
        val onDeviceMarkers = listOf(
            "translateToSystemLanguage(端侧)",
            "translateToSystemLanguageWithHtml(端侧)",
            "translateToSystemLanguageWithPlaceholders(端侧)",
        )
        for (marker in onDeviceMarkers) {
            val idx = runner.indexOf(marker)
            assertTrue("找不到 $marker", idx >= 0)
            val window = runner.substring((idx - 400).coerceAtLeast(0), (idx + 80).coerceAtMost(runner.length))
            assertTrue(
                "$marker 须走 OnDeviceTranslateRetryPolicy.articleWideAttemptRange",
                window.hasCode("OnDeviceTranslateRetryPolicy.articleWideAttemptRange()"),
            )
            assertFalse(
                "$marker 不得再写 for (emptyAttempt in 0..2)",
                window.hasCode("for (emptyAttempt in 0..2)"),
            )
        }
        val favorite = SourceGuard.read("data/llm/favoritesummary/FavoriteSummaryRunner.kt")
        assertTrue(
            "收藏等其它能力仍可 0..2，不得被误伤删光",
            favorite.hasCode("for (emptyAttempt in 0..2)"),
        )
    }

    @Test
    fun translateChunked_packsOneParagraphAndPacesWithoutTouchingQueue() {
        val runner = SourceGuard.read("data/llm/translate/TranslationRunner.kt")
        assertTrue(runner.hasCode("OnDeviceTranslatePackPolicy.generateUnits"))
        assertFalse(
            "翻译不得再把相邻短段收成大包",
            runner.hasCode("TranslationChunkSplitter.mergeAdjacentUnits"),
        )
        assertTrue(runner.hasCode("paceOnDeviceTranslateChunk"))
        assertTrue(runner.hasCode("TranslationParagraphCommit.isCommitted"))
        assertTrue(runner.hasText("mark and continue"))
        val queue = SourceGuard.read("data/llm/OnDeviceTaskQueue.kt")
        assertFalse(
            "翻译过热不得改 OnDeviceTaskQueue 暂停/间隔",
            queue.hasCode("TranslateChunkPacing"),
        )
        val generateWindow = SourceGuard.read("data/llm/engine/LlmOnDeviceGenerate.kt")
        assertFalse(
            "不得在 generateWithTimeout 共路加翻译节流",
            generateWindow.hasCode("TranslateChunkPacing") || generateWindow.hasCode("paceOnDeviceTranslateChunk"),
        )
    }

    @Test
    fun charRepeatUnit_isRetriedLocally() {
        val garbage = "的的的的的的的的的的的的的的的的的的的的"
        assertTrue(OnDeviceTranslateRetryPolicy.shouldRetryPackedUnit(garbage))
        assertTrue(OnDeviceTranslateRetryPolicy.shouldRetryPackedUnit(""))
        assertFalse(OnDeviceTranslateRetryPolicy.shouldRetryPackedUnit("这是一段正常的译文，包含足够信息。"))
    }

    @Test
    fun unitLooksBad_flagsRunawayEvenWhenHtmlLengthPasses() {
        val source =
            "In the call with investors, Comcast co-CEO Michael Cavanagh said he expects " +
                "Roku’s profitability to improve on an annual basis but vary from quarter to quarter."
        val runaway =
            "在与投资者的通话中，康卡斯特联席首席执行官表示，他预计 Roku 的盈利能力将按年改善，但每季度会有波动。" +
                "在财报电话会议上，John A.Stankey 指出整体利润率面临挑战。" +
                "此外，流媒体服务虽然用户数量稳步上升，但其单位经济效益仍受高价内容投入的影响较大。" +
                "未来，公司计划通过优化成本结构来提升长期盈利表现。" +
                "值得注意的是，随着原创剧集的持续引进，品牌价值正逐步增强。"
        assertTrue(OnDeviceTranslateRetryPolicy.unitLooksBad(source, runaway, isHtml = false))
        assertTrue(OnDeviceTranslateRetryPolicy.unitLooksBad("<p>$source</p>", "<p>$runaway</p>", isHtml = true))
        val good = "在与投资者的通话中，康卡斯特联席首席执行官表示，他预计 Roku 的盈利能力将按年改善，但每季度会有波动。"
        assertFalse(OnDeviceTranslateRetryPolicy.unitLooksBad(source, good, isHtml = false))
    }

    @Test
    fun pickUsableTranslationChunk_bothUnusableReturnsNull() {
        val source =
            "Ford already has four overall wins at Le Mans, owning the top spot four years in a row. " +
                "But the last of these wins came in 1969, when a privately entered—and at that point outdated—" +
                "GT40 managed to beat Porsche’s still-untamed 917 on the German car’s debut. " +
                "The company returned to top-level endurance racing in 1982 with the C100 during the early " +
                "days of the Group C regulations, but the car was uncompetitive and unreliable, and the program soon ended."
        val first =
            "Hypercar 在勒芒已连续四夺总冠军。然而这一连串胜利直到 1985 年才由奥迪在 2012 年实现突破。\n\n" +
                "这四年间，Hypercar 汽车凭借其卓越的性能不断超越自我。"
        val second = first +
            "\n\n未来公司将持续优化成本结构并提升长期盈利表现。值得注意的是品牌价值正逐步增强。"
        assertTrue(
            TranslationChunkQuality.isUnusable(
                source,
                TranslationPostProcessor.polishAgainstSource(source, first),
            ),
        )
        assertTrue(
            TranslationChunkQuality.isUnusable(
                source,
                TranslationPostProcessor.polishAgainstSource(source, second),
            ),
        )
        assertEquals(
            null,
            OnDeviceTranslateRetryPolicy.pickUsableTranslationChunk(source, first, second),
        )
        val lessBad = OnDeviceTranslateRetryPolicy.lessBadTranslationChunk(source, first, second)
        assertTrue(lessBad.isNotBlank())
        assertTrue(lessBad.length <= second.length)
    }

    @Test
    fun packedUnitsStillBad_doesNotRefuseWhenSomeUnitsCommitted() {
        val source =
            "In the call with investors, Comcast co-CEO Michael Cavanagh said he expects " +
                "Roku’s profitability to improve on an annual basis but vary from quarter to quarter."
        val runaway =
            "在与投资者的通话中，康卡斯特联席首席执行官表示，他预计 Roku 的盈利能力将按年改善，但每季度会有波动。" +
                "在财报电话会议上，John A.Stankey 指出整体利润率面临挑战。" +
                "此外，流媒体服务虽然用户数量稳步上升，但其单位经济效益仍受高价内容投入的影响较大。" +
                "未来，公司计划通过优化成本结构来提升长期盈利表现。"
        val goodSrc = "The company announced a quarterly profit and outlined its next product cycle."
        val goodDst = "该公司公布了季度利润，并概述了下一轮产品周期。"
        val allBad = OnDeviceTranslateDraft(
            link = "https://example.com/runaway",
            sourceFingerprint = "fp",
            isHtml = false,
            joinWith = "\n\n",
            translatedTitle = "题",
            sourceUnits = listOf(source),
            destUnits = listOf(runaway),
            failedArticleGuard = true,
        )
        assertTrue(OnDeviceTranslateRetryPolicy.packedUnitsStillBad(allBad))
        assertTrue(OnDeviceTranslateRetryPolicy.shouldRefuseArticleSuccess(allBad))
        val mixed = allBad.copy(
            sourceUnits = listOf(goodSrc, source),
            destUnits = listOf(goodDst, runaway),
        )
        assertTrue(OnDeviceTranslateRetryPolicy.packedUnitsStillBad(mixed))
        assertFalse(OnDeviceTranslateRetryPolicy.shouldRefuseArticleSuccess(mixed))
        assertFalse(OnDeviceTranslateRetryPolicy.packedUnitsStillBad(null))
        assertFalse(OnDeviceTranslateRetryPolicy.shouldRefuseArticleSuccess(null))
    }

    @Test
    fun regenerateIndices_onlyBadPackedUnits() {
        OnDeviceTranslateDraftStore.clearAllForTests()
        val goodSrc = "The company announced a quarterly profit and outlined its next product cycle."
        val goodDst = "该公司公布了季度利润，并概述了下一轮产品周期。"
        val badSrc = "This paragraph explains the regulatory background in several sentences for coverage."
        val badDst = "的的的的的的的的的的的的的的的的的的的的"
        val indices = OnDeviceTranslateRetryPolicy.indicesToRegenerate(
            sourceUnits = listOf(goodSrc, badSrc),
            destUnits = listOf(goodDst, badDst),
            isHtml = false,
        )
        assertEquals(listOf(1), indices)
        val draft = OnDeviceTranslateDraft(
            link = "https://example.com/a",
            sourceFingerprint = OnDeviceTranslateRetryPolicy.sourceFingerprint("t", "b", false, "\n\n"),
            isHtml = false,
            joinWith = "\n\n",
            translatedTitle = "标题",
            sourceUnits = listOf(goodSrc, badSrc),
            destUnits = listOf(goodDst, badDst),
            failedArticleGuard = true,
        )
        assertEquals(listOf(1), OnDeviceTranslateRetryPolicy.regenerateIndicesForDraft(draft, isHtml = false))
    }

    @Test
    fun failedGuard_withoutFlaggedUnit_retriesWeakestOnly() {
        val src0 = "Hello world, this is a short note about shipping."
        val dst0 = "你好世界，这是一则关于发货的短讯，内容完整。"
        val src1 = "Hello world, this is a much longer note with more words about shipping schedules and warehouse coverage."
        val dst1 = "你好世界，这是一则关于发货计划与仓库覆盖情况的更详细说明，内容完整。"
        assertTrue(OnDeviceTranslateRetryPolicy.indicesToRegenerate(listOf(src0, src1), listOf(dst0, dst1), false).isEmpty())
        val draft = OnDeviceTranslateDraft(
            link = "https://example.com/b",
            sourceFingerprint = "x",
            isHtml = false,
            joinWith = "\n\n",
            translatedTitle = "t",
            sourceUnits = listOf(src0, src1),
            destUnits = listOf(dst0, dst1),
            failedArticleGuard = true,
        )
        val regen = OnDeviceTranslateRetryPolicy.regenerateIndicesForDraft(draft, isHtml = false)
        assertEquals(listOf(OnDeviceTranslateRetryPolicy.weakestUnitIndex(listOf(src0, src1), listOf(dst0, dst1))), regen)
        assertEquals(1, regen.single())
    }

    @Test
    fun fingerprint_stableAndDraftMatchesLink() {
        OnDeviceTranslateDraftStore.clearAllForTests()
        val fp = OnDeviceTranslateRetryPolicy.sourceFingerprint("标题", "<p>body</p>", true, "")
        assertEquals(fp, OnDeviceTranslateRetryPolicy.sourceFingerprint("标题", "<p>body</p>", true, ""))
        assertTrue(fp != OnDeviceTranslateRetryPolicy.sourceFingerprint("标题", "<p>other</p>", true, ""))
        val draft = OnDeviceTranslateDraft(
            link = "https://example.com/c",
            sourceFingerprint = fp,
            isHtml = true,
            joinWith = "",
            translatedTitle = "译题",
            sourceUnits = listOf("<p>body</p>"),
            destUnits = listOf("<p>正文</p>"),
        )
        OnDeviceTranslateDraftStore.put(draft)
        assertEquals(draft, OnDeviceTranslateDraftStore.matching("https://example.com/c", fp))
        assertEquals(null, OnDeviceTranslateDraftStore.matching("https://example.com/c", "nope"))
        OnDeviceTranslateDraftStore.markFailedArticleGuard("https://example.com/c", fp)
        assertTrue(OnDeviceTranslateDraftStore.matching("https://example.com/c", fp)?.failedArticleGuard == true)
        val failed = requireNotNull(OnDeviceTranslateDraftStore.matchingByLink("https://example.com/c"))
        assertEquals(
            failed,
            OnDeviceTranslateDraftStore.matchingForRetry(
                link = "https://example.com/c",
                fingerprint = "other-body-from-retry",
                packedUnits = listOf("<p>different</p>"),
            ),
        )
        assertTrue(
            OnDeviceTranslateRetryPolicy.shouldReuseDraftPackedUnits(
                failed,
                incomingPacked = listOf("<p>different</p>"),
                incomingFingerprint = "other-body-from-retry",
            ),
        )
        OnDeviceTranslateDraftStore.clear("https://example.com/c")
        assertEquals(null, OnDeviceTranslateDraftStore.matching("https://example.com/c", fp))
    }

    @Test
    fun translateChunked_reusesDraftAndDoesNotProbeReadyCacheAsStage() {
        val runner = SourceGuard.read("data/llm/translate/TranslationRunner.kt")
        val router = SourceGuard.read("data/llm/engine/LlmEngineLoad.kt") +
            SourceGuard.read("data/llm/engine/LlmOpenClWarmup.kt") +
            SourceGuard.read("data/llm/LlmTaskRouter.kt")
        assertTrue(runner.hasCode("OnDeviceTranslateDraftStore.matchingForRetry"))
        assertTrue(
            "生成侧重试与提交侧落下须共用 OnDeviceTranslateUnitGate",
            runner.hasCode("OnDeviceTranslateUnitGate.evaluate"),
        )
        assertTrue(runner.hasCode("OnDeviceTranslateRetryPolicy.shouldRefuseArticleSuccess"))
        assertTrue(runner.hasCode("regenerateIndicesForDraft"))
        assertTrue(runner.hasCode("finishOnDeviceTranslatedPair"))
        assertTrue(runner.hasText("partial success committed="))
        assertTrue(runner.hasText("retry both unusable, mark failed"))
        assertFalse(
            "有好段时禁止整篇 refuse success",
            runner.hasCode("packed units still unusable, refuse success"),
        )
        assertFalse(
            "禁止超限草稿整盘丢掉",
            runner.hasCode("drop oversized draft pack"),
        )
        assertFalse(
            "两边都烂时禁止再按长度拣长垃圾",
            runner.hasCode("secondOut.length >= firstOut.length"),
        )
        assertFalse(
            "就绪探针不得再写「加载后/生成前」用户阶段",
            router.hasText("OpenCL 缓存（加载后）") || router.hasText("OpenCL 缓存（生成前）") ||
                router.hasText("OpenCL 缓存（驻留）"),
        )
        assertTrue(router.hasText("OpenCL 缓存（已还原）"))
        assertTrue(runner.hasCode("OnDeviceTranslatePackPolicy.generateUnits"))
    }

    @Test
    fun thermalPacing_onlyWhenThrottled() {
        assertEquals(0L, TranslateChunkPacing.extraDelayMs(thermalThrottled = false))
        assertEquals(
            TranslateChunkPacing.THERMAL_YIELD_DELAY_MS,
            TranslateChunkPacing.extraDelayMs(thermalThrottled = true),
        )
    }

}
