package com.xmankevin.lightspot.data.llm.translate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TranslationInstitutionGlossaryTest {

    @Test
    fun senate_repairsShangyiyuanOnlyWhenSourceHasSenate() {
        val hit = TranslationInstitutionGlossary.repair(
            "The House adopted the Senate bill.",
            "众议院采纳了上议院的版本。",
        )
        assertFalse(hit.contains("上议院"))
        assertTrue(hit.contains("参议院"))

        val miss = TranslationInstitutionGlossary.repair(
            "The House of Lords is the upper chamber.",
            "上议院是上院。",
        )
        assertEquals("上议院是上院。", miss)
    }

    @Test
    fun house_repairsXiayiyuanButIgnoresWhiteHouseOnly() {
        val hit = TranslationInstitutionGlossary.repair(
            "The House passed the bill after the White House comment.",
            "下议院通过了该法案。",
        )
        assertTrue(hit.contains("众议院"))
        assertFalse(hit.contains("下议院"))

        val whiteOnly = TranslationInstitutionGlossary.repair(
            "The White House announced the rule.",
            "下议院宣布了规则。",
        )
        assertTrue(whiteOnly.contains("下议院"))
    }

    @Test
    fun omb_expandsTruncatedOfficeButLeavesTing() {
        val truncated = TranslationInstitutionGlossary.repair(
            "Office of Management and Budget (OMB) issued the rule.",
            "管理办公室实施新规则。",
        )
        assertTrue(truncated.contains("管理和预算办公室"))

        val ting = TranslationInstitutionGlossary.repair(
            "OMB issued the rule.",
            "管理办公厅实施新规则。",
        )
        assertEquals("管理办公厅实施新规则。", ting)
    }
}
