package com.xmankevin.lightspot.data.llm.translate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TranslationSessionGlossaryTest {

    @Test
    fun harvest_addsInstitutionWhenDestHasCanonical() {
        val terms = TranslationSessionGlossary.harvest(
            source = "The Senate and OMB reviewed the bill.",
            dest = "参议院和管理和预算办公室审议了该法案。",
            existing = emptyList(),
        )
        assertTrue(terms.any { it.source == "Senate" && it.dest == "参议院" })
        assertTrue(terms.any { it.source == "OMB" && it.dest == "管理和预算办公室" })
        assertFalse(terms.any { it.source.contains("Collins") || it.dest.contains("科林斯") })
        assertFalse(terms.any { it.source.contains("Murray") || it.dest.contains("默里") })
    }

    @Test
    fun applyToDest_replacesLatinOutsideTagsAndKeepsHref() {
        val dest = """<p>The <a href="https://example.com/OMB">OMB</a> met at White House.</p>"""
        val out = TranslationSessionGlossary.applyToDest(
            dest,
            listOf(TranslationGlossaryTerm("OMB", "管理和预算办公室")),
        )
        assertTrue(out.contains("https://example.com/OMB"))
        assertTrue(out.contains("管理和预算办公室"))
        assertFalse(out.contains(">OMB<"))
        assertTrue(out.contains("White House"))
    }

    @Test
    fun applyToDest_doesNotCutWordMiddle() {
        val dest = "The White House issued a statement."
        val out = TranslationSessionGlossary.applyToDest(
            dest,
            listOf(TranslationGlossaryTerm("House", "众议院")),
        )
        assertEquals(dest, out)
    }

    @Test
    fun promptBlock_listsTermsWithoutGoldNames() {
        val block = TranslationSessionGlossary.promptBlock(
            listOf(TranslationGlossaryTerm("OMB", "管理和预算办公室")),
        )
        assertTrue(block.contains("OMB → 管理和预算办公室"))
        assertTrue("prompt 须写死禁止把词条输出为标签", block.contains("禁止把词条写成 HTML 标签"))
        assertFalse(block.contains("Susan"))
        assertFalse(block.contains("Patty"))
    }

    @Test
    fun harvest_skipsSingleOccurrenceCommonEnglishWords() {
        val terms = TranslationSessionGlossary.harvest(
            source = "Despite initial worries over whether Western players would understand the story, the response was positive.",
            dest = "尽管最初担心西方玩家是否能够理解这个故事，但国际反响却异常积极。",
            existing = emptyList(),
        )
        assertFalse("普通英文词不得进词表", terms.any { it.source == "Despite" })
        assertFalse(terms.any { it.source == "Game" })
        assertFalse(terms.any { it.source == "Science" })
    }

    @Test
    fun harvest_keepsRecurringLatinProperNoun() {
        val terms = TranslationSessionGlossary.harvest(
            source = "NextFin reported the story. NextFin editors confirmed it.",
            dest = "NextFin 报道了此事。NextFin 的编辑证实了这一点。",
            existing = emptyList(),
        )
        assertTrue(terms.any { it.source == "NextFin" && it.dest == "NextFin" })
    }

    @Test
    fun harvest_locksPersonNameOnFirstHonorificSighting() {
        val terms = TranslationSessionGlossary.harvest(
            source = "For Mr. Eguchi, the acknowledgment offered a proud moment for the whole team.",
            dest = "对于江口先生而言，这一认可对整个团队来说是一个值得骄傲的时刻。",
            existing = emptyList(),
        )
        assertTrue(terms.any { it.source == "Eguchi" && it.dest == "江口" })
    }

    @Test
    fun harvest_doesNotLockWhenMultipleCjkNameCandidates() {
        val terms = TranslationSessionGlossary.harvest(
            source = "For Mr. Eguchi, the moment was proud and the team celebrated.",
            dest = "对于江口先生而言，这是骄傲时刻。山田先生也在场庆祝。",
            existing = emptyList(),
        )
        assertFalse("候选不唯一时禁止猜锁", terms.any { it.dest == "江口" || it.dest == "山田" })
    }

    @Test
    fun harvest_doesNotLockOrgAsPersonName() {
        val terms = TranslationSessionGlossary.harvest(
            source = "Game Science executed the vision meticulously, and Mr. Feng praised the team.",
            dest = "游戏科学一丝不苟地实现了这一愿景，冯先生表扬了团队。",
            existing = emptyList(),
        )
        assertFalse("机构名不得锁成人名", terms.any { it.source == "Game Science" })
        assertTrue(terms.any { it.source == "Feng" && it.dest == "冯" })
    }

    @Test
    fun repairSpeakerName_unifiesLockedSpeaker() {
        val terms = listOf(TranslationGlossaryTerm("Eguchi", "小泽"))
        val source = "<p><strong>Tatsuo Eguchi:</strong> Everyone was surprised by the reception.</p>"
        val out = TranslationSessionGlossary.repairSpeakerName(
            source,
            "<p>大冢真由美：所有人都对反响感到惊讶。</p>",
            terms,
        )
        assertTrue(out.startsWith("<p>小泽："))
        val already = TranslationSessionGlossary.repairSpeakerName(
            source,
            "<p>小泽：所有人都对反响感到惊讶。</p>",
            terms,
        )
        assertTrue(already.startsWith("<p>小泽："))
    }

    @Test
    fun repairSpeakerName_skipsInterviewerAndUnlockedSpeaker() {
        val terms = listOf(TranslationGlossaryTerm("Eguchi", "小泽"))
        val qSource = "<p><strong>Q:</strong> How was the title perceived at headquarters?</p>"
        val qDest = "<p>问：索尼总部是如何看待这款作品的？</p>"
        assertEquals(qDest, TranslationSessionGlossary.repairSpeakerName(qSource, qDest, terms))
        val otherSource = "<p><strong>Interviewer:</strong> How was the title perceived?</p>"
        assertEquals(qDest, TranslationSessionGlossary.repairSpeakerName(otherSource, qDest, terms))
    }
}
