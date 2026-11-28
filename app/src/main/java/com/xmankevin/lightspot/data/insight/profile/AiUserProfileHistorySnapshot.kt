package com.xmankevin.lightspot.data.insight.profile

import kotlinx.serialization.Serializable
import com.xmankevin.lightspot.util.display.DisplayCopyGateway
import com.xmankevin.lightspot.util.display.DisplayTextKind
/**
 * AI 画像推理历史「查看变化」用展示快照（仅存 B 层可读字段 + 读者总结）。
 */
@Serializable
data class AiUserProfileHistorySnapshot(
    val readerSummary: String = "",
    val topFollowTopics: List<String> = emptyList(),
    val topFollowTags: List<String> = emptyList(),
    val notInterestedThemes: List<String> = emptyList(),
    val notInterestedSampleTitles: List<String> = emptyList(),
) {
    fun toDisplayText(): String =
        DisplayCopyGateway.formatForDisplay(
            buildString {
                val summary = readerSummary.trim()
                if (summary.isNotBlank()) {
                    appendLine("读者总结")
                    appendLine(summary)
                    appendLine()
                }
                if (topFollowTopics.isNotEmpty()) {
                    appendLine("关注 Top 主题：${topFollowTopics.joinToString("、")}")
                }
                if (topFollowTags.isNotEmpty()) {
                    appendLine("关注 Top 标签：${topFollowTags.joinToString("、")}")
                }
                if (notInterestedThemes.isNotEmpty()) {
                    appendLine("不感兴趣主题：${notInterestedThemes.joinToString("、")}")
                }
                if (notInterestedSampleTitles.isNotEmpty()) {
                    appendLine("不感兴趣样例：${notInterestedSampleTitles.joinToString("、")}")
                }
            }.trim(),
            DisplayTextKind.Body,
        )

    companion object {
        fun from(profile: AiUserProfile?): AiUserProfileHistorySnapshot? {
            if (profile == null) return null
            return AiUserProfileHistorySnapshot(
                readerSummary = profile.readerSummary,
                topFollowTopics = profile.topFollowTopics,
                topFollowTags = profile.topFollowTags,
                notInterestedThemes = profile.notInterestedThemes,
                notInterestedSampleTitles = profile.notInterestedSampleTitles,
            )
        }

        fun hasVisibleDiff(
            before: AiUserProfileHistorySnapshot?,
            after: AiUserProfileHistorySnapshot?,
        ): Boolean {
            val afterText = after?.toDisplayText()?.trim().orEmpty()
            if (afterText.isBlank()) return false
            val beforeText = before?.toDisplayText()?.trim().orEmpty()
            return beforeText != afterText
        }
    }
}
