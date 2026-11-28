package com.xmankevin.lightspot.ui.adaptive

import androidx.lifecycle.SavedStateHandle
import com.xmankevin.lightspot.ui.shell.AppShellPageStateStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * [RotationPageStatePreserver]：薄门面，per-pageKey 状态全部落 [AppShellPageStateStore]（SavedStateHandle）。
 */
class RotationPageStatePreserverTest {

    private lateinit var handle: SavedStateHandle

    @Before
    fun reset() {
        handle = SavedStateHandle()
        RotationPageStatePreserver.attach(AppShellPageStateStore(handle))
    }

    @Test
    fun stateFor_sameKey_readsSameBackingEntry() {
        RotationPageStatePreserver.stateFor("a").selectedFilter = "科技"
        assertEquals("科技", RotationPageStatePreserver.stateFor("a").selectedFilter)
        assertEquals("科技", handle.get<String>(AppShellPageStateStore.key("a", "filter")))
    }

    @Test
    fun stateFor_differentKeys_isolated() {
        RotationPageStatePreserver.stateFor("a").selectedFilter = "科技"
        RotationPageStatePreserver.stateFor("a").presented = true
        val b = RotationPageStatePreserver.stateFor("b")
        assertEquals(null, b.selectedFilter)
        assertFalse(b.presented)
    }

    @Test
    fun presented_survivesFakeRemount() {
        val key = "topic_classification"
        RotationPageStatePreserver.stateFor(key).presented = true
        // 模拟 remount：重新获取同一 key 的状态
        assertTrue(RotationPageStatePreserver.stateFor(key).presented)
    }

    @Test
    fun selectedFilterTags_survivesFakeRemount() {
        val key = "topic_classification"
        RotationPageStatePreserver.stateFor(key).selectedFilterTags = setOf("AI", "芯片")
        assertEquals(setOf("AI", "芯片"), RotationPageStatePreserver.stateFor(key).selectedFilterTags)
    }

    @Test
    fun clear_removesOnlyTargetKey() {
        RotationPageStatePreserver.stateFor("a").presented = true
        RotationPageStatePreserver.stateFor("b").presented = true
        RotationPageStatePreserver.clear("a")
        assertFalse(RotationPageStatePreserver.stateFor("a").presented)
        assertTrue(RotationPageStatePreserver.stateFor("b").presented)
    }

    @Test
    fun expanded_survivesFakeRemount() {
        val key = "exec_log:task1_123_log"
        RotationPageStatePreserver.stateFor(key).expanded = true
        assertTrue(RotationPageStatePreserver.stateFor(key).expanded)
    }

    @Test
    fun attach_switchesBackingStore_processDeathRestoreReadsSavedHandle() {
        RotationPageStatePreserver.stateFor("read_later").selectedFilter = "工作"
        RotationPageStatePreserver.stateFor("exec_log:t1").expanded = true
        // 模拟杀进程恢复：同一 SavedStateHandle 内容喂给新 store
        val restored = SavedStateHandle(handle.keys().associateWith { handle.get<Any>(it) })
        RotationPageStatePreserver.attach(AppShellPageStateStore(restored))
        assertEquals("工作", RotationPageStatePreserver.stateFor("read_later").selectedFilter)
        assertTrue(RotationPageStatePreserver.stateFor("exec_log:t1").expanded)
        // 未 attach 到 store 的键不会漂移到旧 handle
        RotationPageStatePreserver.stateFor("x").presented = true
        assertEquals(null, handle.get<Boolean>(AppShellPageStateStore.key("x", "presented")))
    }

    @Test
    fun resetAll_clearsOnlyShellPageKeys() {
        handle["shell_tab"] = 2
        RotationPageStatePreserver.stateFor("a").presented = true
        RotationPageStatePreserver.resetAll()
        assertFalse(RotationPageStatePreserver.stateFor("a").presented)
        assertEquals(2, handle.get<Int>("shell_tab"))
    }
}
