package com.xmankevin.lightspot.data.llm.aisearch

import org.junit.Assert.assertEquals
import org.junit.Test

class AiSearchLoadPolicyTest {

    @Test
    fun interactive_user_load_never_defers() {
        assertEquals(
            false,
            shouldDeferEmbeddingLoad(
                interactiveUserSearch = true,
                quietGateDefer = true,
                uiPerformanceProtected = true,
                foregroundOnDeviceBusy = true,
            ),
        )
    }

    @Test
    fun warmup_still_defers_on_quiet_or_protected_or_busy() {
        assertEquals(
            true,
            shouldDeferEmbeddingLoad(false, quietGateDefer = true, uiPerformanceProtected = false, foregroundOnDeviceBusy = false),
        )
        assertEquals(
            true,
            shouldDeferEmbeddingLoad(false, quietGateDefer = false, uiPerformanceProtected = true, foregroundOnDeviceBusy = false),
        )
        assertEquals(
            true,
            shouldDeferEmbeddingLoad(false, quietGateDefer = false, uiPerformanceProtected = false, foregroundOnDeviceBusy = true),
        )
        assertEquals(
            false,
            shouldDeferEmbeddingLoad(false, quietGateDefer = false, uiPerformanceProtected = false, foregroundOnDeviceBusy = false),
        )
    }
}
