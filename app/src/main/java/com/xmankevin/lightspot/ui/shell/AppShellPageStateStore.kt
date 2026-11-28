package com.xmankevin.lightspot.ui.shell

import androidx.lifecycle.SavedStateHandle
import com.xmankevin.lightspot.util.concurrent.snapshotConcurrentKeys
import java.util.concurrent.ConcurrentHashMap

/**
 * 导航所有者 SavedStateHandle 上的页面内保态（筛选 / presented / expanded 等）。
 *
 * 键 = `shell_page_<pageKey>__<field>`；值只允许 String / Boolean / StringSet（Set 以 ArrayList 落 Bundle）。
 * 旋转 remount 与杀进程恢复读同一份；生产代码经 [com.xmankevin.lightspot.ui.adaptive.RotationPageStatePreserver] 门面访问。
 *
 * [ephemeral] 仅作门面 [com.xmankevin.lightspot.ui.adaptive.RotationPageStatePreserver.attach] 前的内存兜底，
 * 不碰 `SavedStateHandle`（其无参 / Map 构造均标了 `@VisibleForTesting`）。
 */
class AppShellPageStateStore private constructor(
    private val getValue: (String) -> Any?,
    private val putValue: (String, Any?) -> Unit,
    private val keys: () -> Set<String>,
) {
    constructor(savedStateHandle: SavedStateHandle) : this(
        getValue = { savedStateHandle.get<Any>(it) },
        putValue = { key, value ->
            if (value == null) savedStateHandle.remove<Any>(key) else savedStateHandle[key] = value
        },
        keys = { savedStateHandle.keys() },
    )

    fun getString(pageKey: String, field: String): String? =
        getValue(key(pageKey, field)) as? String

    fun putString(pageKey: String, field: String, value: String?) {
        putValue(key(pageKey, field), value)
    }

    fun getBoolean(pageKey: String, field: String): Boolean =
        getValue(key(pageKey, field)) as? Boolean ?: false

    fun putBoolean(pageKey: String, field: String, value: Boolean) {
        putValue(key(pageKey, field), if (value) true else null)
    }

    fun getStringSet(pageKey: String, field: String): Set<String> =
        (getValue(key(pageKey, field)) as? ArrayList<*>)?.map { it.toString() }?.toSet() ?: emptySet()

    fun putStringSet(pageKey: String, field: String, value: Set<String>) {
        putValue(key(pageKey, field), if (value.isEmpty()) null else ArrayList(value))
    }

    /** 清空某 pageKey 全部字段。 */
    fun clearPage(pageKey: String) {
        val prefix = pagePrefix(pageKey)
        keys().filter { it.startsWith(prefix) }.forEach { putValue(it, null) }
    }

    /** 清空全部页面保态（测试 / 重置）。 */
    fun clearAll() {
        keys().filter { it.startsWith(KEY_PREFIX) }.forEach { putValue(it, null) }
    }

    companion object {
        const val KEY_PREFIX = "shell_page_"
        private const val FIELD_SEPARATOR = "__"

        fun pagePrefix(pageKey: String): String = "$KEY_PREFIX$pageKey$FIELD_SEPARATOR"

        fun key(pageKey: String, field: String): String = "${pagePrefix(pageKey)}$field"

        /** attach 前的进程内兜底；杀进程不可恢复。导航所有者构造后必须换成 SavedStateHandle 实例。 */
        fun ephemeral(): AppShellPageStateStore {
            val memory = ConcurrentHashMap<String, Any>()
            return AppShellPageStateStore(
                getValue = { memory[it] },
                putValue = { key, value ->
                    if (value == null) memory.remove(key) else memory[key] = value
                },
                keys = { snapshotConcurrentKeys(memory) },
            )
        }
    }
}
