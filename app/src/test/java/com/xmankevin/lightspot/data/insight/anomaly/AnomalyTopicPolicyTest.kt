package com.xmankevin.lightspot.data.insight.anomaly

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AnomalyTopicPolicyTest {
    private val railway = listOf("网传“铁路畅行积分12月31日统一清零”不实")

    @Test
    fun datesAreWholeOrAbsent() {
        assertEquals("铁路畅行积分统一清零", named("铁路畅行积分统一清零"))
        assertEquals("铁路畅行积分12月31日统一清零", named("铁路畅行积分12月31日统一清零"))
        assertEquals("铁路畅行积分 12 月 31 日清零", named("铁路畅行积分 12 月 31 日清零"))
        listOf("铁路畅行积分12月3", "铁路畅行积分12月3清零", "铁路畅行积分12月清零", "铁路畅行积分31日清零", "铁路畅行积分12月30日清零")
            .forEach { assertNull(it, named(it)) }
    }

    @Test
    fun fragmentsAreNotTopics() {
        listOf(
            "对腾龙的收购提案", "的核心逻辑", "被严重误读了", "索尼收购腾龙的", "索尼收购腾龙，原计划", "索尼收购⋯", "芯片", "OpenAI", "",
            "铁路畅行会员积分将于年底统一清零作废",
        ).forEach { assertNull(it, AnomalyTopicPolicy.qualify(it)) }
        assertEquals("索尼收购腾龙", AnomalyTopicPolicy.qualify("“索尼收购腾龙”。"))
        assertEquals("对华关税上调", AnomalyTopicPolicy.qualify("对华关税上调"))
    }

    @Test
    fun namesMustComeFromTheTitles() {
        assertNull(named("美联储宣布降息"))
        assertNull(named("铁路畅行积分清零90%"))
        assertNull(named("铁路积分清零不实"))
        assertNull(AnomalyTopicPolicy.qualifyNamed("索尼收购腾龙反转", AnomalyAlert.Kind.REVERSAL, listOf("索尼撤回对腾龙的收购提案")))
    }

    private fun named(raw: String) = AnomalyTopicPolicy.qualifyNamed(raw, AnomalyAlert.Kind.DEBUNK, railway)
}
