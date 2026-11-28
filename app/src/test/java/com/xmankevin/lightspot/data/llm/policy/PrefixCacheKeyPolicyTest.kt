package com.xmankevin.lightspot.data.llm.policy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class PrefixCacheKeyPolicyTest {
    @Test
    fun sameTaskAndPrompt_shareKey() {
        val a = PrefixCacheKeyPolicy.key("summary", "资讯摘要助手")
        val b = PrefixCacheKeyPolicy.key("summary", "资讯摘要助手")
        assertEquals(a, b)
    }

    @Test
    fun differentPrompt_doesNotShareKey() {
        val daily = PrefixCacheKeyPolicy.key("summary", "每日简报指令")
        val weekly = PrefixCacheKeyPolicy.key("summary", "7 天档案指令")
        assertNotEquals(daily, weekly)
    }
}
