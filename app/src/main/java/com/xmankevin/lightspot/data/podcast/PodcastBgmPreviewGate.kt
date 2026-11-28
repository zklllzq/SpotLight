package com.xmankevin.lightspot.data.podcast

object PodcastBgmPreviewGate {
    fun shouldAccept(
        boundOwner: String?,
        boundRevision: Long,
        incomingOwner: String,
        incomingRevision: Long,
    ): Boolean {
        if (boundOwner == null || boundOwner != incomingOwner) return true
        return incomingRevision >= boundRevision
    }
}
