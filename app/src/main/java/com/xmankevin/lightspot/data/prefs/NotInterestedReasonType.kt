package com.xmankevin.lightspot.data.prefs

/** 用户标记「不感兴趣」时的方向类型（可多选）。 */
enum class NotInterestedReasonType {
    TOPIC,
    CONTENT,
    SUBJECT,
    FORMAT,
    ;

    companion object {
        fun parseCsv(csv: String): Set<NotInterestedReasonType> {
            if (csv.isBlank()) return emptySet()
            return csv.split(',')
                .mapNotNull { token ->
                    runCatching { valueOf(token.trim()) }.getOrNull()
                }
                .toSet()
        }

        fun toCsv(types: Set<NotInterestedReasonType>): String =
            types.joinToString(",") { it.name }

        /** 旧条目或无 metadata 时的默认方向。 */
        val LEGACY_DEFAULT: Set<NotInterestedReasonType> = setOf(CONTENT)

        fun displayLabel(type: NotInterestedReasonType): String = when (type) {
            TOPIC -> "主题"
            CONTENT -> "内容"
            SUBJECT -> "主体"
            FORMAT -> "形式"
        }
    }
}
