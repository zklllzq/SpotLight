package com.xmankevin.lightspot.data.prefs

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import com.xmankevin.lightspot.data.insight.profile.AiUserProfile
import com.xmankevin.lightspot.data.insight.profile.readingFactsNeedDepthRecompute
import com.xmankevin.lightspot.data.insight.profile.recomputeReadingFactsEngagement
import com.xmankevin.lightspot.data.insight.store.ReadingInsightSnapshot
import com.xmankevin.lightspot.data.prefs.core.JsonPreferenceStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.aiUserProfileDataStore: DataStore<Preferences> by aiAppPreferencesDataStore(
    name = "ai_user_profile",
)

private const val KEY_PROFILE_JSON = "profile_json"
private const val KEY_PENDING_FULL_REFRESH = "pending_full_refresh_after_cleanup"
internal const val MAX_INSIGHT_SNAPSHOTS = 50
/** 与 AiProfileRunner 同域日志标签（LogTagInventory 只许删不许增）。 */
private const val TAG = "LightSpot/AiProfileRunner"

class AiUserProfileDataStore(private val context: Context) : JsonPreferenceStore<AiUserProfile?>(
    dataStore = context.aiUserProfileDataStore,
    keyName = KEY_PROFILE_JSON,
    serializer = JsonPreferenceStore.serializerOf<AiUserProfile>(),
    default = null,
    onDecodeError = { json, e ->
        Log.w(TAG, "$KEY_PROFILE_JSON 解析失败，画像回退 null len=${json?.length ?: 0}", e)
    },
) {
    val profileFlow: Flow<AiUserProfile?> = flow

    suspend fun getProfile(): AiUserProfile? = read()

    /** 覆盖安装与个人配置导入的迁移步用来判断已存深度是否还不是 500 字/分钟。 */
    suspend fun readingDepthNeedsRecompute(): Boolean =
        readingFactsNeedDepthRecompute(read()?.readingFacts.orEmpty())

    /** 用已存停留时间和字数重算深度比例并写回。没有可改的记录时返回 0。 */
    suspend fun recomputeStoredReadingDepth(): Int {
        val profile = read() ?: return 0
        if (!readingFactsNeedDepthRecompute(profile.readingFacts)) return 0
        val next = recomputeReadingFactsEngagement(profile.readingFacts)
        write(profile.copy(readingFacts = next))
        return next.size
    }

    /** 写画像主体。洞察快照由 [upsertInsightSnapshots] 另写，这里按周期留较新的，不拿调用方手里的旧快照盖掉。 */
    suspend fun setProfile(profile: AiUserProfile) {
        updateProfile { profile }
    }

    /** 在同一个事务里读改写画像主体。[transform] 拿到的是写入当时的画像，不会冲掉别处刚写下的阅读事实和组名。 */
    suspend fun updateProfile(transform: (AiUserProfile?) -> AiUserProfile): AiUserProfile {
        var written = AiUserProfile()
        update { current ->
            val next = transform(current)
            next.copy(
                readingInsightSnapshots = newestInsightSnapshots(
                    next.readingInsightSnapshots + current?.readingInsightSnapshots.orEmpty(),
                ),
            ).also { written = it }
        }
        return written
    }

    val insightSnapshotsFlow: Flow<List<ReadingInsightSnapshot>> =
        profileFlow.map { it?.readingInsightSnapshots.orEmpty() }

    suspend fun getInsightSnapshots(): List<ReadingInsightSnapshot> =
        read()?.readingInsightSnapshots.orEmpty()

    /** 同一周期只留最新一份；最多留最近 [MAX_INSIGHT_SNAPSHOTS] 份。一次写完，读改写在同一个事务里，不冲掉并发写入的阅读事实。 */
    suspend fun upsertInsightSnapshots(snapshots: List<ReadingInsightSnapshot>) {
        if (snapshots.isEmpty()) return
        update { current ->
            val base = current ?: AiUserProfile()
            base.copy(readingInsightSnapshots = newestInsightSnapshots(snapshots + base.readingInsightSnapshots))
        }
    }

    /** 每个周期留生成时间最新的一份，时间相同取排在前面的。 */
    private fun newestInsightSnapshots(candidates: List<ReadingInsightSnapshot>): List<ReadingInsightSnapshot> =
        candidates.sortedByDescending { it.generatedAt }
            .distinctBy { it.periodLabel }
            .take(MAX_INSIGHT_SNAPSHOTS)

    suspend fun clearAll() {
        clear()
    }

    /** 导入覆盖本机；旧包没有洞察快照时保留本机那份。 */
    suspend fun mergeImported(profile: AiUserProfile?) {
        if (profile == null) return
        update { current ->
            if (profile.readingInsightSnapshots.isNotEmpty()) {
                profile
            } else {
                profile.copy(readingInsightSnapshots = current?.readingInsightSnapshots.orEmpty())
            }
        }
    }

    val pendingFullRefreshAfterCleanup: Flow<Boolean> =
        context.aiUserProfileDataStore.data.map {
            it[booleanPreferencesKey(KEY_PENDING_FULL_REFRESH)] ?: false
        }

    suspend fun getPendingFullRefreshAfterCleanup(): Boolean =
        pendingFullRefreshAfterCleanup.first()

    suspend fun setPendingFullRefreshAfterCleanup(pending: Boolean) {
        context.aiUserProfileDataStore.edit { prefs ->
            prefs[booleanPreferencesKey(KEY_PENDING_FULL_REFRESH)] = pending
        }
    }

    suspend fun consumePendingFullRefreshAfterCleanup(): Boolean {
        val pending = getPendingFullRefreshAfterCleanup()
        if (pending) setPendingFullRefreshAfterCleanup(false)
        return pending
    }
}
