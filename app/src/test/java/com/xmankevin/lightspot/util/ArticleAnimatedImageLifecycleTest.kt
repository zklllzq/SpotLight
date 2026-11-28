package com.xmankevin.lightspot.util

import android.graphics.drawable.Animatable
import android.graphics.drawable.ColorDrawable
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.util.article.isCoilAnimatableDrawable
import com.xmankevin.lightspot.util.article.setCoilAnimatablePlaying
class ArticleAnimatedImageLifecycleTest {

    private class FakeAnimatableDrawable : ColorDrawable(), Animatable {
        var running = false
        override fun start() { running = true }
        override fun stop() { running = false }
        override fun isRunning(): Boolean = running
    }

    @Test
    fun isCoilAnimatableDrawable_detectsAnimatable() {
        assertTrue(isCoilAnimatableDrawable(FakeAnimatableDrawable()))
        assertFalse(isCoilAnimatableDrawable(ColorDrawable()))
        assertFalse(isCoilAnimatableDrawable(null))
    }

    @Test
    fun setCoilAnimatablePlaying_startsAndStops() {
        val drawable = FakeAnimatableDrawable()
        setCoilAnimatablePlaying(drawable, true)
        assertTrue(drawable.running)
        setCoilAnimatablePlaying(drawable, false)
        assertFalse(drawable.running)
    }
}
