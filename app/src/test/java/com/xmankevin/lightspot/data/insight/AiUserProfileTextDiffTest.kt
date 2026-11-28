package com.xmankevin.lightspot.data.insight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.insight.profile.AiUserProfileTextDiff
class AiUserProfileTextDiffTest {

    @Test
    fun diffOperations_allInsertWhenOldEmpty() {
        val segments = AiUserProfileTextDiff.diffOperations("", "新增内容")
        assertEquals(1, segments.size)
        assertEquals(AiUserProfileTextDiff.Op.Insert, segments[0].op)
        assertEquals("新增内容", segments[0].text)
    }

    @Test
    fun diffOperations_allDeleteWhenNewEmpty() {
        val segments = AiUserProfileTextDiff.diffOperations("删除内容", "")
        assertEquals(1, segments.size)
        assertEquals(AiUserProfileTextDiff.Op.Delete, segments[0].op)
        assertEquals("删除内容", segments[0].text)
    }

    @Test
    fun safeDiffOperations_fallsBackWhenTextTooLong() {
        val long = "a".repeat(AiUserProfileTextDiff.MAX_CHAR_DIFF_LENGTH + 1)
        val segments = AiUserProfileTextDiff.safeDiffOperations("old", long)
        assertEquals(1, segments.size)
        assertEquals(AiUserProfileTextDiff.Op.Equal, segments[0].op)
        assertEquals(long, segments[0].text)
    }

    @Test
    fun diffOperations_equalWhenSame() {
        val segments = AiUserProfileTextDiff.diffOperations("相同", "相同")
        assertEquals(1, segments.size)
        assertEquals(AiUserProfileTextDiff.Op.Equal, segments[0].op)
        assertEquals("相同", segments[0].text)
    }

    @Test
    fun diffOperations_mixedChange() {
        val segments = AiUserProfileTextDiff.diffOperations("abc", "axc")
        val joined = segments.joinToString("") { "${it.op}:${it.text}" }
        assertTrue(joined.contains("Equal:a"))
        assertTrue(joined.contains("Delete:b"))
        assertTrue(joined.contains("Insert:x"))
        assertTrue(joined.contains("Equal:c"))
    }
}
