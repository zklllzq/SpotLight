package com.xmankevin.lightspot.data.prefs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class AiCapabilityTest {

    @Test
    fun `fromKey 能解析能力`() {
        val capability = AiCapability.fromKey("article_quick_read")
        assertNotNull(capability)
        assertEquals(ModelChoice.ON_DEVICE_WHEN_OFFLINE, capability?.defaultChoice)
    }

    @Test
    fun `grouped 包含四个功能域`() {
        val grouped = AiCapability.grouped()
        assertEquals(true, grouped.keys.contains("单篇阅读"))
        assertEquals(true, grouped.keys.contains("信息流整理"))
        assertEquals(true, grouped.keys.contains("主题分析"))
        assertEquals(true, grouped.keys.contains("研究工具"))
    }
}

