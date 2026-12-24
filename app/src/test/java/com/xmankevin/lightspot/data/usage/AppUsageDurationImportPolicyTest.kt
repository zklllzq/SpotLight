package com.xmankevin.lightspot.data.usage

import org.junit.Assert.assertEquals
import org.junit.Test

class AppUsageDurationImportPolicyTest {

    @Test
    fun importWithDuration_stacksOntoLocal() {
        assertEquals(15_000L, mergeImportedUsageDuration(localMs = 10_000L, importedMs = 5_000L))
    }

    @Test
    fun importWithoutDuration_keepsLocal() {
        assertEquals(10_000L, mergeImportedUsageDuration(localMs = 10_000L, importedMs = null))
    }

    @Test
    fun exportIncludesDurationField() {
        assertEquals(8_000L, usageDurationForExport(8_000L))
    }
}
