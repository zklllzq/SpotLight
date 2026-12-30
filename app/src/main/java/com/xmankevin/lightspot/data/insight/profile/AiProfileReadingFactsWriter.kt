package com.xmankevin.lightspot.data.insight.profile
import android.util.Log
import com.xmankevin.lightspot.data.llm.aiprofile.AiProfileScheduler
import com.xmankevin.lightspot.data.prefs.FavoritesDataStore
import com.xmankevin.lightspot.data.prefs.InboxTriageDataStore
import com.xmankevin.lightspot.data.prefs.ReadLinksDataStore

import com.xmankevin.lightspot.data.insight.article.ArticleReadingSessionSnapshot
import com.xmankevin.lightspot.util.coroutines.runCatchingCancellable

/** 与 AiProfileRunner 同域日志标签（LogTagInventory 只许删不许增）。 */
private const val TAG = "LightSpot/AiProfileRunner"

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
        val hadExisting = profileStore.getProfile()?.readingFacts.orEmpty().any { it.link == session.link }
        if (!hadExisting && session.link !in readLinksAdmission) return false

        val readLinksTimestamps = readLinksDataStore.getReadLinksWithTimestamps()
        val heapLookup = loadReadingFactHeapLookup(inboxTriageDataStore)
        val favoriteLinks = favoritesDataStore.getFavoriteLinks()
        val now = System.currentTimeMillis()
        val lastReadAt = maxOf(now, readLinksTimestamps[session.link] ?: 0L)

        val updated = profileStore.updateProfile { current ->
            val facts = current?.readingFacts.orEmpty().toMutableList()
            val index = facts.indexOfFirst { it.link == session.link }
            if (index >= 0) {
                val old = facts[index]
                val totalDwell = old.totalDwellMs + session.dwellMs
                val wc = maxOf(old.wordCount, session.wordCount)
                facts[index] = old.copy(
                    title = session.title.ifBlank { old.title },
                    source = session.source.ifBlank { old.source },
                    peerMatchText = session.peerMatchText.ifBlank { old.peerMatchText }
                        .let { if (session.peerMatchText.length > it.length) session.peerMatchText else it },
                    lastReadAtMillis = lastReadAt,
                    totalDwellMs = totalDwell,
                    wordCount = wc,
                    engagementRatio = computeReadingEngagementRatio(totalDwell, wc),
                ).withHeapIdentity(heapLookup.identityFor(session.link, old.heapIdentity))
            } else {
                facts.add(
                    AiProfileReadingFactRecord(
                        link = session.link,
                        title = session.title,
                        source = session.source,
                        peerMatchText = session.peerMatchText,
                        lastReadAtMillis = lastReadAt,
                        totalDwellMs = session.dwellMs,
                        wordCount = session.wordCount,
                        engagementRatio = computeReadingEngagementRatio(session.dwellMs, session.wordCount),
                    ).withHeapIdentity(heapLookup.identityFor(session.link, ReadingFactHeapIdentity())),
                )
            }
            (current ?: AiUserProfile()).copy(
                readingFacts = filterRetainedReadingFacts(facts, favoriteLinks, now),
                readingFactsUpdatedAtMillis = now,
            )
        }
        if (
            shouldEnqueueReadingFactsProfileRefresh(
                previousGeneratedAtMillis = updated.generatedAtMillis,
                readingFacts = updated.readingFacts,
                readingFactsUpdatedAtMillis = now,
            )
        ) {
            aiProfileScheduler.enqueueAiProfileRefresh(AiProfileRefreshTrigger.IncrementalReadingFacts)
        }
        return true
    }

    /** 收藏或文章播客把可跳过升成现在读后，记入阅读习惯。已有事实不缩短字数，档位只改分流库。 */
    suspend fun recordPromotedNow(link: String, title: String, source: String) {
        if (link.isBlank()) return
        val heapLookup = loadReadingFactHeapLookup(inboxTriageDataStore)
        val favoriteLinks = favoritesDataStore.getFavoriteLinks()
        val now = System.currentTimeMillis()
        aiUserProfileDataStore.updateProfile { current ->
            val merged = current?.readingFacts.orEmpty().toMutableList()
            val index = merged.indexOfFirst { it.link == link }
            if (index >= 0) {
                val old = merged[index]
                merged[index] = old.copy(
                    title = title.ifBlank { old.title },
                    source = source.ifBlank { old.source },
                ).withHeapIdentity(heapLookup.identityFor(link, old.heapIdentity))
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
                    ).withHeapIdentity(heapLookup.identityFor(link, ReadingFactHeapIdentity())),
                )
            }
            (current ?: AiUserProfile()).copy(
                readingFacts = filterRetainedReadingFacts(merged, favoriteLinks, now),
                readingFactsUpdatedAtMillis = now,
            )
        }
    }

    /**
     * 组更名、合并、取消合并、换组或再次分流后，按当前组回写阅读事实的组编号和组名。
     * 只改组名不算新的阅读，不动 [AiUserProfile.readingFactsUpdatedAtMillis]，免得每次分流都多触发一次画像刷新。
     * 失败只记日志：分流结果已经落盘，不能因为回写把分流或改组判成失败。
     */
    suspend fun rewriteHeapsFromCurrentTriage() {
        runCatchingCancellable {
            val facts = aiUserProfileDataStore.getProfile()?.readingFacts.orEmpty()
            if (facts.isEmpty()) return@runCatchingCancellable
            val lookup = loadReadingFactHeapLookup(inboxTriageDataStore)
            if (rewriteReadingFactsForCurrentHeaps(facts, lookup) == facts) return@runCatchingCancellable
            aiUserProfileDataStore.updateProfile { current ->
                val base = current ?: AiUserProfile()
                base.copy(readingFacts = rewriteReadingFactsForCurrentHeaps(base.readingFacts, lookup))
            }
        }.onFailure { Log.w(TAG, "rewrite reading fact heaps failed", it) }
    }
}
