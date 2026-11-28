package com.xmankevin.lightspot.data.prefs

import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer

import com.xmankevin.lightspot.data.json.LightSpotJsonEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * B2 迁移解析（[parseLegacySideCaches]）的关键安全契约：
 * - 解析失败必须**抛出**，绝不能吞异常返回空映射（否则调用方会清键 → 永久丢译文）。
 * - 正常解析仅保留被引用 link；空串视为空映射。
 */
class ParseLegacySideCachesTest {

    private val json = LightSpotJsonEngine.shared

    @Test
    fun `valid json keeps only referenced links`() {
        val transJson = json.encodeToString(
            MapSerializer(String.serializer(), TranslationCacheEntry.serializer()),
            mapOf(
                "a" to TranslationCacheEntry("TA", "BA", 1L),
                "b" to TranslationCacheEntry("TB", "BB", 2L),
                "c" to TranslationCacheEntry("TC", "BC", 3L),
            )
        )

        val parsed = parseLegacySideCaches(transJson, referencedLinks = setOf("a", "c"), json = json)

        assertEquals(setOf("a", "c"), parsed.translations.keys)
        assertEquals("TC", parsed.translations["c"]?.translatedTitle)
    }

    @Test
    fun `blank json yields empty map (safe to clear key)`() {
        val parsed = parseLegacySideCaches("", referencedLinks = setOf("a"), json = json)
        assertTrue(parsed.translations.isEmpty())
    }

    @Test
    fun `malformed translation json throws, never returns empty silently`() {
        try {
            parseLegacySideCaches(
                transJson = "{not valid json",
                referencedLinks = setOf("a"),
                json = json,
            )
            fail("malformed translation json should throw, not silently return empty")
        } catch (_: Exception) {
        }
    }
}
