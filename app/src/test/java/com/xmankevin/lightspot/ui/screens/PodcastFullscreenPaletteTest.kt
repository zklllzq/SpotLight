package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.data.prefs.PodcastEntry
import com.xmankevin.lightspot.data.prefs.PodcastStatus
import com.xmankevin.lightspot.data.prefs.PodcastStyle
import com.xmankevin.lightspot.data.prefs.PodcastType
import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PodcastFullscreenPaletteTest {
    @Test
    fun sameEpisodeKeepsTheSamePalette() {
        val entry = sample(PodcastType.TOPIC, id = "topic-1", cover = null)
        assertEquals(podcastPaletteFor(entry).colors, podcastPaletteFor(entry).colors)
    }

    @Test
    fun articleWithoutCoverUsesTheDailySet() {
        val noCover = sample(PodcastType.ARTICLE, id = "a", cover = null)
        val daily = sample(PodcastType.DAILY, id = "a", cover = null)
        assertEquals(podcastPaletteFor(noCover).colors, podcastPaletteFor(daily).colors)
    }

    @Test
    fun coverPixelsChangeThePaletteAndStayStable() {
        val red = solid(0xFFFF0000.toInt(), 9, 3)
        val blue = solid(0xFF0000FF.toInt(), 9, 3)
        val fromRed = paletteFromCoverPixels(red, 9, 3)
        assertNotNull(fromRed)
        assertEquals(4, fromRed!!.colors.size)
        assertEquals(fromRed.colors, paletteFromCoverPixels(red, 9, 3)!!.colors)
        assertNotEquals(fromRed.colors, paletteFromCoverPixels(blue, 9, 3)!!.colors)
        assertTrue(fromRed.colors.map { it.value }.distinct().size >= 3)
        assertNull(paletteFromCoverPixels(IntArray(0), 0, 0))
    }

    @Test
    fun threeBandsKeepTheirOwnColors() {
        val width = 9
        val height = 2
        val pixels = IntArray(width * height) { index ->
            when (index % width) {
                in 0..2 -> 0xFFFF0000.toInt()
                in 3..5 -> 0xFF00FF00.toInt()
                else -> 0xFF0000FF.toInt()
            }
        }
        val palette = paletteFromCoverPixels(pixels, width, height)
        assertNotNull(palette)
        assertEquals(4, palette!!.colors.size)
        assertTrue(palette.colors.map { dominantChannel(it) }.toSet().size >= 3)
    }

    private fun dominantChannel(color: Color): String = when {
        color.red >= color.green && color.red >= color.blue -> "r"
        color.green >= color.red && color.green >= color.blue -> "g"
        else -> "b"
    }

    private fun solid(color: Int, width: Int, height: Int) = IntArray(width * height) { color }

    private fun sample(type: PodcastType, id: String, cover: String?) = PodcastEntry(
        id = id,
        type = type,
        style = PodcastStyle.SINGLE_NARRATE,
        title = "t",
        articleImageUrl = cover,
        status = PodcastStatus.SUCCESS,
        createdAt = 1L,
    )
}
