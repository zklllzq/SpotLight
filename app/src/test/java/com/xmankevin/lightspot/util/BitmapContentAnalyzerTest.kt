package com.xmankevin.lightspot.util

import android.graphics.Bitmap
import android.graphics.Color
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

import com.xmankevin.lightspot.util.image.BitmapContentAnalyzer
@RunWith(RobolectricTestRunner::class)
class BitmapContentAnalyzerTest {

    @Test
    fun isEffectivelyBlank_trueForTransparentBitmap() {
        val bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        assertTrue(BitmapContentAnalyzer.isEffectivelyBlank(bmp))
        bmp.recycle()
    }

    @Test
    fun isEffectivelyBlank_trueForAllWhiteBitmap() {
        val bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.WHITE)
        assertTrue(BitmapContentAnalyzer.isEffectivelyBlank(bmp))
        bmp.recycle()
    }

    @Test
    fun isEffectivelyBlank_falseWhenContentPixelPresent() {
        val bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.WHITE)
        bmp.setPixel(32, 32, Color.BLUE)
        assertFalse(BitmapContentAnalyzer.isEffectivelyBlank(bmp))
        bmp.recycle()
    }

    @Test
    fun isLikelyCheckerboardPlaceholder_trueForGrayWhiteGrid() {
        val bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        for (y in 0 until 64) {
            for (x in 0 until 64) {
                val light = ((x / 8) + (y / 8)) % 2 == 0
                bmp.setPixel(x, y, if (light) Color.WHITE else Color.rgb(204, 204, 204))
            }
        }
        assertTrue(BitmapContentAnalyzer.isLikelyCheckerboardPlaceholder(bmp))
        bmp.recycle()
    }

    @Test
    fun isLikelyCheckerboardPlaceholder_falseForPhotoLikeColors() {
        val bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.rgb(20, 80, 140))
        bmp.setPixel(10, 10, Color.rgb(240, 180, 40))
        assertFalse(BitmapContentAnalyzer.isLikelyCheckerboardPlaceholder(bmp))
        bmp.recycle()
    }
}
