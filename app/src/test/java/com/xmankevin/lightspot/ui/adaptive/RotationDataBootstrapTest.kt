package com.xmankevin.lightspot.ui.adaptive

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [RotationBootstrapHolder] + [applyBootstrapCache]：bootstrap 缓存命中与 shouldCache 门控。
 */
class RotationDataBootstrapTest {

    @Test
    fun holder_initialValue_returned() {
        val holder = RotationBootstrapHolder(initial = emptyList<String>())
        assertTrue(holder.lastValue.isEmpty())
    }

    @Test
    fun applyBootstrapCache_alwaysCache_updatesHolder() {
        val holder = RotationBootstrapHolder(initial = 0)
        applyBootstrapCache(holder, 42)
        assertEquals(42, holder.lastValue)
    }

    @Test
    fun applyBootstrapCache_shouldCacheFalse_keepsOldValue() {
        val holder = RotationBootstrapHolder(initial = listOf("a"))
        applyBootstrapCache(holder, emptyList(), shouldCache = { it.isNotEmpty() })
        assertEquals(listOf("a"), holder.lastValue)
    }

    @Test
    fun applyBootstrapCache_shouldCacheTrue_updatesHolder() {
        val holder = RotationBootstrapHolder(initial = emptyList<String>())
        applyBootstrapCache(holder, listOf("x", "y"), shouldCache = { it.isNotEmpty() })
        assertEquals(listOf("x", "y"), holder.lastValue)
    }

    @Test
    fun holder_survivesFakeRemount() {
        val holder = RotationBootstrapHolder(initial = emptyMap<String, Int>())
        applyBootstrapCache(holder, mapOf("a" to 1), shouldCache = { it.isNotEmpty() })
        // 模拟 remount：新 holder 实例不会拿到旧值（进程级单例才跨 remount）
        // 这里验证 holder 自身的 lastValue 在无新发射时保持
        assertEquals(mapOf("a" to 1), holder.lastValue)
    }

    @Test
    fun applyBootstrapCache_emptyMap_doesNotOverwrite() {
        val holder = RotationBootstrapHolder(initial = mapOf("a" to 1))
        applyBootstrapCache(holder, emptyMap(), shouldCache = { it.isNotEmpty() })
        assertEquals(mapOf("a" to 1), holder.lastValue)
    }
}
