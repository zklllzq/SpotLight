package com.xmankevin.lightspot.data.source

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

import com.xmankevin.lightspot.data.ithome.IthomeEventRepository
import com.xmankevin.lightspot.data.ithome.IthomeEventTimeFormatter
class IthomeEventTimeFormatterTest {

    @Test
    fun formatTimeLines_shows_beijing_suffix() {
        val instant = Instant.parse("2017-03-24T14:00:00+08:00")
        val lines = IthomeEventTimeFormatter.formatTimeLines(
            instant = instant,
            timeZoneValue = 64,
            timeNotDecided = false,
            title = "发布会",
        )
        assertEquals("2017-03-24 14:00", lines.primaryLine)
        assertEquals("(北京时间)", lines.beijingSuffix)
    }

    @Test
    fun formatTimeLines_date_only_when_time_not_decided() {
        val instant = Instant.parse("2022-04-25T15:00:00+08:00")
        val lines = IthomeEventTimeFormatter.formatTimeLines(
            instant = instant,
            timeZoneValue = 64,
            timeNotDecided = true,
            title = "待定",
        )
        assertEquals("2022-04-25", lines.primaryLine)
    }

    @Test
    fun formatTimeLines_date_only_when_title_contains_pending_phrase() {
        val instant = Instant.parse("2022-04-25T15:00:00+08:00")
        val lines = IthomeEventTimeFormatter.formatTimeLines(
            instant = instant,
            timeZoneValue = 64,
            timeNotDecided = false,
            title = "某活动（具体时间待定）",
        )
        assertEquals("2022-04-25", lines.primaryLine)
    }
}

class IthomeEventRepositoryTest {

    private val repo = IthomeEventRepository()

    @Test
    fun parseEventJson_maps_fields() {
        val json = """
            {"ID":1,"Title":"测试发布会","EventPlace":"上海","RealTimeNew":"2017-03-24T14:00:00.0000000+08:00","TimeZone":64,"TimeNotdecided":false,"NewsId":0,"Link":"ithome://event?id=1"}
        """.trimIndent()
        val detail = repo.parseEventJson(json, 1)
        assertNotNull(detail)
        assertEquals("测试发布会", detail!!.title)
        assertEquals("上海", detail.eventPlace)
        assertEquals(64, detail.timeZoneValue)
    }

    @Test
    fun parseEventJson_returns_null_for_empty_title() {
        val json = """{"ID":1,"Title":"","RealTimeNew":"2017-03-24T14:00:00+08:00"}"""
        assertNull(repo.parseEventJson(json, 1))
    }

    @Test
    fun parseLiveJson_maps_state() {
        val json = """{"success":true,"NewsState":2,"NewsTitle":"直播"}"""
        val live = repo.parseLiveJson(json, 99)
        assertNotNull(live)
        assertEquals(2, live!!.newsState)
        assertEquals("正在直播中", live.liveLabel())
    }
}
