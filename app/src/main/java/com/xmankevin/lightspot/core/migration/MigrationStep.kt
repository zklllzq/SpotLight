package com.xmankevin.lightspot.core.migration

data class StepInspection(
    val requiresWork: Boolean,
    val estimatedUnits: Int = if (requiresWork) 1 else 0,
    val reason: String = "",
)

data class StepExecuteResult(
    val checkpoint: String? = null,
    val completedUnits: Int = 0,
    val done: Boolean = true,
    val writerStopped: Boolean = false,
)

class StaleWriterException(runId: String) : IllegalStateException("runId $runId 已失去 writer lease")

interface MigrationStepContext {
    val originVersion: Int
    val targetVersion: Int
    /** 本次窗口的起始版本（store.lastApplied 或 origin），与 [originVersion] 安装来源可能不同。 */
    val fromVersion: Int
        get() = originVersion
    val runId: String
    fun hasWriterLease(runId: String): Boolean
    fun assertWriterLease(runId: String) {
        if (!hasWriterLease(runId)) throw StaleWriterException(runId)
    }
}

fun interface MigrationReporter {
    fun onUnits(completedDelta: Int)
}

interface MigrationStep {
    val id: String
    val label: String
    val stepSchemaVersion: Int get() = 1
    suspend fun inspect(context: MigrationStepContext): StepInspection
    suspend fun execute(
        context: MigrationStepContext,
        checkpoint: String?,
        reporter: MigrationReporter,
    ): StepExecuteResult
    suspend fun validate(context: MigrationStepContext): Boolean = true
    suspend fun cleanup(context: MigrationStepContext, reporter: MigrationReporter) = Unit
    suspend fun gcAfterCommit(context: MigrationStepContext) = Unit
}

/** 不需要迁移页阻塞执行的登记项：数据在各店首次访问时自行转换，这里只占位说明。 */
internal fun inspectionOnlyMigrationStep(id: String, label: String, reason: String): MigrationStep =
    object : MigrationStep {
        override val id = id
        override val label = label
        override suspend fun inspect(context: MigrationStepContext): StepInspection =
            StepInspection(requiresWork = false, estimatedUnits = 0, reason = reason)

        override suspend fun execute(
            context: MigrationStepContext,
            checkpoint: String?,
            reporter: MigrationReporter,
        ): StepExecuteResult {
            context.assertWriterLease(context.runId)
            return StepExecuteResult(done = true, completedUnits = 0)
        }
    }

enum class MigrationFailureKind {
    RECOVERABLE,
    PERMANENT,
    STALL,
    INSUFFICIENT_SPACE,
}

/** 冷启动升级页与个人配置导入共用同一套 step，只是 UI 与是否重检已完成项不同。 */
enum class MigrationTrigger {
    COLD_START,
    CONFIG_IMPORT,
}

sealed class MigrationRunResult {
    data object Succeeded : MigrationRunResult()
    data object NothingToDo : MigrationRunResult()
    data object RejectedDifferentTarget : MigrationRunResult()
    data class Failed(
        val kind: MigrationFailureKind,
        val stepId: String?,
        val message: String,
        val writerReleased: Boolean = false,
    ) : MigrationRunResult()
}

data class MigrationPublicUi(
    val blockingHome: Boolean = false,
    val percent: Int = 0,
    val message: String = "",
    val detail: String = "",
    val phase: String = "Idle",
    val failed: Boolean = false,
    val failureKind: MigrationFailureKind? = null,
    val canRetry: Boolean = false,
    val completedUnits: Int = 0,
    val totalUnits: Int = 0,
    val showProgressChrome: Boolean = false,
    val runId: String? = null,
)
