package com.xmankevin.lightspot.core.migration

/**
 * 1.4.9.09 有存储变化：
 * 把关注主题页里、与已存 AI 分流分组同名的主题挪进分流关注。
 * 被 AI 收藏标签归属的主题留在关注主题页，只在分流关注里补一份。
 * 覆盖安装与个人配置导入后的数据更新都走这一步。不改收藏标签、标签归属和收藏结果。
 */
object LightSpotV14909Migration {
    const val TRIAGE_FOLLOW_SPLIT_STEP_ID = "triage_follow_split_v14909"

    fun declaration(): MigrationReleaseDeclaration = MigrationReleaseDeclaration(
        versionCode = 14909,
        changes = listOf(
            MigrationStepDescriptor(
                TRIAGE_FOLLOW_SPLIT_STEP_ID,
                14909,
                affectedStores = listOf("inbox_triage", "topic_classification"),
            ),
        ),
    )

    fun steps(
        needsSplit: suspend () -> Boolean,
        split: suspend () -> Int,
    ): List<MigrationStep> = listOf(
        object : MigrationStep {
            override val id = TRIAGE_FOLLOW_SPLIT_STEP_ID
            override val label = "拆开 AI 分流关注"
            override suspend fun inspect(context: MigrationStepContext): StepInspection {
                val requiresWork = needsSplit()
                return StepInspection(
                    requiresWork = requiresWork,
                    estimatedUnits = if (requiresWork) 1 else 0,
                    reason = if (requiresWork) {
                        "关注主题里有与分流组同名的主题，升级或导入后挪进分流关注"
                    } else {
                        "没有需要挪进分流关注的主题"
                    },
                )
            }

            override suspend fun execute(
                context: MigrationStepContext,
                checkpoint: String?,
                reporter: MigrationReporter,
            ): StepExecuteResult {
                context.assertWriterLease(context.runId)
                val changed = split()
                reporter.onUnits(1)
                return StepExecuteResult(completedUnits = changed, done = true)
            }
        },
    )
}
