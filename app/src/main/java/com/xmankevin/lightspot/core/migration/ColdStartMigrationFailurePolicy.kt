package com.xmankevin.lightspot.core.migration

object ColdStartMigrationFailurePolicy {
    fun kindOf(result: MigrationRunResult.Failed): MigrationFailureKind = result.kind

    fun userMessage(kind: MigrationFailureKind): String = when (kind) {
        MigrationFailureKind.RECOVERABLE -> "升级被打断，可以再试一次。"
        MigrationFailureKind.PERMANENT -> "升级无法继续，请安全退出应用。"
        MigrationFailureKind.STALL -> "升级似乎卡住了。确认没有其它写入后可再试一次。"
        MigrationFailureKind.INSUFFICIENT_SPACE -> "存储空间不足，请清理后再试。数据尚未改动。"
    }

    fun headline(kind: MigrationFailureKind?): String =
        userMessage(kind ?: MigrationFailureKind.RECOVERABLE)

    fun detail(engineMessage: String, kind: MigrationFailureKind?): String? {
        val trimmed = engineMessage.trim()
        if (trimmed.isEmpty()) return null
        if (trimmed == headline(kind)) return null
        return trimmed
    }

    fun shouldAutoRetry(
        kind: MigrationFailureKind,
        attempt: Int,
        stallWriterReleased: Boolean?,
    ): Boolean = when (kind) {
        MigrationFailureKind.RECOVERABLE -> attempt == 0
        MigrationFailureKind.STALL -> attempt == 0 && stallWriterReleased == true
        MigrationFailureKind.PERMANENT,
        MigrationFailureKind.INSUFFICIENT_SPACE,
        -> false
    }
}
