package com.xmankevin.lightspot.data.remote

import com.xmankevin.lightspot.data.json.LightSpotJsonEngine
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.boolean

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VolcEngineTtsApiSessionConfigTest {

    @Test
    fun `单人旁白启用 head_music 且同一音色占满双说话人槽位`() {
        val params = VolcEngineTtsApi.buildPodcastSessionReqParams(
            VolcEngineTtsApi.PodcastSessionConfig(
                inputId = "task1",
                inputText = "正文",
                useHeadMusic = true,
                promptText = VolcEngineTtsApi.PROMPT_SINGLE_NARRATE,
                speakers = listOf(VolcPodcastVoices.FEMALE_HOST),
                voiceType = "zh_female",
            ),
        )

        assertTrue(params.getValue("use_head_music").jsonPrimitive.boolean)
        assertEquals(VolcEngineTtsApi.PROMPT_SINGLE_NARRATE, params.getValue("prompt_text").jsonPrimitive.content)
        val speakerInfo = params.getValue("speaker_info").jsonObject
        assertFalse(speakerInfo.getValue("random_order").jsonPrimitive.boolean)
        val speakers = speakerInfo.getValue("speakers").jsonArray
        assertEquals(2, speakers.size)
        assertEquals(VolcPodcastVoices.FEMALE_HOST, speakers[0].jsonPrimitive.content)
        assertEquals(VolcPodcastVoices.FEMALE_HOST, speakers[1].jsonPrimitive.content)
        assertEquals("zh_female", params.getValue("voice_type").jsonPrimitive.content)
    }

    @Test
    fun `only_nlp_text 写入 input_info`() {
        val params = VolcEngineTtsApi.buildPodcastSessionReqParams(
            VolcEngineTtsApi.PodcastSessionConfig(
                inputId = "task3",
                inputText = "正文",
                useHeadMusic = false,
                onlyNlpText = true,
            ),
        )

        assertTrue(params.getValue("input_info").jsonObject.getValue("only_nlp_text").jsonPrimitive.boolean)
    }

    @Test
    fun `双人对话启用 head_music 且两位说话人`() {
        val params = VolcEngineTtsApi.buildPodcastSessionReqParams(
            VolcEngineTtsApi.PodcastSessionConfig(
                inputId = "task2",
                inputText = "正文",
                useHeadMusic = true,
                speakers = listOf(VolcPodcastVoices.FEMALE_HOST, VolcPodcastVoices.MALE_HOST),
                voiceType = "multi",
            ),
        )

        assertTrue(params.getValue("use_head_music").jsonPrimitive.boolean)
        assertEquals("multi", params.getValue("voice_type").jsonPrimitive.content)
        val speakers = params.getValue("speaker_info").jsonObject.getValue("speakers").jsonArray
        assertEquals(2, speakers.size)
        assertEquals(VolcPodcastVoices.FEMALE_HOST, speakers[0].jsonPrimitive.content)
        assertEquals(VolcPodcastVoices.MALE_HOST, speakers[1].jsonPrimitive.content)
    }
}
