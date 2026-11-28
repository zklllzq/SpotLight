package com.xmankevin.lightspot.data.llm.translate

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TranslationEnglishMonthsTest {

    @Test
    fun repair_swapsAdjacentMonthWhenSourceHasDecember() {
        val out = TranslationEnglishMonths.repair(
            "The stopgap runs through early December and expires December 11.",
            "资金延续到 11 月初，并于 11 月 11 日到期。",
        )
        assertFalse(Regex("""(?<!\d)11\s*月""").containsMatchIn(out))
        assertTrue(Regex("""12\s*月""").containsMatchIn(out))
    }

    @Test
    fun repair_earlyAugustNotYearStartAugust() {
        val out = TranslationEnglishMonths.repair(
            "The bill passed in early August.",
            "该法案于年初八月通过。",
        )
        assertFalse(out.contains("年初八月"))
        assertTrue(out.contains("8月初") || out.contains("8 月初"))
    }

    @Test
    fun destCores_earlyAugustPrefersMonthStart() {
        val cores = TranslationEnglishMonths.destCores(8, early = true)
        assertTrue(cores.first().contains("初"))
        assertTrue(cores.any { it.contains("8") || it.contains("八") })
    }
}
