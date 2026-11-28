package com.xmankevin.lightspot.cli

object CliObservePolicy {
    /** 命令成败不得被观察是否采全改写。 */
    @Suppress("UNUSED_PARAMETER")
    fun commandOutcomeUnchangedByObserve(
        command: CliCommandColumn,
        observeComplete: Boolean,
    ): CliCommandColumn = command

    /**
     * 探针未挂上 → 还没采。
     * 探针已挂但六角色键不齐 → 声称在采却没采全。
     * 六键齐了就是同窗采到了（某角色还没贴 Backdrop 也算采到，写在 roles 里）。
     */
    fun glassState(
        probeInstalled: Boolean,
        mapComplete: Boolean,
    ): CliGlassSampleState = when {
        !probeInstalled -> CliGlassSampleState.NOT_YET_SAMPLED
        !mapComplete -> CliGlassSampleState.CLAIMED_SAMPLING_BUT_EMPTY
        else -> CliGlassSampleState.PRESENT
    }

    fun glassObserveFailed(state: CliGlassSampleState): Boolean =
        state == CliGlassSampleState.CLAIMED_SAMPLING_BUT_EMPTY

    fun logsComplete(pumpAttached: Boolean, lineCount: Int): Boolean =
        pumpAttached && lineCount > 0
}
