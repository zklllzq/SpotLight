package com.xmankevin.lightspot.data.llm.inboxtriage

import android.util.Log
import com.xmankevin.lightspot.data.insight.anomaly.AnomalyAlert
import com.xmankevin.lightspot.data.insight.anomaly.AnomalyStatsEngine
import com.xmankevin.lightspot.data.model.FeedItem
import io.mockk.every
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class InboxTriageAnomalyTopicNamingTest {
    private val railway = item("网传“铁路畅行积分12月31日统一清零”不实", "https://a.example/rail")
    private val tamron = item("索尼撤回对腾龙的收购提案，原计划将其收购为全资子公司", "https://b.example/sony")
    private val plain = listOf(item("今日要闻三则", "https://c.example/1"), item("本周天气预报", "https://c.example/2"))

    @Before
    fun setUp() {
        mockkStatic(Log::class)
        every { Log.w(any<String>(), any<String>()) } returns 0
    }

    @After
    fun tearDown() = unmockkStatic(Log::class)

    @Test
    fun modelNamesEveryGroup() {
        val (alerts, prompts) = run(listOf(railway, tamron) + plain, "1|铁路畅行积分统一清零\n2|索尼收购腾龙")
        assertEquals(listOf("本批出现「铁路畅行积分统一清零」辟谣", "本批出现「索尼收购腾龙」反转"), alerts.map { it.text })
        assertEquals("铁路畅行积分12月31日统一清零 辟谣", alerts.first().searchQuery)
        assertEquals(1, prompts.size)
        assertTrue(railway.title in prompts.single())
    }

    @Test
    fun cutDateIsAskedAgainAndOnlyForThatGroup() {
        val (alerts, prompts) = run(
            listOf(railway, tamron) + plain,
            "1|铁路畅行积分12月3\n2|索尼收购腾龙",
            "1|铁路畅行积分统一清零",
        )
        assertEquals(2, alerts.size)
        assertEquals(2, prompts.size)
        assertFalse(tamron.title in prompts.last())
    }

    @Test
    fun noQualifiedTopicMeansNoGroup() {
        val refused = run(listOf(railway) + plain, "1|无")
        assertTrue(refused.first.isEmpty())
        assertEquals(1, refused.second.size)
        val failed = run(listOf(railway) + plain, "", "")
        assertTrue(failed.first.isEmpty())
        assertEquals(2, failed.second.size)
    }

    @Test
    fun ordinaryBatchNeverCallsTheModel() {
        assertTrue(run(plain + item("新书上架", "https://c.example/3")).second.isEmpty())
    }

    @Test
    fun rewordedNameKeepsTheSameIdentity() {
        val items = listOf(railway) + plain
        val first = run(items, "1|铁路畅行积分统一清零").first.single()
        val second = run(items, "1|铁路积分统一清零").first.single()
        assertEquals(first.signature, second.signature)
    }

    private fun run(items: List<FeedItem>, vararg replies: String): Pair<List<AnomalyAlert>, List<String>> = runBlocking {
        val prompts = mutableListOf<String>()
        val alerts = nameInboxTriageAnomalyAlerts(items, AnomalyStatsEngine().computeSummary(items)) { _, user, _ ->
            prompts += user
            replies[prompts.size - 1]
        }
        alerts to prompts
    }

    private fun item(title: String, link: String) =
        FeedItem(title = title, link = link, description = "", pubDate = "", source = "测试来源")
}
