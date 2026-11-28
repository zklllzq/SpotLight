package com.xmankevin.lightspot.ui

import android.app.Activity
import android.app.Application
import android.view.LayoutInflater
import androidx.media3.ui.PlayerView
import com.xmankevin.lightspot.R
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 批次 D 门禁：HDR/Texture PlayerView 布局在当前 media3 下必须能 inflate。
 * 禁止用 connectedAndroidTest 代替。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class Media3HdrPlayerViewInflateTest {

    @Test
    fun surfaceViewLayoutInflatesAsPlayerView() {
        val activity = Robolectric.buildActivity(Activity::class.java).create().get()
        val view = LayoutInflater.from(activity).inflate(R.layout.exo_player_surface_view, null, false)
        assertNotNull(view)
        assertTrue(view is PlayerView)
    }

    @Test
    fun textureViewLayoutInflatesAsPlayerView() {
        val activity = Robolectric.buildActivity(Activity::class.java).create().get()
        val view = LayoutInflater.from(activity).inflate(R.layout.exo_player_texture, null, false)
        assertNotNull(view)
        assertTrue(view is PlayerView)
    }
}
