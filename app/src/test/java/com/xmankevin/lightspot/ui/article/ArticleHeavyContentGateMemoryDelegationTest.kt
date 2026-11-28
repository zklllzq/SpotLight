package com.xmankevin.lightspot.ui.article

import com.xmankevin.lightspot.ui.adaptive.RotationPageStatePreserver
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * [ArticleHeavyContentGateMemory] 委托 [RotationPageStatePreserver] 后的单槽语义等价回归（A1）。
 */
class ArticleHeavyContentGateMemoryDelegationTest {

    @Before
    fun reset() {
        ArticleHeavyContentGateMemory.reset()
        RotationPageStatePreserver.resetAll()
    }

    @Test
    fun markPresented_thenIsPresented_sameKey_true() {
        ArticleHeavyContentGateMemory.markPresented("link-a")
        assertTrue(ArticleHeavyContentGateMemory.isPresented("link-a"))
    }

    @Test
    fun markPresented_switchesSlot_oldKeyNoLongerPresented() {
        ArticleHeavyContentGateMemory.markPresented("link-a")
        ArticleHeavyContentGateMemory.markPresented("link-b")
        assertFalse(ArticleHeavyContentGateMemory.isPresented("link-a"))
        assertTrue(ArticleHeavyContentGateMemory.isPresented("link-b"))
    }

    @Test
    fun reset_null_clearsAll() {
        ArticleHeavyContentGateMemory.markPresented("link-a")
        ArticleHeavyContentGateMemory.reset(null)
        assertFalse(ArticleHeavyContentGateMemory.isPresented("link-a"))
    }

    @Test
    fun reset_matchingKey_clears() {
        ArticleHeavyContentGateMemory.markPresented("link-a")
        ArticleHeavyContentGateMemory.reset("link-a")
        assertFalse(ArticleHeavyContentGateMemory.isPresented("link-a"))
    }

    @Test
    fun reset_nonMatchingKey_keepsCurrent() {
        ArticleHeavyContentGateMemory.markPresented("link-a")
        ArticleHeavyContentGateMemory.reset("link-b")
        assertTrue(ArticleHeavyContentGateMemory.isPresented("link-a"))
    }

    @Test
    fun nullOrBlankKey_neverPresented() {
        ArticleHeavyContentGateMemory.markPresented(null)
        ArticleHeavyContentGateMemory.markPresented("")
        assertFalse(ArticleHeavyContentGateMemory.isPresented(null))
        assertFalse(ArticleHeavyContentGateMemory.isPresented(""))
        assertFalse(ArticleHeavyContentGateMemory.isPresented("  "))
    }

    @Test
    fun delegation_backedByPreserver() {
        ArticleHeavyContentGateMemory.markPresented("link-a")
        assertTrue(RotationPageStatePreserver.stateFor("link-a").presented)
        ArticleHeavyContentGateMemory.reset("link-a")
        assertFalse(RotationPageStatePreserver.stateFor("link-a").presented)
    }
}
