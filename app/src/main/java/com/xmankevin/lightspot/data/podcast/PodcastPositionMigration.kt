package com.xmankevin.lightspot.data.podcast

/**
 * 把 PodcastEntry.lastPlaybackPositionMs 拷进 PositionStore 的纯规划：已有 store 记录不覆盖。
 */
object PodcastPositionMigration {
    const val STEP_ID = "podcast_position_v14902"
    const val EVENT_COPIED = "migration.podcast_position.copied"
    const val EVENT_KEPT_STORE = "migration.podcast_position.kept_store"
    const val EVENT_NOOP = "migration.podcast_position.noop"

    fun copiesToApply(
        legacyById: Map<String, Long>,
        storeKeys: Set<String>,
    ): Map<String, Long> {
        val out = LinkedHashMap<String, Long>()
        for ((id, ms) in legacyById) {
            if (id.isBlank() || ms <= 0L) continue
            if (id in storeKeys) continue
            out[id] = ms
        }
        return out
    }
}
