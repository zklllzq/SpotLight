package com.xmankevin.lightspot.util.display
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue

/**
 * L1 内存缓存：短文案与重复展示串命中后零 CPU。
 */
object DisplayCopyCache {
    const val FORMATTER_VERSION = 2

    /** Feed 全量标题预计算可达 800+ 条；512 易抖动淘汰，放大以稳定滚动期命中。 */
    private const val MAX_ENTRIES = 2048

    private val map = ConcurrentHashMap<String, String>()
    private val accessOrder = ConcurrentLinkedQueue<String>()

    fun cacheKey(kind: DisplayTextKind, raw: String): String =
        "$FORMATTER_VERSION:${kind.name}:${raw.hashCode()}:${raw.length}"

    fun getOrCompute(kind: DisplayTextKind, raw: String): String {
        if (raw.isEmpty()) return raw
        if (kind == DisplayTextKind.Raw || kind == DisplayTextKind.Code) return raw
        val key = cacheKey(kind, raw)
        val cached = map[key]
        if (cached != null) return cached
        val computed = DisplayCopyFormatter.formatForDisplayUncached(raw, kind)
        put(key, computed)
        return computed
    }

    fun clear() {
        map.clear()
        accessOrder.clear()
    }

    private fun put(key: String, value: String) {
        if (map.containsKey(key)) {
            map[key] = value
            return
        }
        while (map.size >= MAX_ENTRIES && accessOrder.isNotEmpty()) {
            val old = accessOrder.poll()
            if (old != null) map.remove(old)
        }
        map[key] = value
        accessOrder.offer(key)
    }
}
