package com.xmankevin.lightspot.data.insight.profile

import com.xmankevin.lightspot.data.prefs.AiUserProfileDataStore

fun filterRetainedReadingFacts(
    facts: List<AiProfileReadingFactRecord>,
    favoriteLinks: Set<String>,
    now: Long = System.currentTimeMillis(),
    retentionMs: Long = READING_FACT_INSIGHT_RETENTION_MS,
): List<AiProfileReadingFactRecord> =
    facts.filter { fact ->
        fact.link in favoriteLinks || now - fact.lastReadAtMillis <= retentionMs
    }

/**
 * 画像任务落库用。总结要跑几十秒，这期间关页写下的阅读和改组回写的组名以库里当前那份为准，
 * 不拿任务开跑时的旧列表盖掉。返回实际写下的画像。
 */
suspend fun AiUserProfileDataStore.writeKeepingLiveFacts(
    profile: AiUserProfile,
    favoriteLinks: Set<String>,
    factsAsOf: Long,
): AiUserProfile = updateProfile { current ->
    if (current == null) {
        profile
    } else {
        profile.copy(
            readingFacts = filterRetainedReadingFacts(current.readingFacts, favoriteLinks, factsAsOf),
            readingFactsUpdatedAtMillis = current.readingFactsUpdatedAtMillis,
        )
    }
}
