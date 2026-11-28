package com.xmankevin.lightspot.data.llm.translate

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TranslationSimplifiedChineseTest {

    @Test
    fun preferSimplifiedChinese_convertsTraditionalParagraph() {
        val traditional =
            "有兩種設計超跑進入超車類別的方法。其中一種方法稱為高壓混合動力，涉及自己設計並製造整輛車。"
        val out = TranslationPostProcessor.preferSimplifiedChinese(traditional)
        assertFalse(out.contains("兩"))
        assertFalse(out.contains("種"))
        assertFalse(out.contains("設"))
        assertTrue(out.contains("两") || out.contains("种") || out.contains("设计"))
        assertTrue(out.contains("设计") || out.contains("制造") || out.contains("车辆") || out.contains("两种"))
    }

    @Test
    fun polishAgainstSource_traditionalChunkBecomesSimplified() {
        val source =
            "Sports car racing can often get a little complicated. One approach—referred to as LMH—" +
                "involves designing and building the entire car yourself."
        val dest =
            "賽車比賽有時會變得有些複雜，因此有兩種設計超跑進入超車類別的方法。" +
                "其中一種方法——稱為 LMH——涉及自己設計並製造整輛車。"
        val out = TranslationPostProcessor.polishAgainstSource(source, dest)
        assertFalse(out.contains("兩"))
        assertFalse(out.contains("複雜"))
        assertTrue(out.contains("LMH"))
    }
}
