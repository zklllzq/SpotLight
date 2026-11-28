package com.xmankevin.lightspot.data.remote

import com.xmankevin.lightspot.data.prefs.PodcastStyle
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DailyBroadcastPromptTest {
    @Test
    fun dailyPromptRequiresLeadItemsAndFormalClose() {
        val text = VolcPodcastPrompt.buildPromptText(
            style = PodcastStyle.DUAL_DIALOGUE,
            maxChars = 800,
            dailyBroadcast = true,
        )
        assertTrue(text.contains("导语"))
        assertTrue(text.contains("收束"))
        assertTrue(text.contains("新闻联播"))
    }

    @Test
    fun ordinaryPromptDoesNotAddDailyBroadcast() {
        val text = VolcPodcastPrompt.buildPromptText(
            style = PodcastStyle.SINGLE_NARRATE,
            maxChars = 800,
            dailyBroadcast = false,
        )
        assertFalse(text.contains("每日重点播报"))
    }
}
