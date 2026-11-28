package com.xmankevin.lightspot.core.migration

import com.xmankevin.lightspot.core.diagnostics.AppStructuredDiagnostics
import com.xmankevin.lightspot.core.diagnostics.DiagnosticDomain
import com.xmankevin.lightspot.core.diagnostics.StructuredDiagnosticEvent
import com.xmankevin.lightspot.core.diagnostics.StructuredDiagnosticSink
import com.xmankevin.lightspot.data.podcast.PodcastPlaybackPositionStore
import com.xmankevin.lightspot.data.prefs.ArticleInsightDataStore
import com.xmankevin.lightspot.data.prefs.InferenceTaskHistoryDataStore
import com.xmankevin.lightspot.data.prefs.OnDeviceLlmDataStore
import com.xmankevin.lightspot.data.prefs.PodcastDataStore
import kotlinx.coroutines.flow.first

/**
 * 1.4.9.03 迁移步骤所需 store：由装配点（AppContainer）构造注入，步骤内禁止再把容器当服务定位器直读。
 */
class LightSpotV14903MigrationStores(
    val podcastDataStore: PodcastDataStore,
    val podcastPlaybackPositionStore: PodcastPlaybackPositionStore,
    val onDeviceLlmDataStore: OnDeviceLlmDataStore,
    val articleInsightDataStore: ArticleInsightDataStore,
    val inferenceTaskHistoryDataStore: InferenceTaskHistoryDataStore,
    val diagnostics: StructuredDiagnosticSink = AppStructuredDiagnostics.shared,
    val clockMs: () -> Long = { System.currentTimeMillis() },
)

/**
 * 1.4.9.03 存储变化：播客进度（相对商店 14902 补登记）、端侧配置整理 + runtime 拆分、AI 速览整表键改文件分片、
 * 推理历史整表键改行存储（现为 [com.xmankevin.lightspot.data.prefs.sql.ListSqlStore]，旧分片同步导入）。
 * 已跑过 `podcast_position_v14902` 的安装 inspect 为空，不会二次覆盖 PositionStore。
 *
 * 曾登记的 `config_import_schema_v14903`（只写一个 SharedPreferences 布尔、affectedStores 与语义不符）已于 B5 删除：
 * 导入 schema 分派是导入链路运行时行为（[com.xmankevin.lightspot.data.prefs.core.ExportableStoreRegistry]），
 * 不是存量数据迁移；该 step id 不得复用。
 */
object LightSpotV14903Migration {
    const val PODCAST_POSITION_STEP_ID = "podcast_position_v14903"
    const val ON_DEVICE_SPLIT_STEP_ID = "ondevice_llm_runtime_split_v14903"
    const val INSIGHT_SHARD_STEP_ID = "article_insight_shard_v14903"
    const val HISTORY_SHARD_STEP_ID = "inference_history_shard_v14903"

    /** 端侧 runtime 拆分执行完成时的结构化诊断事件名。 */
    const val EVENT_ON_DEVICE_SPLIT_APPLIED = "ondevice_llm_runtime_split_applied"

    fun declaration(): MigrationReleaseDeclaration = MigrationReleaseDeclaration(
        versionCode = 14903,
        changes = listOf(
            MigrationStepDescriptor(
                PODCAST_POSITION_STEP_ID,
                14903,
                affectedStores = listOf("podcast_settings"),
            ),
            MigrationStepDescriptor(
                ON_DEVICE_SPLIT_STEP_ID,
                14903,
                affectedStores = listOf("ondevice_llm", "on_device_llm_runtime"),
            ),
            MigrationStepDescriptor(
                INSIGHT_SHARD_STEP_ID,
                14903,
                affectedStores = listOf("article_insight"),
            ),
            MigrationStepDescriptor(
                HISTORY_SHARD_STEP_ID,
                14903,
                affectedStores = listOf("inference_history"),
            ),
        ),
    )

    fun steps(stores: LightSpotV14903MigrationStores): List<MigrationStep> {
        return listOf(
            PodcastPositionMigrationStep.fromStores(
                loadLegacyById = {
                    stores.podcastDataStore.getAll().first().associate { it.id to it.lastPlaybackPositionMs }
                },
                positionStore = stores.podcastPlaybackPositionStore,
                diagnostics = stores.diagnostics,
                stepId = PODCAST_POSITION_STEP_ID,
            ),
            object : MigrationStep {
                override val id = ON_DEVICE_SPLIT_STEP_ID
                override val label = "整理端侧模型配置"
                override suspend fun inspect(context: MigrationStepContext): StepInspection {
                    val needs = stores.onDeviceLlmDataStore.needsEngineOwnedMigrations()
                    return StepInspection(needs, if (needs) 1 else 0)
                }
                override suspend fun execute(
                    context: MigrationStepContext,
                    checkpoint: String?,
                    reporter: MigrationReporter,
                ): StepExecuteResult {
                    context.assertWriterLease(context.runId)
                    val startedAt = stores.clockMs()
                    val needsSplitBefore = stores.onDeviceLlmDataStore.needsRuntimeSplit()
                    stores.onDeviceLlmDataStore.applyEngineOwnedMigrations()
                    stores.diagnostics.emit(
                        StructuredDiagnosticEvent(
                            timestampMs = stores.clockMs(),
                            domain = DiagnosticDomain.MIGRATION,
                            event = EVENT_ON_DEVICE_SPLIT_APPLIED,
                            runId = context.runId,
                            stepId = id,
                            phase = if (needsSplitBefore) "split" else "engine_owned_only",
                            completedUnits = 1,
                            totalUnits = 1,
                            durationMs = stores.clockMs() - startedAt,
                        ),
                    )
                    reporter.onUnits(1)
                    return StepExecuteResult(completedUnits = 0)
                }
            },
            object : MigrationStep {
                override val id = INSIGHT_SHARD_STEP_ID
                override val label = "速览缓存改文件分片"
                override suspend fun inspect(context: MigrationStepContext): StepInspection {
                    val needs = stores.articleInsightDataStore.needsWholeMapShardMigration()
                    return StepInspection(needs, if (needs) 1 else 0)
                }
                override suspend fun execute(
                    context: MigrationStepContext,
                    checkpoint: String?,
                    reporter: MigrationReporter,
                ): StepExecuteResult {
                    context.assertWriterLease(context.runId)
                    stores.articleInsightDataStore.migrateWholeMapToShardsIfNeeded()
                    reporter.onUnits(1)
                    return StepExecuteResult(completedUnits = 0)
                }
            },
            object : MigrationStep {
                override val id = HISTORY_SHARD_STEP_ID
                override val label = "推理历史改文件分片"
                override suspend fun inspect(context: MigrationStepContext): StepInspection {
                    val needs = stores.inferenceTaskHistoryDataStore.needsStorageMigration()
                    return StepInspection(needs, if (needs) 1 else 0)
                }
                override suspend fun execute(
                    context: MigrationStepContext,
                    checkpoint: String?,
                    reporter: MigrationReporter,
                ): StepExecuteResult {
                    context.assertWriterLease(context.runId)
                    stores.inferenceTaskHistoryDataStore.migrateStorageIfNeeded()
                    reporter.onUnits(1)
                    return StepExecuteResult(completedUnits = 0)
                }
            },
        )
    }
}
