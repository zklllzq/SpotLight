package com.xmankevin.lightspot.data.image

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class HeifAuxGainmapParseTest {

    @Test
    fun iphone15_parsesAppleAuxGainmapItem() {
        val heic = locateIphone15()
        val bytes = heic.readBytes()
        assertTrue(HeifAuxGainmap.containsAppleHdrGainmap(bytes))
        val headroom = HeifAuxGainmap.parseAppleHeadroom(bytes)
        assertNotNull(headroom)
        assertEquals(6.905872f, headroom!!, 0.001f)
        val aux = HeifAuxGainmap.parseAuxItem(bytes)
        assertNotNull(aux)
        assertEquals(48, aux!!.itemId)
        assertEquals(337374, aux.payload.size)
        val ispe = aux.ispe
        assertNotNull(ispe)
        val width = u32(ispe!!, 12)
        val height = u32(ispe, 16)
        assertEquals(2856, width)
        assertEquals(2142, height)
        assertTrue(aux.hvcC.size > 8)
        val primary = HeifAuxGainmap.parsePrimaryDisplaySize(bytes)
        assertEquals(4284 to 5712, primary)
    }

    @Test
    fun sourceLock_byteArrayPlusMustNotRecurse() {
        val text = locateAuxSource().readCode()
        assertFalse(
            "禁止 operator ByteArray.plus（历史 copyOf()+other 无限递归栈溢出）",
            text.hasCode("operator fun ByteArray.plus") || text.hasCode("this.copyOf() + other"),
        )
        assertTrue(text.hasCode("System.arraycopy"))
        assertTrue(text.hasCode("fun concat("))
    }

    @Test
    fun iphone12mini_primaryDisplayIsPortraitAfterIrot() {
        val heic = locateIphone12()
        val primary = HeifAuxGainmap.parsePrimaryDisplaySize(heic.readBytes())
        assertEquals(3024 to 4032, primary)
    }

    private fun u32(bytes: ByteArray, off: Int): Int =
        ((bytes[off].toInt() and 0xff) shl 24) or
            ((bytes[off + 1].toInt() and 0xff) shl 16) or
            ((bytes[off + 2].toInt() and 0xff) shl 8) or
            (bytes[off + 3].toInt() and 0xff)

    private fun locateIphone15(): File {
        val candidates = listOf(
            SourceGuard.repoFile("app/src/debug/assets/livephoto-samples/apple_iphone15.heic"),
            SourceGuard.repoFile("app/src/debug/assets/livephoto-samples/apple_iphone15.heic"),
        )
        return candidates.first { it.isFile }
    }

    private fun locateIphone12(): File {
        val candidates = listOf(
            SourceGuard.repoFile("app/src/debug/assets/livephoto-samples/apple_iphone12mini_sdr.heic"),
            SourceGuard.repoFile("app/src/debug/assets/livephoto-samples/apple_iphone12mini_sdr.heic"),
        )
        return candidates.first { it.isFile }
    }

    private fun locateAuxSource(): File {
        val root = SourceGuard.repoFile("app/src/main/java").takeIf { it.isDirectory } ?: SourceGuard.repoFile("app/src/main/java")
        return root.walkTopDown().first {
            it.name.endsWith(".kt") && it.readCode().hasCode("object HeifAuxGainmap")
        }
    }
}
