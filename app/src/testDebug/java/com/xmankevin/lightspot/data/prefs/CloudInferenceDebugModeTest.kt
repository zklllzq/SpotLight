package com.xmankevin.lightspot.data.prefs

import org.junit.Assert.assertEquals
import org.junit.Test

class CloudInferenceDebugModeTest {

    @Test
    fun `fromValue 在空值时回退默认模式`() {
        assertEquals(
            CloudInferenceDebugMode.DEEPSEEK_PLUS_DOUBAO,
            CloudInferenceDebugMode.fromValue(null)
        )
    }

    @Test
    fun `fromValue 可正确解析仅豆包模式`() {
        assertEquals(
            CloudInferenceDebugMode.DOUBAO_ONLY,
            CloudInferenceDebugMode.fromValue("doubao_only")
        )
    }
}
