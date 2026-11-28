package com.xmankevin.lightspot.core.migration

/**
 * 1.4.9.04 有存储变化：首页列表筛选在既有 `selected_source_filter` 上增加 `selected_date_labels`。
 *
 * 覆盖安装 14903→14904：保留已有 `selected_sources`；缺日期键视为空集（与 14903 进程内日期一致），
 * **禁止**改写来源、禁止补写空日期把旧库刷一遍。资讯列表日期筛选冷启动与已读未读一样回到全部，
 * 只在本次进程内有效；来源杀进程后仍恢复。卸包清数据才回到上一版。
 * `selected_source_filter` 仍在导入忽略名单，本步不把它变成可导入键。
 *
 * 不得再做一个只写 SharedPreferences 布尔、affectedStores 与语义不符的 step
 *（14903 已删的 `config_import_schema_v14903` 不得复用此模式）。
 */
object LightSpotV14904Migration {
    const val DATE_FILTER_STEP_ID = "home_feed_date_filter_v14904"

    fun declaration(): MigrationReleaseDeclaration = MigrationReleaseDeclaration(
        versionCode = 14904,
        changes = listOf(
            MigrationStepDescriptor(
                DATE_FILTER_STEP_ID,
                14904,
                affectedStores = listOf("selected_source_filter"),
            ),
        ),
    )

    fun steps(): List<MigrationStep> = listOf(
        object : MigrationStep {
            override val id = DATE_FILTER_STEP_ID
            override val label = "首页列表日期筛选落盘"
            override suspend fun inspect(context: MigrationStepContext): StepInspection =
                StepInspection(
                    requiresWork = false,
                    estimatedUnits = 0,
                    reason = "缺 selected_date_labels 视为空集，不改写已有 selected_sources",
                )

            override suspend fun execute(
                context: MigrationStepContext,
                checkpoint: String?,
                reporter: MigrationReporter,
            ): StepExecuteResult {
                context.assertWriterLease(context.runId)
                return StepExecuteResult(done = true, completedUnits = 0)
            }
        },
    )
}
