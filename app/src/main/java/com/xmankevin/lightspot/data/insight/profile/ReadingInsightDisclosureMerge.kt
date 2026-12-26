package com.xmankevin.lightspot.data.insight.profile

data class ReadingInsightDisclosure(
    val followTopics: List<String>,
    val followTags: List<String>,
    val niThemes: List<String>,
)

/**
 * 关注和排斥倾向：主题和标签按同一说法去重。不感兴趣样例只留在画像库，不进这份披露。
 * 短语必须完整且不超过 16 字，写不下就不用。
 * 这组数据不跟阅读洞察周期走，不按当前周期已出现的主题或盲点再藏。
 */
fun mergeReadingInsightDisclosure(
    followTopics: List<String>,
    followTags: List<String>,
    niThemes: List<String>,
    sourceTitles: List<String> = emptyList(),
): ReadingInsightDisclosure {
    fun keep(raw: List<String>, occupied: MutableSet<String>): List<String> {
        val out = mutableListOf<String>()
        qualifyReadingInsightPhrases(raw, sourceTitles).forEach { phrase ->
            if (phrase in occupied) return@forEach
            occupied += phrase
            out += phrase
        }
        return out
    }
    val occupied = mutableSetOf<String>()
    return ReadingInsightDisclosure(
        followTopics = keep(followTopics, occupied),
        followTags = keep(followTags, occupied),
        niThemes = keep(niThemes, occupied),
    )
}
