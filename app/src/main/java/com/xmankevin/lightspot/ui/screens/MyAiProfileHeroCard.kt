package com.xmankevin.lightspot.ui.screens

import androidx.compose.foundation.background
import com.xmankevin.lightspot.ui.unified.icon.UnifiedIcon
import com.xmankevin.lightspot.ui.unified.icon.UnifiedIconSize
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.data.insight.profile.AiUserProfile
import com.xmankevin.lightspot.ui.business.SummaryGradientCardShell
import com.xmankevin.lightspot.ui.unified.DisplayText
import com.xmankevin.lightspot.ui.unified.UnifiedCapsuleButton
import com.xmankevin.lightspot.ui.unified.UnifiedCardRow
import com.xmankevin.lightspot.ui.unified.UnifiedFlowTagRow
import com.xmankevin.lightspot.ui.unified.UnifiedTag
import com.xmankevin.lightspot.ui.unified.UnifiedTagSize
import com.xmankevin.lightspot.util.display.DisplayCopyGateway
import com.xmankevin.lightspot.util.display.DisplayTextKind
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 「我的习惯」页顶部渐变 hero 卡：标题 + 更新时间 + 重新生成钮 + 画像摘要 + 统计 chip。 */
@Composable
internal fun ProfileHeroCard(
    profile: AiUserProfile?,
    isRefreshing: Boolean,
    loadingLabel: String,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val summary = DisplayCopyGateway.formatForDisplay(
        profile?.readerSummary?.trim().orEmpty().ifBlank {
            "暂无我的习惯数据，完成关注主题分类或收藏后会自动生成。"
        },
        DisplayTextKind.Body,
    )
    val updatedLabel = remember(profile?.generatedAtMillis) {
        val millis = profile?.generatedAtMillis ?: 0L
        if (millis <= 0L) {
            null
        } else {
            val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
            "更新于 ${sdf.format(Date(millis))}"
        }
    }

    SummaryGradientCardShell(
        modifier = modifier,
        contentPaddingTop = 0.dp,
        contentPaddingBottom = 0.dp,
    ) {
        UnifiedCardRow(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            leading = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White.copy(alpha = 0.18f))
                            .border(1.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        UnifiedIcon(
                            image = Icons.AiUserProfile,
                            contentDescription = null,
                            tint = Color.White,
                            size = UnifiedIconSize.Dp24,
                        )
                    }
                    Column {
                        DisplayText(
                            text = "我的习惯",
                            kind = DisplayTextKind.Title,
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                        )
                        updatedLabel?.let { label ->
                            DisplayText(
                                text = label,
                                kind = DisplayTextKind.Description,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.7f),
                            )
                        }
                    }
                }
            },
            trailing = {
                UnifiedCapsuleButton(
                    onClick = onRefresh,
                    icon = Icons.Default.Refresh,
                    text = if (isRefreshing) loadingLabel else "重新生成",
                    loading = isRefreshing,
                    enabled = !isRefreshing,
                    loadingText = loadingLabel,
                    containerColor = Color.White.copy(alpha = 0.2f),
                    borderColor = Color.White.copy(alpha = 0.4f),
                    iconTint = Color.White,
                    textColor = Color.White,
                    modifier = Modifier.testTag("my_ai_profile_regenerate_button"),
                    cliId = "settings.profile.refresh",
                )
            },
        )
        Spacer(Modifier.height(14.dp))
        DisplayText(
            text = summary,
            kind = DisplayTextKind.Body,
            precomputed = true,
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.95f),
        )
        if (profile != null) {
            Spacer(Modifier.height(14.dp))
            ProfileHeroStatChips(profile = profile)
        }
    }
}

@Composable
private fun ProfileHeroStatChips(profile: AiUserProfile) {
    val chips = listOf(
        "主题 ${profile.followTopicCount}",
        "标签 ${profile.followTagMappingCount}",
        "不感兴趣 ${profile.notInterestedLinkCount}",
        "向量 ${profile.notInterestedVectorCount}",
    )
    UnifiedFlowTagRow(
        items = chips,
        horizontalScrollEnabled = true,
    ) { label ->
        UnifiedTag(
            text = label,
            size = UnifiedTagSize.Normal,
            displayOnly = true,
            containerColor = Color.White.copy(alpha = 0.16f),
            contentColor = Color.White.copy(alpha = 0.95f),
        )
    }
}
