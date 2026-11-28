package com.xmankevin.lightspot.ui.screens.home

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeSearchImeInsetPolicyTest {

    @Test
    fun followIme_onlyWhenSearchFieldFocused() {
        assertTrue(HomeSearchImeInsetPolicy.shouldFollowImeBottomInset(searchFieldFocused = true))
        assertFalse(HomeSearchImeInsetPolicy.shouldFollowImeBottomInset(searchFieldFocused = false))
    }

    @Test
    fun chromeBottom_doesNotDropWhileImeFollowing() {
        val frozen = 120.dp
        assertEquals(
            frozen,
            HomeSearchImeInsetPolicy.chromeBottomWhileIme(
                following = true,
                current = 72.dp,
                frozen = frozen,
            ),
        )
        assertEquals(
            130.dp,
            HomeSearchImeInsetPolicy.chromeBottomWhileIme(
                following = true,
                current = 130.dp,
                frozen = frozen,
            ),
        )
        assertEquals(
            72.dp,
            HomeSearchImeInsetPolicy.chromeBottomWhileIme(
                following = false,
                current = 72.dp,
                frozen = frozen,
            ),
        )
    }
}
