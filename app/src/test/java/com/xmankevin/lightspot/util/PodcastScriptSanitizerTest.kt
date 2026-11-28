package com.xmankevin.lightspot.data.podcast

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PodcastScriptSanitizerTest {

    @Test
    fun stripLeadingSingleNarrateMeta_removesTypicalConstraintEcho() {
        val raw = "【播客文案｜30000字以内｜口语化表达｜有头有尾】\n大家好，今天我们聊聊……"
        assertEquals("大家好，今天我们聊聊……", PodcastScriptSanitizer.stripLeadingSingleNarrateMeta(raw))
    }

    @Test
    fun stripLeadingSingleNarrateMeta_keepsLegitimateBody() {
        val body = "大家好，欢迎收听本期节目。"
        assertEquals(body, PodcastScriptSanitizer.stripLeadingSingleNarrateMeta(body))
    }

    @Test
    fun stripLeadingSingleNarrateMeta_stripsLineSpeakerPrefixes() {
        val raw = "男：大家好，欢迎收听。\n女：今天我们聊聊 618。"
        assertEquals(
            "大家好，欢迎收听。\n今天我们聊聊 618。",
            PodcastScriptSanitizer.stripLeadingSingleNarrateMeta(raw)
        )
    }

    @Test
    fun stripLeadingSingleNarrateMeta_stripsEmbeddedSpeakerPrefixes() {
        val raw = "大家好。男：今天先聊热点，女：再讲结论。"
        assertEquals(
            "大家好。今天先聊热点，再讲结论。",
            PodcastScriptSanitizer.stripLeadingSingleNarrateMeta(raw)
        )
    }

    @Test
    fun isMetaConstraintBracketLine_detectsPipeStyle() {
        assertTrue(
            PodcastScriptSanitizer.isMetaConstraintBracketLine("【播客文案｜30000字以内｜口语化表达｜有头有尾】")
        )
    }

    @Test
    fun isMetaConstraintBracketLine_doesNotStripThematicBracketTitle() {
        assertFalse(PodcastScriptSanitizer.isMetaConstraintBracketLine("【本期主题：人工智能】"))
    }
}
