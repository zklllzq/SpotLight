package com.xmankevin.lightspot.data.podcast

data class PodcastPlaybackTransition(
    val transitionId: Long,
    val fromPodcastId: String?,
    val toPodcastId: String,
    val mediaItemId: String,
)

object PodcastPlaybackTransitionPolicy {
    const val ResumeLeadInMs: Long = 3_000L

    fun outgoingPositionToPersist(
        memoryEnabled: Boolean,
        positionMs: Long,
        completed: Boolean,
    ): Long? {
        if (!memoryEnabled) return null
        if (completed) return 0L
        return positionMs.coerceAtLeast(0L)
    }

    fun incomingStartPositionMs(
        memoryEnabled: Boolean,
        storedPositionMs: Long,
        leadInMs: Long = ResumeLeadInMs,
    ): Long {
        if (!memoryEnabled) return 0L
        return (storedPositionMs - leadInMs).coerceAtLeast(0L)
    }

    fun shouldApplyCallback(
        callbackTransitionId: Long,
        currentTransitionId: Long,
    ): Boolean = callbackTransitionId == currentTransitionId

    /**
     * seekTo / setMediaItems 会同步触发 Player.Listener，此时 currentPosition 常为 0。
     * 切曲未 commit 前不得把 listener/tick 快照公开，否则 UI 会先滑到 0 再滑到记忆位置。
     */
    fun shouldPublishPlayerSnapshot(incomingSwitchUncommitted: Boolean): Boolean =
        !incomingSwitchUncommitted

    /**
     * 系统 next 不得先把新曲 0ms 公开：先解析 resume，再一次性发布 id+position。
     */
    fun publicProgressForIncoming(
        toPodcastId: String,
        resumePositionMs: Long,
        durationMs: Long,
        durationUnknown: Boolean,
        revision: Long,
    ): PodcastCurrentProgressState =
        PodcastPlaybackProgressPolicy.nextProgressAfterSwitch(
            newPodcastId = toPodcastId,
            startPositionMs = resumePositionMs,
            durationMs = durationMs,
            durationUnknown = durationUnknown,
            nextRevision = revision,
        )
}
