package com.xmankevin.lightspot.ui.screens

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.xmankevin.lightspot.data.insight.profile.AiUserProfile
import com.xmankevin.lightspot.data.insight.profile.readingInsightShortHeadline
import com.xmankevin.lightspot.ui.unified.UnifiedAuroraHabitCard
import com.xmankevin.lightspot.ui.unified.UnifiedAuroraHabitLayout
import com.xmankevin.lightspot.ui.unified.UnifiedAuroraHeroAction
import com.xmankevin.lightspot.ui.unified.UnifiedAuroraMetric
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 「我的习惯」页顶部极光卡：更新时间 + 画像结论 + 四个数字 + 重新生成。 */
@Composable
internal fun ProfileHeroCard(
    profile: AiUserProfile?,
    isRefreshing: Boolean,
    loadingLabel: String,
    vectorCount: Int,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val summary = when {
        profile == null -> "暂无我的习惯数据，完成关注主题分类或收藏后会自动生成。"
        profile.readerSummary.isNotBlank() -> profile.readerSummary
        else -> readingInsightShortHeadline(topics = profile.topFollowTopics)
    }
    val updatedLabel = remember(profile?.generatedAtMillis) {
        val millis = profile?.generatedAtMillis ?: 0L
        if (millis <= 0L) {
            "AI 画像"
        } else {
            val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
            "AI 画像 · 更新于 ${sdf.format(Date(millis))}"
        }
    }
    UnifiedAuroraHabitCard(
        kicker = updatedLabel,
        title = summary,
        subtitle = "",
        metrics = listOf(
            UnifiedAuroraMetric("${profile?.followTopicCount ?: 0}", "主题"),
            UnifiedAuroraMetric("${profile?.followTagMappingCount ?: 0}", "标签"),
            UnifiedAuroraMetric("${profile?.notInterestedLinkCount ?: 0}", "不感兴趣"),
            UnifiedAuroraMetric("${vectorCount}", "向量"),
        ),
        modifier = modifier.fillMaxWidth(),
        trailing = {
            UnifiedAuroraHeroAction(
                text = if (isRefreshing) loadingLabel else "重新生成",
                loading = isRefreshing,
                loadingText = loadingLabel,
                onClick = onRefresh,
                modifier = Modifier.testTag("my_ai_profile_regenerate_button"),
                cliId = "settings.profile.refresh",
            )
        },
        layout = UnifiedAuroraHabitLayout.Hero,
    )
}
