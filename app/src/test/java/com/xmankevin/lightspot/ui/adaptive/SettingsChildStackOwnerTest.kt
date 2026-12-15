package com.xmankevin.lightspot.ui.adaptive

import com.xmankevin.lightspot.ui.resolveSettingsChildStackOwner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 横屏设置右栏：子栏归属子页，换子页时随归属页离场，回来显示子页本身。 */
class SettingsChildStackOwnerTest {

    private val openStack = ChildPaneStackState(listOf(ChildPaneRoute.InferenceTaskDetail("t1")))
    private val emptyStack = ChildPaneStackState(listOf(ChildPaneRoute.None))

    @Test
    fun owner_staysWithOpeningPage_whileStackOpen() {
        assertEquals("a", resolveSettingsChildStackOwner(latched = null, target = "a", overlayOpen = true))
        assertEquals("a", resolveSettingsChildStackOwner(latched = "a", target = "b", overlayOpen = true))
    }

    @Test
    fun owner_releasedOnceStackCleared() {
        assertNull(resolveSettingsChildStackOwner(latched = "a", target = "b", overlayOpen = false))
        assertEquals("a", resolveSettingsChildStackOwner(latched = "a", target = "a", overlayOpen = false))
        assertNull(resolveSettingsChildStackOwner(latched = null, target = "a", overlayOpen = false))
    }

    @Test
    fun landscapeSwitchToOtherPage_defersClearToOwnerPage() {
        assertTrue(shouldDeferSettingsStackClearToOwnerPage(true, "inference_tasks", "llm_settings", openStack))
        assertTrue(shouldDeferSettingsStackClearToOwnerPage(true, "inference_tasks", null, openStack))
    }

    @Test
    fun samePageOrPortraitOrEmptyStack_clearsImmediately() {
        assertFalse(shouldDeferSettingsStackClearToOwnerPage(true, "inference_tasks", "ai_search_result", openStack))
        assertFalse(shouldDeferSettingsStackClearToOwnerPage(false, "inference_tasks", "llm_settings", openStack))
        assertFalse(shouldDeferSettingsStackClearToOwnerPage(true, "inference_tasks", "llm_settings", emptyStack))
    }

    @Test
    fun aiSearchResult_sharesInferencePage() {
        assertEquals("inference_tasks", settingsL2PageKey("ai_search_result"))
        assertEquals("llm_settings", settingsL2PageKey("llm_settings"))
        assertNull(settingsL2PageKey(null))
    }
}
