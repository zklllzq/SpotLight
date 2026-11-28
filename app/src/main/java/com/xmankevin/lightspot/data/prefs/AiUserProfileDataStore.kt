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
import com.xmankevin.lightspot.data.prefs.core.JsonPreferenceStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.aiUserProfileDataStore: DataStore<Preferences> by aiAppPreferencesDataStore(
    name = "ai_user_profile",
)

private const val KEY_PROFILE_JSON = "profile_json"
private const val KEY_PENDING_FULL_REFRESH = "pending_full_refresh_after_cleanup"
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

    suspend fun setProfile(profile: AiUserProfile) {
        write(profile)
    }

    suspend fun clearAll() {
        clear()
    }

    suspend fun mergeImported(profile: AiUserProfile?) {
        if (profile == null) return
        setProfile(profile)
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
