package com.xmankevin.lightspot.data.prefs

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiProfileDailyCapHintTest {

    @Test
    fun exhausted_when_count_reaches_cap() {
        assertTrue(
            isAiProfileDailyCapExhausted(
                AiProfileSettingsSnapshot(
                    dailyCapTier = AiProfileDailyCapTier.STANDARD,
                    autoIncrementsToday = 3,
                ),
            ),
        )
    }

    @Test
    fun not_exhausted_when_below_cap() {
        assertFalse(
            isAiProfileDailyCapExhausted(
                AiProfileSettingsSnapshot(
                    dailyCapTier = AiProfileDailyCapTier.STANDARD,
                    autoIncrementsToday = 2,
                ),
            ),
        )
    }

    @Test
    fun not_exhausted_when_unlimited() {
        assertFalse(
            isAiProfileDailyCapExhausted(
                AiProfileSettingsSnapshot(
                    dailyCapTier = AiProfileDailyCapTier.UNLIMITED,
                    autoIncrementsToday = 99,
                ),
            ),
        )
    }
}
