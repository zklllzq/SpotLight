package com.xmankevin.lightspot.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.anomalyDismissPrefs: DataStore<Preferences> by aiAppPreferencesDataStore(
    name = "anomaly_dismiss",
)

/**
 * 异常块「已读」持久化：按 [com.xmankevin.lightspot.data.insight.anomaly.AnomalyAlert.signature] 去重；已读后该组不再出现。
 *
 * 数据形态：`anomaly.read.v1` 存为紧凑字符串 `sig1:ts1,sig2:ts2,...`（`ts` 单位秒，避免精度冗余）。
 * 读取时在内存里展开为 `Map<String, Long>`，写入时 prune 掉超过 [MAX_ENTRIES]（FIFO，淘汰最早）与 [EXPIRY_MS] 的条目。
 *
 * 采用原生分隔串而非 `stringSetPreferencesKey`：后者无法保存时间戳，无法按写入顺序 FIFO，且无法按时间过期。
 */
class AnomalyDismissStore(private val context: Context) {
    @Volatile
    private var signaturesReady = false
    @Volatile
    private var signaturesCache: Set<String> = emptySet()
    private val _readSignaturesPeekReady = MutableStateFlow(false)
    val readSignaturesPeekReady: StateFlow<Boolean> = _readSignaturesPeekReady.asStateFlow()

    private fun markSignaturesReady(keys: Set<String>) {
        signaturesCache = keys
        signaturesReady = true
        if (!_readSignaturesPeekReady.value) _readSignaturesPeekReady.value = true
    }

    companion object {
        /** Key 版本带 `.v1` 前缀，未来若签名算法升级可平滑切换。 */
        private val KEY_READ = stringPreferencesKey("anomaly.read.v1")
        const val MAX_ENTRIES = 500
        const val EXPIRY_MS: Long = 30L * 24 * 60 * 60 * 1000
        private const val ENTRY_SEP = ','
        private const val FIELD_SEP = ':'
    }

    suspend fun markRead(signature: String) {
        if (signature.isBlank()) return
        val nowSec = System.currentTimeMillis() / 1000
        context.anomalyDismissPrefs.edit { prefs ->
            val map = parse(prefs[KEY_READ].orEmpty())
            map.remove(signature)
            map[signature] = nowSec
            pruneInPlace(map, nowSec)
            prefs[KEY_READ] = encodeFrom(map)
            markSignaturesReady(map.keys.toSet())
        }
    }

    fun peekReadSignatures(): Set<String>? = if (signaturesReady) signaturesCache else null

    suspend fun preloadReadSignatures() {
        if (signaturesReady) return
        readSignatures()
    }

    suspend fun readSignatures(): Set<String> {
        val raw = context.anomalyDismissPrefs.data.map { it[KEY_READ].orEmpty() }.first()
        val nowSec = System.currentTimeMillis() / 1000
        val map = parse(raw)
        pruneInPlace(map, nowSec)
        val keys = map.keys.toSet()
        markSignaturesReady(keys)
        return keys
    }

    private fun parse(raw: String): LinkedHashMap<String, Long> {
        if (raw.isBlank()) return LinkedHashMap()
        val map = LinkedHashMap<String, Long>()
        raw.split(ENTRY_SEP).forEach { seg ->
            if (seg.isBlank()) return@forEach
            val idx = seg.indexOf(FIELD_SEP)
            if (idx <= 0) return@forEach
            val sig = seg.substring(0, idx)
            val ts = seg.substring(idx + 1).toLongOrNull() ?: return@forEach
            map[sig] = ts
        }
        return map
    }

    private fun encodeFrom(map: LinkedHashMap<String, Long>): String =
        map.entries.joinToString(ENTRY_SEP.toString()) { "${it.key}$FIELD_SEP${it.value}" }

    private fun pruneInPlace(map: LinkedHashMap<String, Long>, nowSec: Long): Boolean {
        val expiryCutoffSec = nowSec - EXPIRY_MS / 1000
        val iter = map.entries.iterator()
        var changed = false
        while (iter.hasNext()) {
            val (_, ts) = iter.next()
            if (ts < expiryCutoffSec) {
                iter.remove()
                changed = true
            }
        }
        while (map.size > MAX_ENTRIES) {
            val firstKey = map.keys.iterator().next()
            map.remove(firstKey)
            changed = true
        }
        return changed
    }
}
