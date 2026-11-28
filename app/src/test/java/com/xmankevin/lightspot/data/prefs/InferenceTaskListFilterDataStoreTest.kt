package com.xmankevin.lightspot.data.prefs

import com.xmankevin.lightspot.data.prefs.InferenceTaskListStatusFilter
import org.junit.Assert.assertEquals
import org.junit.Test

class InferenceTaskListFilterDataStoreTest {

    @Test
    fun parseStatusFilter_blankOrUnknown_defaultsToAll() {
        assertEquals(InferenceTaskListStatusFilter.ALL, InferenceTaskListFilterDataStore.parseStatusFilter(null))
        assertEquals(InferenceTaskListStatusFilter.ALL, InferenceTaskListFilterDataStore.parseStatusFilter(""))
        assertEquals(InferenceTaskListStatusFilter.ALL, InferenceTaskListFilterDataStore.parseStatusFilter("UNKNOWN"))
    }

    @Test
    fun parseStatusFilter_validEnum_roundTrips() {
        InferenceTaskListStatusFilter.entries.forEach { status ->
            assertEquals(status, InferenceTaskListFilterDataStore.parseStatusFilter(status.name))
        }
    }
}
