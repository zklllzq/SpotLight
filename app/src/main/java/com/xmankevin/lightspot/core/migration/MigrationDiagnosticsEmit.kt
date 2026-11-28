package com.xmankevin.lightspot.core.migration

import android.util.Log
import com.xmankevin.lightspot.core.diagnostics.DiagnosticDomain
import com.xmankevin.lightspot.core.diagnostics.DiagnosticRedaction
import com.xmankevin.lightspot.core.diagnostics.StructuredDiagnosticEvent
import com.xmankevin.lightspot.core.diagnostics.StructuredDiagnosticSink

/** 迁移引擎的结构化诊断事件（MIGRATION 域；checkpoint 只落脱敏摘要）与 logcat 输出。 */
internal fun StructuredDiagnosticSink.emitMigration(
    event: String,
    runId: String,
    stepId: String? = null,
    phase: String? = null,
    checkpoint: String? = null,
    attempt: Int? = null,
    completedUnits: Int? = null,
    errorClass: String? = null,
) {
    emit(
        StructuredDiagnosticEvent(
            timestampMs = 0L,
            domain = DiagnosticDomain.MIGRATION,
            event = event,
            runId = runId,
            stepId = stepId,
            phase = phase,
            checkpointDigest = DiagnosticRedaction.checkpointDigest(checkpoint),
            attempt = attempt,
            completedUnits = completedUnits,
            errorClass = errorClass,
        ),
    )
}

internal object MigrationEngineLog {
    private const val TAG = "VersionAwareMigration"

    fun info(message: String) {
        try {
            Log.i(TAG, message)
        } catch (_: RuntimeException) {
            // android.jar 单测 stub 会抛 RuntimeException("Stub!")，真机 logcat 仍走 Log.i。
        }
    }

    fun warn(message: String) {
        try {
            Log.w(TAG, message)
        } catch (_: RuntimeException) {
        }
    }
}
