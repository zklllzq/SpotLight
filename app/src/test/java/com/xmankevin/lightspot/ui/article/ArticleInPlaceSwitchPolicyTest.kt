package com.xmankevin.lightspot.ui.article

import com.xmankevin.lightspot.data.article.shouldTreatAsInPlaceSwitch
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleInPlaceSwitchPolicyTest {

    @Test
    fun listEnter_noPreviousArticle_isFalse() {
        assertFalse(
            shouldTreatAsInPlaceSwitch(
                prevSelectedLink = null,
                isClosing = false,
                newLink = "https://example.com/a",
            ),
        )
    }

    @Test
    fun inPlaceSwitch_differentLinkWhileDetailOpen_isTrue() {
        assertTrue(
            shouldTreatAsInPlaceSwitch(
                prevSelectedLink = "https://example.com/a",
                isClosing = false,
                newLink = "https://example.com/b",
            ),
        )
    }

    @Test
    fun reopenAfterClose_closingOrSameSessionFromList_isFalse() {
        assertFalse(
            shouldTreatAsInPlaceSwitch(
                prevSelectedLink = "https://example.com/a",
                isClosing = true,
                newLink = "https://example.com/b",
            ),
        )
    }

    @Test
    fun sameLinkWhileDetailOpen_isFalse() {
        assertFalse(
            shouldTreatAsInPlaceSwitch(
                prevSelectedLink = "https://example.com/a",
                isClosing = false,
                newLink = "https://example.com/a",
            ),
        )
    }
}
