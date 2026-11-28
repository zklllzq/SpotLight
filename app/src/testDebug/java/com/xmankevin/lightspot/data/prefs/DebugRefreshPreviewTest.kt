package com.xmankevin.lightspot.data.prefs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DebugRefreshPreviewTest {
    @Test
    fun resumePreviewDoesNotRunRealRefresh() {
        assertTrue(debugResumePlaysAutoRehearsal(true, DebugRefreshPreview.TRIAGE_SUCCESS))
        assertEquals(false, debugResumePlaysAutoRehearsal(true, DebugRefreshPreview.OFF))
        assertEquals(false, debugResumePlaysAutoRehearsal(false, DebugRefreshPreview.TRIAGE_SUCCESS))
    }

    @Test
    fun legacySingleModeSplitsIntoPullAndAuto() {
        assertEquals(DebugRefreshPreview.REFRESH_SUCCESS, legacyPullPreview("MANUAL_AND_AUTO"))
        assertEquals(DebugRefreshPreview.REFRESH_SUCCESS, legacyAutoPreview("MANUAL_AND_AUTO"))
        assertEquals(DebugRefreshPreview.OFF, legacyAutoPreview("MANUAL"))
        assertEquals(DebugRefreshPreview.OFF, debugRefreshPreviewFromStored("UNKNOWN"))
    }
}
