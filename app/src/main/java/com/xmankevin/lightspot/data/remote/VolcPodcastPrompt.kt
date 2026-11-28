package com.xmankevin.lightspot.data.remote

import com.xmankevin.lightspot.data.prefs.PodcastStyle

/** 火山播客 API 侧 prompt 与输入上限（与个性化 script 档位无关）。 */
object VolcPodcastPrompt {

    /** 火山 input_text 硬上限（字符）；超出时保留头部截断尾部。 */
    const val VOLC_INPUT_MAX_CHARS = 80_000

    private val speakerRolePrefixRegex =
        Regex("""^(主持人|嘉宾|主播|旁白|男声|女声|Speaker\s*\d*)\s*[：:]""")

    fun trimInputForVolc(content: String): String {
        if (content.length <= VOLC_INPUT_MAX_CHARS) return content
        return content.take(VOLC_INPUT_MAX_CHARS)
    }

    /**
     * 将火山 `only_nlp_text=true` 阶段返回的多轮文本合并为单人旁白成稿（去角色前缀、去空轮）。
     */
    fun composeScriptFromNlpRounds(rounds: List<PodcastRound>): String {
        return rounds
            .map { it.text.trim() }
            .filter { it.isNotBlank() }
            .map { line -> line.replace(speakerRolePrefixRegex, "").trim() }
            .filter { it.isNotBlank() }
            .joinToString("")
    }

    fun buildPromptText(
        style: PodcastStyle,
        maxChars: Int,
        topicQuery: String? = null,
        topicTags: List<String>? = null,
        dailyBroadcast: Boolean = false,
    ): String {
        val lengthHint =
            "目标成稿约 ${maxChars} 字（可略超出，但不得为控字而半途截断）。" +
                "务必有完整开场与自然收束的结尾，最后一句必须说完整。"
        val dailyHint = if (dailyBroadcast) {
            "\n这是每日重点播报：必须先用一句导语开头，再分若干条重点依次说完，最后用一句收束结束。说话方式为正式新闻联播播报，不要闲聊。"
        } else {
            ""
        }
        return when (style) {
            PodcastStyle.SINGLE_NARRATE -> buildString {
                append(VolcEngineTtsApi.PROMPT_SINGLE_NARRATE)
                append('\n')
                append(
                    "全文须为一位主播的连续旁白解说，禁止出现主持人与嘉宾问答、角色交替或对话体句式。",
                )
                append('\n')
                append(lengthHint)
                append(dailyHint)
                appendTopicHints(topicQuery, topicTags)
            }
            PodcastStyle.DUAL_DIALOGUE -> buildString {
                append("请生成自然流畅的双人对话播客，主持人与嘉宾交替发言，口语化、有互动感。")
                append('\n')
                append(lengthHint)
                append(dailyHint)
                appendTopicHints(topicQuery, topicTags)
            }
        }
    }

    /**
     * 纯云端单人第二阶段：火山 NLP 已成稿后，仅朗读、不改写（配合 [only_nlp_text] 两阶段流程）。
     */
    fun buildVolcReadThroughPrompt(maxChars: Int): String = buildString {
        append(
            "以下是已写好的中文单人旁白播客成稿。请由一位主播直接连贯朗读全文，" +
                "不要改写成双人对话、问答或角色交替，不要添加「主持人」「嘉宾」等角色名，" +
                "不要新增或删改实质内容。",
        )
        append('\n')
        append(
            "目标篇幅约 ${maxChars} 字（可略超出），语言自然流畅，保留完整开头与自然收束的结尾。",
        )
    }

    private fun StringBuilder.appendTopicHints(topicQuery: String?, topicTags: List<String>?) {
        val q = topicQuery?.trim().orEmpty()
        val tags = topicTags.orEmpty().map { it.trim() }.filter { it.isNotBlank() }
        if (q.isNotBlank()) {
            append("\n本播客围绕话题：").append(q).append('。')
        }
        if (tags.isNotEmpty()) {
            append("\n请重点结合标签：").append(tags.joinToString("、")).append('。')
        }
    }
}
