package com.xmankevin.lightspot.core.migration

import com.xmankevin.lightspot.data.insight.store.ReadingInsightSnapshot
import com.xmankevin.lightspot.data.prefs.sql.ListRowJsonEngine
import com.xmankevin.lightspot.data.prefs.sql.ListSqlStore

/** 按旧独立洞察库的落盘格式写行，造升级前的数据。 */
internal suspend fun ListSqlStore.putLegacyReadingInsights(vararg snapshots: ReadingInsightSnapshot) {
    val ns = LegacyReadingInsightSnapshotStore.NS
    val rows = ListRowJsonEngine(ns, ReadingInsightSnapshot.serializer())
    edit(listOf(ns)) { tx ->
        snapshots.forEach { rows.put(tx, it.id, it, ts = it.generatedAt, ord = -it.generatedAt) }
    }
}
