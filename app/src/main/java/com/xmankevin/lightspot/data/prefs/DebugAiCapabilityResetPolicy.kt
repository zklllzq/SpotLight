package com.xmankevin.lightspot.data.prefs

/** Debug 升到 14715 写一次全部 DISABLED；Release 不跑。 */
object DebugAiCapabilityResetPolicy {
    const val TARGET_VERSION_CODE = 14715
    const val MIGRATION_KEY = "debug_ai_capability_disabled_14715"

    fun shouldReset(
        isDebug: Boolean,
        currentVersionCode: Int,
        alreadyMigrated: Boolean,
    ): Boolean = isDebug && currentVersionCode >= TARGET_VERSION_CODE && !alreadyMigrated

    fun targetChoice(): String = ModelChoice.DISABLED
}
