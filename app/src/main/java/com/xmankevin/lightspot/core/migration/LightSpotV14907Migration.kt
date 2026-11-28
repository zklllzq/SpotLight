package com.xmankevin.lightspot.core.migration

/**
 * 1.4.9.07 有存储变化：
 * - 已保存的阅读深度按每分钟 500 字重算；
 * - 推理历史里旧版 NPU 运行标签改写（不感兴趣向量整理标实际运行的 CPU，其它任务标「端侧」）；
 * - 端侧设置库 / 运行态库里旧 NPU 功能写下的键删除（模型 NPU 探测、NPU 调优开关、NPU 垃圾计数）；
 * - AI 分流已落库分组（分流库分组键 + 首屏快照）的组内次序按
 *   [com.xmankevin.lightspot.data.insight.triage.InboxTriageHeapMemberOrderPolicy] 重排。只动组内次序，组、成员、档位不变；
 * - 旧版合并规则只存了组 ID，按当时已存分组补上组名（分流库用户规则 + 首屏快照副本），重新分流后规则才认得出组。
 *   补不上的规则（对应分组已不在）原样保留。
 *
 * 覆盖安装 14906→14907、同版本覆盖安装，以及个人配置导入之后的
 * [VersionAwareMigrationEngine.runAfterConfigImport]，都按 inspect 结果决定是否执行。
 * 不在读画像、读历史、读设置、读分组时顺手改。收藏、稍后读不搬库。卸包清数据才回到上一版。
 */
object LightSpotV14907Migration {
    const val READING_DEPTH_500_STEP_ID = "reading_depth_500_v14907"
    const val HISTORY_NPU_LABEL_STEP_ID = "inference_history_npu_label_v14907"
    const val ONDEVICE_LEGACY_NPU_KEYS_STEP_ID = "ondevice_legacy_npu_keys_v14907"
    const val INBOX_HEAP_MEMBER_ORDER_STEP_ID = "inbox_heap_member_order_v14907"
    const val INBOX_MERGE_RULE_TITLES_STEP_ID = "inbox_merge_rule_titles_v14907"

    fun declaration(): MigrationReleaseDeclaration = MigrationReleaseDeclaration(
        versionCode = 14907,
        changes = listOf(
            MigrationStepDescriptor(
                READING_DEPTH_500_STEP_ID,
                14907,
                affectedStores = listOf("ai_user_profile"),
            ),
            MigrationStepDescriptor(
                HISTORY_NPU_LABEL_STEP_ID,
                14907,
                affectedStores = listOf("inference_history"),
            ),
            MigrationStepDescriptor(
                ONDEVICE_LEGACY_NPU_KEYS_STEP_ID,
                14907,
                affectedStores = listOf("ondevice_llm"),
            ),
            MigrationStepDescriptor(
                INBOX_HEAP_MEMBER_ORDER_STEP_ID,
                14907,
                affectedStores = listOf("inbox_triage", "cold_start_first_screen"),
            ),
            MigrationStepDescriptor(
                INBOX_MERGE_RULE_TITLES_STEP_ID,
                14907,
                affectedStores = listOf("inbox_triage", "cold_start_first_screen"),
            ),
        ),
    )

    fun steps(
        needsRecompute: suspend () -> Boolean,
        recompute: suspend () -> Int,
        hasLegacyNpuHistoryLabels: suspend () -> Boolean,
        rewriteLegacyNpuHistoryLabels: suspend () -> Int,
        hasLegacyNpuKeys: suspend () -> Boolean,
        removeLegacyNpuKeys: suspend () -> Int,
        heapMembersNeedReorder: suspend () -> Boolean,
        reorderHeapMembers: suspend () -> Int,
        mergeRulesNeedTitles: suspend () -> Boolean,
        fillMergeRuleTitles: suspend () -> Int,
    ): List<MigrationStep> = listOf(
        dataStep(
            stepId = READING_DEPTH_500_STEP_ID,
            stepLabel = "阅读深度按每分钟 500 字重算",
            needs = needsRecompute,
            run = recompute,
            reasonWhenNeeded = "已存阅读深度与每分钟 500 字不一致，升级或导入后重算",
            reasonWhenDone = "已存阅读深度已是每分钟 500 字，或还没有阅读记录",
        ),
        dataStep(
            stepId = HISTORY_NPU_LABEL_STEP_ID,
            stepLabel = "整理推理历史标签",
            needs = hasLegacyNpuHistoryLabels,
            run = rewriteLegacyNpuHistoryLabels,
            reasonWhenNeeded = "推理历史仍带旧 NPU 运行标签，按实际运行改写",
            reasonWhenDone = "推理历史没有旧 NPU 运行标签",
        ),
        dataStep(
            stepId = ONDEVICE_LEGACY_NPU_KEYS_STEP_ID,
            stepLabel = "清理端侧旧设置",
            needs = hasLegacyNpuKeys,
            run = removeLegacyNpuKeys,
            reasonWhenNeeded = "端侧设置仍有旧 NPU 探测 / 调优 / 计数记录，删除",
            reasonWhenDone = "端侧设置没有旧 NPU 记录",
        ),
        dataStep(
            stepId = INBOX_HEAP_MEMBER_ORDER_STEP_ID,
            stepLabel = "整理 AI 分流组内次序",
            needs = heapMembersNeedReorder,
            run = reorderHeapMembers,
            reasonWhenNeeded = "已存分组的组内次序不合档位折算天数口径，升级或导入后重排",
            reasonWhenDone = "已存分组的组内次序已合口径，或还没有分组",
        ),
        dataStep(
            stepId = INBOX_MERGE_RULE_TITLES_STEP_ID,
            stepLabel = "补齐 AI 分流合并规则组名",
            needs = mergeRulesNeedTitles,
            run = fillMergeRuleTitles,
            reasonWhenNeeded = "旧合并规则只有组 ID，按已存分组补组名，重新分流后仍能认组",
            reasonWhenDone = "合并规则都有组名，或对应分组已不在、无从补起",
        ),
    )

    private fun dataStep(
        stepId: String,
        stepLabel: String,
        needs: suspend () -> Boolean,
        run: suspend () -> Int,
        reasonWhenNeeded: String,
        reasonWhenDone: String,
    ): MigrationStep = object : MigrationStep {
        override val id = stepId
        override val label = stepLabel
        override suspend fun inspect(context: MigrationStepContext): StepInspection {
            val requiresWork = needs()
            return StepInspection(
                requiresWork = requiresWork,
                estimatedUnits = if (requiresWork) 1 else 0,
                reason = if (requiresWork) reasonWhenNeeded else reasonWhenDone,
            )
        }

        override suspend fun execute(
            context: MigrationStepContext,
            checkpoint: String?,
            reporter: MigrationReporter,
        ): StepExecuteResult {
            context.assertWriterLease(context.runId)
            val changed = run()
            reporter.onUnits(1)
            return StepExecuteResult(done = true, completedUnits = changed)
        }
    }
}
