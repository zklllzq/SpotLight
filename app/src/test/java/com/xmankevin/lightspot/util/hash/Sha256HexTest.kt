package com.xmankevin.lightspot.util.hash

import org.junit.Assert.assertEquals
import org.junit.Test
import java.security.MessageDigest

class Sha256HexTest {

    @Test
    fun knownVector() {
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", sha256Hex("abc"))
    }

    @Test
    fun matchesLegacyPerByteFormat() {
        val samples = listOf("", "https://example.com/a?b=1", "iPhone 15 发布", "emoji 😀 与 \u0000 控制符", "x".repeat(10_000))
        for (s in samples) {
            val legacy = MessageDigest.getInstance("SHA-256")
                .digest(s.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
            assertEquals(legacy, sha256Hex(s))
        }
        val bytes = ByteArray(256) { it.toByte() }
        assertEquals(bytes.joinToString("") { "%02x".format(it) }, bytes.toLowerHex())
        val legacyBytes = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        assertEquals(legacyBytes, sha256Hex(bytes))
    }

    @Test
    fun prefixTakeMatchesLegacyTruncatedDigest() {
        val s = "https://example.com/feed.xml"
        val digest = MessageDigest.getInstance("SHA-256").digest(s.toByteArray(Charsets.UTF_8))
        assertEquals(digest.take(8).joinToString("") { "%02x".format(it) }, sha256Hex(s).take(16))
    }
}
