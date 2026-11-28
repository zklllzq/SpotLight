package com.xmankevin.lightspot.data.llm

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.llm.favoritesummary.areModelPathsEquivalent
class ModelPathEquivalenceTest {

    @Test
    fun `同一路径应判定等价`() {
        assertTrue(areModelPathsEquivalent("/a/b/c.mnn", "/a/b/c.mnn"))
    }

    @Test
    fun `大小写不同但非同一路径不应误判`() {
        assertFalse(areModelPathsEquivalent("/a/b/main_lite", "/a/b/MAIN_LITE"))
    }
}
