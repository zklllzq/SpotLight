package com.xmankevin.lightspot.data.insight.anomaly
/** 异常提醒解析与规则生成的共享硬约束。 */
object AnomalyAlertConstraints {
    const val TEXT_MAX_LEN = 28
    /** 每轮分流最多新增的异常组数。已挂的旧组只按 24 小时与已读下线，不受此数限制，落盘也不截断。 */
    const val MAX_ALERTS = 2
    const val MIN_BATCH_SIZE = 3
    /** 按组：该组证据里最新一篇资讯超过此时长才下这一组，不连坐其它组。 */
    const val VISIBLE_TTL_MS: Long = 24L * 60L * 60L * 1000L

    val UNCERTAIN_PHRASES = listOf("可能", "或许", "疑似", "也许", "大概率")

    fun textContainsUncertainty(text: String): Boolean =
        UNCERTAIN_PHRASES.any { phrase -> text.contains(phrase) }
}
