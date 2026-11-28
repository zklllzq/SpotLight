package com.xmankevin.lightspot.ui.screens

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class DataCleanupScreenTest {

    @Test
    fun clearArticleInsightDataOnly_runsOptionalPreClearThenInsight() = runBlocking {
        var preCount = 0
        var insightClearCount = 0

        clearArticleInsightDataOnly(
            onBeforeClearInsight = { preCount++ },
            clearInsightData = { insightClearCount++ },
        )

        assertEquals(1, preCount)
        assertEquals(1, insightClearCount)
    }
}
