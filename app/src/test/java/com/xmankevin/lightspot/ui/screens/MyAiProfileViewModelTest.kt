package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.data.prefs.AiProfileDailyCapTier
import com.xmankevin.lightspot.data.prefs.AiProfileDebounceTier
import com.xmankevin.lightspot.data.prefs.displayLabel
import org.junit.Assert.assertEquals
import org.junit.Test

class MyAiProfileViewModelTest {

    @Test
    fun debounceTierDisplayLabels() {
        assertEquals("立即", AiProfileDebounceTier.IMMEDIATE.displayLabel())
        assertEquals("标准（30 秒）", AiProfileDebounceTier.STANDARD.displayLabel())
        assertEquals("仅手动", AiProfileDebounceTier.MANUAL_ONLY.displayLabel())
    }

    @Test
    fun dailyCapTierDisplayLabels() {
        assertEquals("不限", AiProfileDailyCapTier.UNLIMITED.displayLabel())
        assertEquals("标准（3 次/日）", AiProfileDailyCapTier.STANDARD.displayLabel())
    }
}
