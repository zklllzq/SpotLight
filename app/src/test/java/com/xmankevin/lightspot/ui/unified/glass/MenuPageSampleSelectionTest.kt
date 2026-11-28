package com.xmankevin.lightspot.ui.unified.glass

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MenuPageSampleSelectionTest {

    @Test
    fun idlePreMount_doesNotStealThePageThatHasTheList() {
        assertFalse(shouldPublishForegroundPageBackdrop(recordsSource = true, coversPage = false))
        assertEquals(
            "feed",
            selectMenuPageBackdrop(
                foreground = "article-premout",
                foregroundCoversPage = false,
                localPage = "feed",
                shellPage = "scaffold",
            ),
        )
    }

    @Test
    fun coveringArticle_keepsTheForegroundPage() {
        assertTrue(shouldPublishForegroundPageBackdrop(recordsSource = true, coversPage = true))
        assertEquals(
            "article",
            selectMenuPageBackdrop(
                foreground = "article",
                foregroundCoversPage = true,
                localPage = "feed",
                shellPage = "scaffold",
            ),
        )
    }
}
