package com.xmankevin.lightspot.core.migration

import android.content.Context
import android.content.SharedPreferences

/**
 * 单行水印：lastApplied 与完成 step id。不写多行大字符串，避免 XML 缩进破坏 checksum。
 * 账本文件损坏时引擎用它恢复窗口，不得据此授权破坏性清理。
 */
class PrefsLedgerWatermarkBackend(
    private val prefs: SharedPreferences,
) : LedgerWatermarkBackend {

    override fun read(): LedgerWatermark? {
        if (!prefs.contains(KEY_LAST_APPLIED) && !prefs.contains(KEY_COMPLETED)) return null
        val lastApplied = prefs.getInt(KEY_LAST_APPLIED, 0)
        val completed = prefs.getString(KEY_COMPLETED, "").orEmpty()
            .split(',')
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .toSet()
        if (lastApplied <= 0 && completed.isEmpty()) return null
        return LedgerWatermark(lastApplied, completed)
    }

    override fun write(watermark: LedgerWatermark): Boolean {
        return prefs.edit()
            .putInt(KEY_LAST_APPLIED, watermark.lastAppliedVersionCode)
            .putString(KEY_COMPLETED, watermark.completedStepIds.sorted().joinToString(","))
            .commit()
    }

    companion object {
        const val KEY_LAST_APPLIED = "ledger_last_applied"
        const val KEY_COMPLETED = "ledger_completed_ids"

        fun from(context: Context): PrefsLedgerWatermarkBackend {
            return PrefsLedgerWatermarkBackend(
                context.getSharedPreferences(MigrationStateBootstrap.PREFS_NAME, Context.MODE_PRIVATE),
            )
        }
    }
}
