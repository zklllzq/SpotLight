package com.xmankevin.lightspot.data.insight.profile

/**
 * 一个周期现算的全部输入。只放这个周期和对照周期里的有效阅读，不放「现在几点」：
 * 近 30 天这类滚动周期的起点每毫秒都在变，窗口里的阅读没变就该复用上次结果。
 */
internal data class ReadingInsightComputeKey(
    val period: ReadingInsightPeriod,
    val availablePeriods: List<ReadingInsightPeriod>,
    val periodReads: List<AiProfileReadingFactRecord>,
    val contrastReads: List<AiProfileReadingFactRecord>,
    val shareTopics: List<String>,
    val followTopics: List<String>,
    val generated: Boolean,
    val hasFacts: Boolean,
    val matchInputs: ReadingInsightMatchInputs,
)

/** 每个周期留最近一次现算结果，书房和习惯页读同一份。键和结果一起换，两边同时来也只算一遍。 */
internal object ReadingInsightComputeCache {
    private val entries = HashMap<ReadingInsightPeriod, Pair<ReadingInsightComputeKey, ReadingInsightDerived>>()

    @Synchronized
    fun getOrCompute(
        key: ReadingInsightComputeKey,
        compute: (ReadingInsightComputeKey) -> ReadingInsightDerived,
    ): ReadingInsightDerived {
        entries[key.period]?.let { (cachedKey, value) -> if (cachedKey == key) return value }
        return compute(key).also { entries[key.period] = key to it }
    }
}
