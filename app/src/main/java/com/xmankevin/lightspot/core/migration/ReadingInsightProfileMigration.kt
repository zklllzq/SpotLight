package com.xmankevin.lightspot.core.migration

import com.xmankevin.lightspot.data.insight.store.ReadingInsightSnapshot
import com.xmankevin.lightspot.data.prefs.AiUserProfileDataStore
import com.xmankevin.lightspot.data.prefs.MAX_INSIGHT_SNAPSHOTS

/**
 * 把旧独立洞察库里的周期快照迁入画像同一份存储。
 * 校验成功前不删旧库；调用方在确认画像已能读到快照后再撤旧入口。
 */
object ReadingInsightProfileMigration {
    suspend fun migrateSnapshots(
        snapshots: List<ReadingInsightSnapshot>,
        profileStore: AiUserProfileDataStore,
    ): Int {
        profileStore.upsertInsightSnapshots(snapshots)
        return snapshots.size
    }

    /**
     * 旧库是否已全部并进画像。画像每个周期只留最新一份，早先版本同一周期会攒下多份，
     * 所以按周期判断，不按 id 逐条对；超出份数上限被裁掉的旧周期也算迁完。
     */
    fun isMerged(legacy: List<ReadingInsightSnapshot>, merged: List<ReadingInsightSnapshot>): Boolean {
        val mergedAt = merged.associate { it.periodLabel to it.generatedAt }
        val oldestKept = merged.minOfOrNull { it.generatedAt }
        return legacy.all { snapshot ->
            val at = mergedAt[snapshot.periodLabel]
            if (at != null) {
                at >= snapshot.generatedAt
            } else {
                merged.size >= MAX_INSIGHT_SNAPSHOTS && oldestKept != null && snapshot.generatedAt <= oldestKept
            }
        }
    }
}
