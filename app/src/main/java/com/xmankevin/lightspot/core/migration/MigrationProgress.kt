package com.xmankevin.lightspot.core.migration

import kotlin.math.floor
import kotlin.math.max

/** 升级进行中用户可见阶段文案（东亚省略号 ⋯）。 */
const val MigrationRunningUserMessage = "请稍等，正在为您升级数据⋯"

sealed class MigrationUiState {
    data object Idle : MigrationUiState()
    data class Planning(
        val checkedSteps: Int,
        val totalSteps: Int,
        val label: String,
    ) : MigrationUiState()
    data class Running(
        val stepId: String,
        val label: String,
        val completedUnits: Int,
        val totalUnits: Int,
        val overallPercent: Int,
    ) : MigrationUiState()
    data class Validating(
        val label: String,
        val overallPercent: Int,
    ) : MigrationUiState()
    data class Cleaning(
        val label: String,
        val overallPercent: Int,
    ) : MigrationUiState()
    data object Succeeded : MigrationUiState()
    data class Failed(
        val stepId: String?,
        val attempt: Int,
        val recoverable: Boolean,
        val message: String,
    ) : MigrationUiState()
}

/** 对外阶段名（冷启动门控 / 无障碍 / 诊断按字面量比对）；不得用类名，正式包类名会被混淆。 */
val MigrationUiState.phaseName: String
    get() = when (this) {
        MigrationUiState.Idle -> "Idle"
        is MigrationUiState.Planning -> "Planning"
        is MigrationUiState.Running -> "Running"
        is MigrationUiState.Validating -> "Validating"
        is MigrationUiState.Cleaning -> "Cleaning"
        MigrationUiState.Succeeded -> "Succeeded"
        is MigrationUiState.Failed -> "Failed"
    }

class MigrationProgressTracker {
    var state: MigrationUiState = MigrationUiState.Idle
        private set

    var overallPercent: Int = 0
        private set

    var completedUnits: Int = 0
        private set

    var totalUnits: Int = 0
        private set

    private var totalDeclaredUnits: Int = 0
    private var completedDeclaredUnits: Int = 0
    private var percentFloor: Int = 0
    private var planFrozen: Boolean = false
    private var terminalCommitted: Boolean = false

    fun resetForNewRun() {
        state = MigrationUiState.Idle
        overallPercent = 0
        completedUnits = 0
        totalUnits = 0
        totalDeclaredUnits = 0
        completedDeclaredUnits = 0
        percentFloor = 0
        planFrozen = false
        terminalCommitted = false
    }

    fun enterPlanning(checkedSteps: Int, totalSteps: Int, label: String) {
        state = MigrationUiState.Planning(checkedSteps, totalSteps, label)
        completedUnits = checkedSteps.coerceAtLeast(0)
        totalUnits = totalSteps.coerceAtLeast(0)
        if (!planFrozen) {
            overallPercent = 0
        }
    }

    fun freezePlan(totalDeclaredUnits: Int) {
        this.totalDeclaredUnits = max(1, totalDeclaredUnits)
        this.completedDeclaredUnits = 0
        this.percentFloor = 0
        this.planFrozen = true
        this.terminalCommitted = false
        recompute(runningLabel = MigrationRunningUserMessage, stepId = "")
    }

    fun reportCompletedUnits(completed: Int) {
        completedDeclaredUnits = completed.coerceAtLeast(completedDeclaredUnits)
        recompute(runningLabel = MigrationRunningUserMessage, stepId = currentStepId())
    }

    fun expandTotal(newTotalDeclaredUnits: Int) {
        percentFloor = overallPercent
        totalDeclaredUnits = max(totalDeclaredUnits, newTotalDeclaredUnits)
        recompute(runningLabel = MigrationRunningUserMessage, stepId = currentStepId())
    }

    fun enterValidating(label: String) {
        state = MigrationUiState.Validating(label, overallPercent)
    }

    fun enterCleaning(label: String) {
        state = MigrationUiState.Cleaning(label, overallPercent)
    }

    fun markTerminalCommitComplete() {
        terminalCommitted = true
        overallPercent = 100
        state = MigrationUiState.Succeeded
    }

    fun fail(stepId: String?, attempt: Int, recoverable: Boolean, message: String) {
        state = MigrationUiState.Failed(stepId, attempt, recoverable, message)
    }

    private fun currentStepId(): String =
        (state as? MigrationUiState.Running)?.stepId.orEmpty()

    private fun recompute(runningLabel: String, stepId: String) {
        if (terminalCommitted) {
            overallPercent = 100
            state = MigrationUiState.Succeeded
            return
        }
        val total = totalDeclaredUnits.coerceAtLeast(1)
        val raw = floor(completedDeclaredUnits.toDouble() / total.toDouble() * 99.0).toInt()
        overallPercent = max(percentFloor, raw).coerceIn(0, 99)
        completedUnits = completedDeclaredUnits
        totalUnits = total
        state = MigrationUiState.Running(
            stepId = stepId,
            label = runningLabel,
            completedUnits = completedDeclaredUnits,
            totalUnits = total,
            overallPercent = overallPercent,
        )
    }
}
