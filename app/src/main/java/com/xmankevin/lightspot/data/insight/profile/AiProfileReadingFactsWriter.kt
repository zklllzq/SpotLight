package com.xmankevin.lightspot.data.insight.profile
import com.xmankevin.lightspot.data.llm.aiprofile.AiProfileScheduler
import com.xmankevin.lightspot.data.prefs.FavoritesDataStore
import com.xmankevin.lightspot.data.prefs.InboxTriageDataStore
import com.xmankevin.lightspot.data.prefs.ReadLinksDataStore

import com.xmankevin.lightspot.data.insight.article.ArticleReadingSessionSnapshot
class AiProfileReadingFactsWriter(
    private val readLinksDataStore: ReadLinksDataStore,
    private val inboxTriageDataStore: InboxTriageDataStore,
    private val favoritesDataStore: FavoritesDataStore,
    private val aiProfileScheduler: AiProfileScheduler,
    private val aiUserProfileDataStore: com.xmankevin.lightspot.data.prefs.AiUserProfileDataStore,
) {
    suspend fun appendOrAccumulateSession(
        session: ArticleReadingSessionSnapshot,
        readLinksAdmission: Set<String>,
    ): Boolean {
        if (session.dwellMs < READING_FACT_MIN_DWELL_MS) return false
        val profileStore = aiUserProfileDataStore
        val previous = profileStore.getProfile()
        val existing = previous?.readingFacts.orEmpty()
        val hadExisting = existing.any { it.link == session.link }
        if (!hadExisting && session.link !in readLinksAdmission) return false

        val readLinksTimestamps = readLinksDataStore.getReadLinksWithTimestamps()
        val triageLabel = inboxTriageDataStore.getTriageLabel(session.link)
        val now = System.currentTimeMillis()
        val lastReadAt = maxOf(now, readLinksTimestamps[session.link] ?: 0L)

        val mergedFacts = existing.toMutableList()
        val index = mergedFacts.indexOfFirst { it.link == session.link }
        if (index >= 0) {
            val old = mergedFacts[index]
            val totalDwell = old.totalDwellMs + session.dwellMs
            val wc = maxOf(old.wordCount, session.wordCount)
            mergedFacts[index] = old.copy(
                title = session.title.ifBlank { old.title },
                source = session.source.ifBlank { old.source },
                peerMatchText = session.peerMatchText.ifBlank { old.peerMatchText }
                    .let { if (session.peerMatchText.length > it.length) session.peerMatchText else it },
                lastReadAtMillis = lastReadAt,
                totalDwellMs = totalDwell,
                wordCount = wc,
                engagementRatio = computeReadingEngagementRatio(totalDwell, wc),
                triageLabel = triageLabel,
            )
        } else {
            mergedFacts.add(
                AiProfileReadingFactRecord(
                    link = session.link,
                    title = session.title,
                    source = session.source,
                    peerMatchText = session.peerMatchText,
                    lastReadAtMillis = lastReadAt,
                    totalDwellMs = session.dwellMs,
                    wordCount = session.wordCount,
                    engagementRatio = computeReadingEngagementRatio(session.dwellMs, session.wordCount),
                    triageLabel = triageLabel,
                ),
            )
        }

        val favoriteLinks = favoritesDataStore.getFavoriteLinks()
        val retained = filterRetainedReadingFacts(mergedFacts, favoriteLinks, now)
        if (retained == existing && !hadExisting && index < 0) return false

        val updatedProfile = (previous ?: AiUserProfile()).copy(
            readingFacts = retained,
            readingFactsUpdatedAtMillis = now,
        )
        profileStore.setProfile(updatedProfile)
        if (
            shouldEnqueueReadingFactsProfileRefresh(
                previousGeneratedAtMillis = previous?.generatedAtMillis ?: 0L,
                readingFacts = retained,
                readingFactsUpdatedAtMillis = now,
            )
        ) {
            aiProfileScheduler.enqueueAiProfileRefresh(AiProfileRefreshTrigger.IncrementalReadingFacts)
        }
        return true
    }

    /** 收藏或文章播客把可跳过升成现在读后，记入阅读习惯。已有事实只改档位，不缩短字数。 */
    suspend fun recordPromotedNow(link: String, title: String, source: String) {
        if (link.isBlank()) return
        val profileStore = aiUserProfileDataStore
        val previous = profileStore.getProfile()
        val existing = previous?.readingFacts.orEmpty()
        val now = System.currentTimeMillis()
        val merged = existing.toMutableList()
        val index = merged.indexOfFirst { it.link == link }
        if (index >= 0) {
            val old = merged[index]
            merged[index] = old.copy(
                title = title.ifBlank { old.title },
                source = source.ifBlank { old.source },
                triageLabel = InboxTriageLabelAtRead.NOW,
            )
        } else {
            merged.add(
                AiProfileReadingFactRecord(
                    link = link,
                    title = title,
                    source = source,
                    lastReadAtMillis = now,
                    totalDwellMs = 0L,
                    wordCount = 0,
                    engagementRatio = 0f,
                    triageLabel = InboxTriageLabelAtRead.NOW,
                ),
            )
        }
        val favoriteLinks = favoritesDataStore.getFavoriteLinks()
        val retained = filterRetainedReadingFacts(merged, favoriteLinks, now)
        profileStore.setProfile(
            (previous ?: AiUserProfile()).copy(
                readingFacts = retained,
                readingFactsUpdatedAtMillis = now,
            ),
        )
    }
}
