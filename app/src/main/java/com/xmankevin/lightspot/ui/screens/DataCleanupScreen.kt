package com.xmankevin.lightspot.ui.screens

import android.widget.Toast
import com.xmankevin.lightspot.ui.unified.DisplayText
import com.xmankevin.lightspot.util.display.DisplayTextKind
import com.xmankevin.lightspot.ui.unified.showDisplayToast
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.data.cleanup.FeedCacheCleanupPolicy
import androidx.lifecycle.viewmodel.compose.viewModel
import com.xmankevin.lightspot.ui.unified.UnifiedCard
import com.xmankevin.lightspot.ui.unified.UnifiedCardGroupPosition
import com.xmankevin.lightspot.ui.unified.UnifiedCardRow
import com.xmankevin.lightspot.ui.unified.UnifiedCapsuleButton
import com.xmankevin.lightspot.ui.unified.UnifiedSwitch
import com.xmankevin.lightspot.ui.unified.UnifiedSectionLabel
import com.xmankevin.lightspot.ui.unified.SettingsSubpageScaffold
import kotlinx.coroutines.launch

@Composable
fun DataCleanupScreen(
    onBack: () -> Unit,
    scrollState: ScrollState,
    viewModel: DataCleanupViewModel = viewModel(factory = DataCleanupViewModel.Factory())
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val uiState by viewModel.state.collectAsStateWithLifecycle()
    val autoCleanMmapOnGarbage by viewModel.autoCleanMmapOnGarbage.collectAsStateWithLifecycle()

    LaunchedEffect(uiState.toastMessage) {
        uiState.toastMessage?.let { msg ->
            showDisplayToast(context, msg, Toast.LENGTH_SHORT)
            viewModel.clearToast()
        }
    }

    SettingsSubpageScaffold(
        title = "清理数据",
        onBack = onBack,
        scrollState = scrollState,
        backToTopCliId = "list.top.data_cleanup",
    ) {
            UnifiedSectionLabel(
                text = "端侧大模型清理",
                modifier = Modifier.fillMaxWidth().padding(start = 8.dp)
            )

            // 1. 垃圾输出自动清除 mmap（开关）
            UnifiedCard(onClick = {}, groupPosition = UnifiedCardGroupPosition.First) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    UnifiedCardRow(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        leading = {
                            Column {
                                DisplayText(
                                    "垃圾输出自动清除 mmap",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                DisplayText(
                                    "检测到连续相同 token 等异常输出时，自动清除缓存并重新加载模型。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                            }
                        },
                        trailing = {
                            UnifiedSwitch(
                                checked = autoCleanMmapOnGarbage,
                                onCheckedChange = { viewModel.setAutoCleanMmapOnGarbage(it) },
                                cliId = "data.cleanup.auto_mmap",
                            )
                        }
                    )
                }
            }

            // 2. 清理 mmap 缓存
            UnifiedCard(onClick = {}, groupPosition = UnifiedCardGroupPosition.Middle) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    UnifiedCardRow(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        leading = {
                            Column {
                                DisplayText(
                                    "清理推理缓存",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                DisplayText(
                                    "清除模型推理缓存（mmap），保留 OpenCL 分块预编译缓存；下次推理重新 warmup。推理异常时可尝试。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                            }
                        },
                        trailing = {
                            UnifiedCapsuleButton(
                                onClick = { viewModel.showMmapConfirm() },
                                icon = Icons.Default.CleaningServices,
                                text = "清理",
                                cliId = "data.cleanup.mmap",
                            )
                        }
                    )
                }
            }

            // 2. 清理向量数据库
            UnifiedCard(onClick = {}, groupPosition = UnifiedCardGroupPosition.Middle) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    UnifiedCardRow(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        leading = {
                            Column {
                                DisplayText(
                                    "清理向量数据库",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                DisplayText(
                                    "清除 AI 搜索与语义检索的预向量化缓存，需重新预向量化。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                            }
                        },
                        trailing = {
                            UnifiedCapsuleButton(
                                onClick = { viewModel.showVectorConfirm() },
                                icon = Icons.Default.CleaningServices,
                                text = "清理",
                                cliId = "data.cleanup.vector",
                            )
                        }
                    )
                }
            }

            UnifiedCard(onClick = {}, groupPosition = UnifiedCardGroupPosition.Middle) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    UnifiedCardRow(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        leading = {
                            Column {
                                DisplayText(
                                    "清理不感兴趣数据",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                DisplayText(
                                    "清除「不感兴趣」的预向量化副本与资讯快照，不影响主向量库与 AI 搜索；不感兴趣标记本身保留。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                            }
                        },
                        trailing = {
                            UnifiedCapsuleButton(
                                onClick = { viewModel.showNotInterestedVectorConfirm() },
                                icon = Icons.Default.CleaningServices,
                                text = "清理",
                                cliId = "data.cleanup.not_interested_vector",
                            )
                        }
                    )
                }
            }

            // 3. 重置模型部署状态
            UnifiedCard(onClick = {}, groupPosition = UnifiedCardGroupPosition.Last) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    UnifiedCardRow(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        leading = {
                            Column {
                                DisplayText(
                                    "重置模型部署状态",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                DisplayText(
                                    "清除端侧模型部署记录，需重新导入模型文件。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                            }
                        },
                        trailing = {
                            UnifiedCapsuleButton(
                                onClick = { viewModel.showDeployConfirm() },
                                icon = Icons.Default.CleaningServices,
                                text = "重置",
                                cliId = "data.cleanup.deploy",
                            )
                        }
                    )
                }
            }

            UnifiedSectionLabel(
                text = "推理任务",
                modifier = Modifier.fillMaxWidth().padding(start = 8.dp),
                isFirstSection = false,
            )

            UnifiedCard(onClick = {}, groupPosition = UnifiedCardGroupPosition.Single) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    UnifiedCardRow(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        leading = {
                            Column {
                                DisplayText(
                                    "清空推理历史",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                DisplayText(
                                    "清除推理任务列表中的全部历史记录；不影响正在运行或排队的任务，也不删除已生成的摘要、译文等内容。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                            }
                        },
                        trailing = {
                            UnifiedCapsuleButton(
                                onClick = { viewModel.showInferenceHistoryConfirm() },
                                icon = Icons.Default.CleaningServices,
                                text = "清空",
                                cliId = "data.cleanup.inference_history",
                            )
                        }
                    )
                }
            }

            UnifiedSectionLabel(
                text = "资讯数据清理",
                modifier = Modifier.fillMaxWidth().padding(start = 8.dp),
                isFirstSection = false
            )

            UnifiedCard(onClick = {}, groupPosition = UnifiedCardGroupPosition.First) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    UnifiedCardRow(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        leading = {
                            Column {
                                DisplayText(
                                    FeedCacheCleanupPolicy.ITEM_TITLE,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                DisplayText(
                                    FeedCacheCleanupPolicy.ITEM_DESCRIPTION,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                            }
                        },
                        trailing = {
                            UnifiedCapsuleButton(
                                onClick = { viewModel.showFeedCacheConfirm() },
                                icon = Icons.Default.CleaningServices,
                                text = "清理",
                                cliId = "data.cleanup.feed",
                            )
                        }
                    )
                }
            }

            UnifiedCard(onClick = {}, groupPosition = UnifiedCardGroupPosition.Middle) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    UnifiedCardRow(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        leading = {
                            Column {
                                DisplayText(
                                    "清理资讯分流缓存",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                DisplayText(
                                    "删除全部分流结果与分组习惯，首页回到普通列表。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                            }
                        },
                        trailing = {
                            UnifiedCapsuleButton(
                                onClick = { viewModel.showInboxTriageConfirm() },
                                icon = Icons.Default.CleaningServices,
                                text = "清理",
                                cliId = "data.cleanup.inbox_triage",
                            )
                        }
                    )
                }
            }

            UnifiedCard(onClick = {}, groupPosition = UnifiedCardGroupPosition.Middle) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    UnifiedCardRow(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        leading = {
                            Column {
                                DisplayText(
                                    "清理译文缓存",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                DisplayText(
                                    "清除所有文章的本地译文缓存，再次查看时将重新生成译文。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                            }
                        },
                        trailing = {
                            UnifiedCapsuleButton(
                                onClick = { viewModel.showTranslationConfirm() },
                                icon = Icons.Default.CleaningServices,
                                text = "清理",
                                cliId = "data.cleanup.translation",
                            )
                        }
                    )
                }
            }

            UnifiedCard(onClick = {}, groupPosition = UnifiedCardGroupPosition.Middle) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    UnifiedCardRow(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        leading = {
                            Column {
                                DisplayText(
                                    "清理速览数据",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                DisplayText(
                                    "清除应用数据目录内已保存的 AI 速览；再次进入文章页或首页时将重新生成速览，不影响 AI 分流数据。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                            }
                        },
                        trailing = {
                            UnifiedCapsuleButton(
                                onClick = { viewModel.showInsightConfirm() },
                                icon = Icons.Default.CleaningServices,
                                text = "清理",
                                cliId = "data.cleanup.insight",
                            )
                        }
                    )
                }
            }

            UnifiedCard(onClick = {}, groupPosition = UnifiedCardGroupPosition.Middle) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    UnifiedCardRow(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        leading = {
                            Column {
                                DisplayText(
                                    "清理 AI 画像",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                DisplayText(
                                    "清除读者 AI 画像自然语言总结；关注主题字面匹配快照保留，下次分类或收藏/不感兴趣变更后将自动重新生成。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                            }
                        },
                        trailing = {
                            UnifiedCapsuleButton(
                                onClick = { viewModel.showAiProfileConfirm() },
                                icon = Icons.Default.CleaningServices,
                                text = "清理",
                                cliId = "data.cleanup.ai_profile",
                            )
                        }
                    )
                }
            }

            UnifiedCard(onClick = {}, groupPosition = UnifiedCardGroupPosition.Last) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    UnifiedCardRow(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        leading = {
                            Column {
                                DisplayText(
                                    "清理播客数据",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                DisplayText(
                                    "清除所有本地播客缓存与播客卡片列表数据。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                            }
                        },
                        trailing = {
                            UnifiedCapsuleButton(
                                onClick = { viewModel.showPodcastConfirm() },
                                icon = Icons.Default.CleaningServices,
                                text = "清理",
                                cliId = "data.cleanup.podcast",
                            )
                        }
                    )
                }
            }
    }

    DataCleanupDialogs(uiState = uiState, viewModel = viewModel)
}
