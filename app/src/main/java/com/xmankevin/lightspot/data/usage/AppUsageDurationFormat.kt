package com.xmankevin.lightspot.data.usage

fun formatUsageDuration(durationMs: Long): String {
    val safe = durationMs.coerceAtLeast(0L)
    val totalMinutes = safe / 60_000L
    if (totalMinutes < 1L) return "不到 1 分钟"
    val days = totalMinutes / (24L * 60L)
    val hours = (totalMinutes % (24L * 60L)) / 60L
    val minutes = totalMinutes % 60L
    return when {
        days > 0L -> "${days} 天 ${hours} 小时 ${minutes} 分钟"
        hours > 0L -> "${hours} 小时 ${minutes} 分钟"
        else -> "${minutes} 分钟"
    }
}
