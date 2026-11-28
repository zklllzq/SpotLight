package com.xmankevin.lightspot.data.ithome
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * IT 之家日程 TimeZone 值 → 固定 UTC 偏移（摘自 timeZones.js 常用项）。
 * value 64 为北京时间基准。
 */
object IthomeEventTimeZones {
    private val offsetByValue: Map<Int, ZoneOffset> = mapOf(
        0 to ZoneOffset.UTC,
        1 to ZoneOffset.ofHours(-12),
        2 to ZoneOffset.ofHours(-11),
        3 to ZoneOffset.ofHours(-10),
        4 to ZoneOffset.ofHours(-9),
        5 to ZoneOffset.ofHours(-8),
        6 to ZoneOffset.ofHours(-7),
        7 to ZoneOffset.ofHours(-6),
        8 to ZoneOffset.ofHours(-5),
        9 to ZoneOffset.ofHours(-4),
        10 to ZoneOffset.ofHours(-3),
        11 to ZoneOffset.ofHours(-2),
        12 to ZoneOffset.ofHours(-1),
        13 to ZoneOffset.UTC,
        14 to ZoneOffset.ofHours(1),
        15 to ZoneOffset.ofHours(2),
        16 to ZoneOffset.ofHours(3),
        17 to ZoneOffset.ofHours(4),
        18 to ZoneOffset.ofHours(5),
        19 to ZoneOffset.ofHours(5),
        20 to ZoneOffset.ofHours(6),
        21 to ZoneOffset.ofHours(7),
        22 to ZoneOffset.ofHours(8),
        23 to ZoneOffset.ofHours(9),
        24 to ZoneOffset.ofHours(9),
        25 to ZoneOffset.ofHours(10),
        26 to ZoneOffset.ofHours(11),
        27 to ZoneOffset.ofHours(12),
        28 to ZoneOffset.ofHours(13),
        64 to ZoneOffset.ofHours(8),
        65 to ZoneOffset.ofHours(9),
        66 to ZoneOffset.ofHours(9),
        67 to ZoneOffset.ofHours(10),
        68 to ZoneOffset.ofHours(11),
        69 to ZoneOffset.ofHours(12),
    )

    fun zoneOffset(value: Int): ZoneOffset = offsetByValue[value] ?: ZoneOffset.ofHours(8)
}

data class IthomeEventTimeLines(
    val primaryLine: String,
    val beijingSuffix: String?,
    val localSuffix: String?,
)

object IthomeEventTimeFormatter {

    private val dateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
    private val dateFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")
    private val beijingZone = ZoneId.of("Asia/Shanghai")

    fun formatTimeLines(
        instant: Instant,
        timeZoneValue: Int,
        timeNotDecided: Boolean,
        title: String,
        deviceZone: ZoneId = ZoneId.systemDefault(),
    ): IthomeEventTimeLines {
        val useDateOnly = timeNotDecided || title.contains("具体时间待定")
        val eventOffset = IthomeEventTimeZones.zoneOffset(timeZoneValue)
        val beijingText = formatAtZone(instant, beijingZone, useDateOnly)
        val beijingSuffix = "(北京时间)"
        val deviceOffset = deviceZone.rules.getOffset(instant)
        val showLocal = deviceOffset != ZoneOffset.ofHours(8) &&
            eventOffset != ZoneOffset.ofHours(8) &&
            deviceOffset != eventOffset
        val localSuffix = if (showLocal) {
            val localText = formatAtOffset(instant, eventOffset, useDateOnly)
            "$localText (当地时间)"
        } else {
            null
        }
        return IthomeEventTimeLines(
            primaryLine = beijingText,
            beijingSuffix = beijingSuffix,
            localSuffix = localSuffix,
        )
    }

    private fun formatAtZone(instant: Instant, zone: ZoneId, dateOnly: Boolean): String {
        val zdt = instant.atZone(zone)
        return if (dateOnly) zdt.format(dateFormatter) else zdt.format(dateTimeFormatter)
    }

    private fun formatAtOffset(instant: Instant, offset: ZoneOffset, dateOnly: Boolean): String {
        val zdt = instant.atOffset(offset)
        return if (dateOnly) zdt.format(dateFormatter) else zdt.format(dateTimeFormatter)
    }
}
