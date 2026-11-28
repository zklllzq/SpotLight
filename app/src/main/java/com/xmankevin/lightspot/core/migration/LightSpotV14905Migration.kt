package com.xmankevin.lightspot.core.migration

/**
 * 1.4.9.05 有存储变化：inbox triage 增加用户合并规则与已忽略骤增话题名。
 *
 * 覆盖安装 14904→14905：保留已有分流快照与组序；缺 `inbox_triage_user_rules_json` 视为空规则，
 * **禁止**改写已有分流快照，禁止为补空规则整表刷库。卸包清数据才回到上一版。
 *
 * 不得再做一个只写 SharedPreferences 布尔、affectedStores 与语义不符的 step。
 */
object LightSpotV14905Migration {
    const val MERGE_IGNORE_STEP_ID = "inbox_triage_merge_ignore_v14905"

    fun declaration(): MigrationReleaseDeclaration = MigrationReleaseDeclaration(
        versionCode = 14905,
        changes = listOf(
            MigrationStepDescriptor(
                MERGE_IGNORE_STEP_ID,
                14905,
                affectedStores = listOf("inbox_triage"),
            ),
        ),
    )

    fun steps(): List<MigrationStep> = listOf(
        object : MigrationStep {
            override val id = MERGE_IGNORE_STEP_ID
            override val label = "AI 分流用户合并与忽略规则"
            override suspend fun inspect(context: MigrationStepContext): StepInspection =
                StepInspection(
                    requiresWork = false,
                    estimatedUnits = 0,
                    reason = "缺 inbox_triage_user_rules_json 视为空规则，不改写已有分流快照",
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
