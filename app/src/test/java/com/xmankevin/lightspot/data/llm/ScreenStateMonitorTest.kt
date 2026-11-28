package com.xmankevin.lightspot.data.llm

import androidx.core.content.ContextCompat
import org.junit.Assert.assertEquals
import org.junit.Test

import com.xmankevin.lightspot.data.llm.orchestration.screenStateSystemBroadcastExportFlag
class ScreenStateMonitorTest {

    @Test
    fun systemScreenBroadcastsMustBeExported() {
        assertEquals(ContextCompat.RECEIVER_EXPORTED, screenStateSystemBroadcastExportFlag())
    }
}
