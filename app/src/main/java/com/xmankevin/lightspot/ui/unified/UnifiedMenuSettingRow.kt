package com.xmankevin.lightspot.ui.unified

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.ui.unified.observe.unifiedHitIf

/**
 * 设置页「UnifiedCard + UnifiedMenu」统一行：标签 + 可选说明 + 当前值 + 下拉菜单。
 * 所有设置子页卡片菜单须用本组件，禁止各页私有 MenuSettingRow 分支。
 */
@Composable
fun UnifiedMenuSettingRow(
    label: String,
    selectedText: String,
    onCardClick: () -> Unit,
    modifier: Modifier = Modifier,
    groupPosition: UnifiedCardGroupPosition = UnifiedCardGroupPosition.Single,
    /** 弹窗等 surface 上与默认卡片底色区分；默认 null 走 [UnifiedCard] 主题色。 */
    containerColor: Color? = null,
    /** 标签下方说明文案；null 时不展示。 */
    description: String? = null,
    /** 说明下方错误提示；null / 空白时不展示。 */
    errorText: String? = null,
    cliId: String? = null,
    menuContent: @Composable () -> Unit,
) {
    val showDescription = description != null
    val showError = !errorText.isNullOrBlank()
    Box(modifier = modifier.unifiedHitIf(cliId)) {
        UnifiedCard(
            onClick = onCardClick,
            groupPosition = groupPosition,
            containerColor = containerColor,
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                UnifiedCardRow(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    leading = {
                        if (!showDescription && !showError) {
                            DisplayText(
                                text = label,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        } else {
                            Column {
                                DisplayText(
                                    text = label,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                if (showDescription) {
                                    DisplayText(
                                        text = description.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(top = 4.dp),
                                    )
                                }
                                if (showError) {
                                    DisplayText(
                                        text = errorText.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.padding(top = 4.dp),
                                    )
                                }
                            }
                        }
                    },
                    trailing = {
                        Box {
                            UnifiedOptionValue(text = selectedText)
                            menuContent()
                        }
                    },
                )
            }
        }
    }
}
