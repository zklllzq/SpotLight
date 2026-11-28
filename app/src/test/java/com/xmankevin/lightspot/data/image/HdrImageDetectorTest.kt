package com.xmankevin.lightspot.data.image

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HdrImageDetectorTest {

    @Test
    fun hasGainmap_nullBitmap_returnsFalse() {
        assertFalse(HdrImageDetector.hasGainmap(null))
    }

    @Test
    fun isLikelyHdrByExtension_hdrExtensions_returnTrue() {
        assertTrue(HdrImageDetector.isLikelyHdrByExtension("http://a/b.heic"))
        assertTrue(HdrImageDetector.isLikelyHdrByExtension("http://a/b.avif"))
        assertTrue(HdrImageDetector.isLikelyHdrByExtension("http://a/b.jpeg_r"))
    }

    @Test
    fun isLikelyHdrByExtension_sdrExtensions_returnFalse() {
        assertFalse(HdrImageDetector.isLikelyHdrByExtension("http://a/b.jpg"))
        assertFalse(HdrImageDetector.isLikelyHdrByExtension("http://a/b.png"))
        assertFalse(HdrImageDetector.isLikelyHdrByExtension(null))
        assertFalse(HdrImageDetector.isLikelyHdrByExtension(""))
    }

    @Test
    fun isLikelyHdrByExtension_queryAndFragment_stripped() {
        assertTrue(HdrImageDetector.isLikelyHdrByExtension("http://a/b.heic?w=100"))
        assertTrue(HdrImageDetector.isLikelyHdrByExtension("http://a/b.avif#frag"))
    }
}
