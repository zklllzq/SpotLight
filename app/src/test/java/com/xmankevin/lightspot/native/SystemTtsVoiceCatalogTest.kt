package com.xmankevin.lightspot.native

import android.speech.tts.Voice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
class SystemTtsVoiceCatalogTest {

    @Test
    fun isChineseVoice_matchesOemGenderLabelsInName() {
        val voice = Voice(
            "oplus_female_1",
            Locale.US,
            Voice.QUALITY_NORMAL,
            Voice.LATENCY_NORMAL,
            false,
            emptySet(),
        )
        // Robolectric Voice name only — test via package-visible helper on haystack path:
        // use locale + features empty; real OEM uses 女声 in display — covered by select when lang ready.
        assertTrue(
            SystemTtsVoiceCatalog.isChineseVoice(
                Voice("女声-温柔", Locale.ENGLISH, Voice.QUALITY_NORMAL, Voice.LATENCY_NORMAL, false, emptySet()),
            ),
        )
        assertTrue(
            SystemTtsVoiceCatalog.isChineseVoice(
                Voice("男声-标准", Locale.ENGLISH, Voice.QUALITY_NORMAL, Voice.LATENCY_NORMAL, false, emptySet()),
            ),
        )
    }

    @Test
    fun resolveDisplayNameForPreference_mapsFemaleAndMale() {
        assertEquals(
            SystemTtsVoiceCatalog.PREFERENCE_FEMALE_VOICE_DISPLAY_NAME,
            SystemTtsVoiceCatalog.resolveDisplayNameForPreference("female"),
        )
        assertEquals(
            SystemTtsVoiceCatalog.PREFERENCE_MALE_VOICE_DISPLAY_NAME,
            SystemTtsVoiceCatalog.resolveDisplayNameForPreference("male"),
        )
        assertEquals(
            SystemTtsVoiceCatalog.PREFERENCE_MALE_VOICE_DISPLAY_NAME,
            SystemTtsVoiceCatalog.resolveDisplayNameForPreference("M1"),
        )
    }

    @Test
    fun findVoiceByDisplayName_matchesExactAndKeywordFallback() {
        val voices = listOf(
            Voice("中文（温柔女声）", Locale.forLanguageTag("chn"), Voice.QUALITY_NORMAL, Voice.LATENCY_NORMAL, false, emptySet()),
            Voice("中文（明朗男声）", Locale.forLanguageTag("chn"), Voice.QUALITY_NORMAL, Voice.LATENCY_NORMAL, false, emptySet()),
        )
        assertEquals(
            "中文（温柔女声）",
            SystemTtsVoiceCatalog.findVoiceByDisplayName(
                voices,
                SystemTtsVoiceCatalog.PREFERENCE_FEMALE_VOICE_DISPLAY_NAME,
            )?.name,
        )
        assertEquals(
            "中文（明朗男声）",
            SystemTtsVoiceCatalog.findVoiceByDisplayName(
                voices,
                SystemTtsVoiceCatalog.PREFERENCE_MALE_VOICE_DISPLAY_NAME,
            )?.name,
        )
    }

    @Test
    fun selectChineseVoices_whenLangReady_excludesEnglishVoices() {
        val zh = Voice("中文（温柔女声）", Locale.forLanguageTag("chn"), Voice.QUALITY_NORMAL, Voice.LATENCY_NORMAL, false, emptySet())
        val en = Voice("英文（女声）", Locale.US, Voice.QUALITY_NORMAL, Voice.LATENCY_NORMAL, false, emptySet())
        val selected = SystemTtsVoiceCatalog.selectChineseVoices(listOf(zh, en), chineseLangReady = true)
        assertEquals(1, selected.size)
        assertEquals("中文（温柔女声）", selected.single().name)
    }
}
