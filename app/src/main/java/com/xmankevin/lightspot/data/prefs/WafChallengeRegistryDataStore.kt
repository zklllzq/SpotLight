package com.xmankevin.lightspot.data.prefs

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import com.xmankevin.lightspot.data.article.WafChallengeRegistryPersistence
import com.xmankevin.lightspot.data.prefs.core.JsonPreferenceStore

private val Context.wafChallengeRegistryDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "waf_challenge_registry",
)

/**
 * WAF 源站登记表持久化。
 *
 * 只保存精确 host → 首次命中时间，不保存 Cookie 或正文。每个 host 独立成项，
 * 不做根域合并，避免不同 RSS 源或子域之间串用解锁状态。
 *
 * 读回时过滤空 host 与负时间戳（旧格式 `{"host":1712345678901}` 直接兼容）；JSON 损坏记 Log.w 并回退空表。
 */
class WafChallengeRegistryDataStore(
    context: Context,
) : JsonPreferenceStore<Map<String, Long>>(
    dataStore = context.wafChallengeRegistryDataStore,
    keyName = "entries_json",
    serializer = JsonPreferenceStore.serializerOf<Map<String, Long>>(),
    default = emptyMap(),
    onDecodeError = { json, e ->
        Log.w(TAG, "entries_json 解码失败，回退空表 len=${json?.length ?: 0}", e)
    },
), WafChallengeRegistryPersistence {

    private val humanHostsStore = JsonPreferenceStore<Set<String>>(
        dataStore = context.wafChallengeRegistryDataStore,
        keyName = "human_captcha_hosts_json",
        serializer = JsonPreferenceStore.serializerOf<Set<String>>(),
        default = emptySet<String>(),
        onDecodeError = { json, e ->
            Log.w(TAG, "human_captcha_hosts_json 解码失败，回退空集 len=${json?.length ?: 0}", e)
        },
    )

    override suspend fun readEntries(): Map<String, Long> = sanitizeEntries(read())

    override suspend fun writeEntries(entries: Map<String, Long>) {
        write(entries.toSortedMap())
    }

    override suspend fun readHumanCaptchaHosts(): Set<String> =
        humanHostsStore.read().filter { it.isNotBlank() }.toSet()

    override suspend fun writeHumanCaptchaHosts(hosts: Set<String>) {
        humanHostsStore.write(hosts.filter { it.isNotBlank() }.toSortedSet())
    }

    companion object {
        /** 与 WAF 解锁链路同域日志标签（LogTagInventory 只许删不许增）。 */
        private const val TAG = "ArticleWafUnlock"

        /** 丢弃空 host 与负时间戳；键顺序保持输入顺序。 */
        fun sanitizeEntries(entries: Map<String, Long>): Map<String, Long> =
            entries.filter { (host, firstSeenMs) -> host.isNotBlank() && firstSeenMs >= 0L }
    }
}
