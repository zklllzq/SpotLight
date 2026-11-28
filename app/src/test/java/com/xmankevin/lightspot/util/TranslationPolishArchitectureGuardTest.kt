package com.xmankevin.lightspot.data.llm.translate

import com.xmankevin.lightspot.test.guard.hasText
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 锁住译文落地架构：月 / 机构表 / 锚点词核 / 过碎合并；禁止再叠单篇金句。
 */
class TranslationPolishArchitectureGuardTest {

    private val mainTranslate = listOf(
        SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/data/llm/translate"),
        SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/data/llm/translate"),
    ).first { it.isDirectory }

    private val pipelineFiles = listOf(
        "TranslationPostProcessor.kt",
        "TranslationChunkQuality.kt",
        "TranslationEnglishMonths.kt",
        "TranslationInstitutionGlossary.kt",
        "TranslationLinkLexicon.kt",
        "TranslatedHtmlOverSplit.kt",
        "TranslatedHtmlParagraphBoundary.kt",
        "HtmlLinkParser.kt",
    )

    private val forbiddenGold = listOf(
        "帕特·默里",
        "帕蒂·默里",
        "苏珊·柯林斯",
        "阻挠拨款",
        "这在近年来",
        "通过了一项临时措施",
        "被广泛批评为对科学",
        "保持政府开会",
        "Patty Murray",
        "Susan Collins",
        "verbalAnchorNeedles",
        "softRepairThisIsRecentYears",
        "softRepairBlockingPoliticalControlOfGrants",
        "softRepairUsCongressTerms",
        "softRepairOmbOfficeName",
    )

    @Test
    fun polishPipeline_hasNoArticleSpecificGold() {
        for (name in pipelineFiles) {
            val text = File(mainTranslate, name).readCode()
            for (gold in forbiddenGold) {
                assertFalse("$name 不得再写单篇金句/旧函数 $gold", text.contains(gold))
            }
        }
    }

    @Test
    fun polishAgainstSource_callsMonthAndInstitutionLayers() {
        val polish = File(mainTranslate, "TranslationPostProcessor.kt").readCode()
        assertTrue(polish.hasCode("TranslationEnglishMonths.repair"))
        assertTrue(polish.hasCode("TranslationInstitutionGlossary.repair"))
        val attach = File(mainTranslate, "HtmlLinkParser.kt").readCode()
        assertTrue(attach.hasCode("TranslationLinkLexicon.destCoresForAnchor"))
        val builder = SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/data/llm/translate/TranslationHtml.kt").readCode()
        assertTrue(builder.hasCode("TranslatedHtmlOverSplit.mergeContinuationParagraphs"))
        assertTrue(builder.hasCode("hasMultipleTopParagraphs"))
        assertFalse(
            "套链不得在 Realign 之后再过碎合并",
            attach.hasCode("TranslatedHtmlOverSplit.mergeContinuationParagraphs"),
        )
    }

    @Test
    fun overSplit_and_realign_share_boundary_noShapePatches() {
        val overSplit = File(mainTranslate, "TranslatedHtmlOverSplit.kt").readCode()
        val boundary = File(mainTranslate, "TranslatedHtmlParagraphBoundary.kt").readCode()
        val realign = SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/data/llm/translate/TranslatedHtmlParagraphRealign.kt").readCode()
        assertTrue(overSplit.hasCode("TranslatedHtmlParagraphBoundary.isTrustedBreakBetween"))
        assertTrue(realign.hasCode("TranslatedHtmlParagraphBoundary.snapBreakIndex"))
        assertTrue(boundary.hasCode("SENTENCE_STOPS") || boundary.hasText("。"))
        assertFalse("Realign 不得再按比例硬切", realign.hasCode("SentenceEndChars"))
        assertFalse("Realign 不得把找不到的切点 coerce 成硬切", realign.hasCode("snapPlainTextSplitBoundary"))
        val forbiddenShapes = listOf(
            "PARTY_AFFILIATION",
            "endsWithDanglingOpenParen",
            "startsWithPartyAffiliationParen",
            "startsAsPunctuationContinuation",
            "openParenUnclosed",
            "共和党",
            "民主党",
        )
        for (shape in forbiddenShapes) {
            assertFalse("OverSplit 不得再认外形 $shape", overSplit.contains(shape))
            assertFalse("Boundary 不得再认外形 $shape", boundary.contains(shape))
        }
    }
}
