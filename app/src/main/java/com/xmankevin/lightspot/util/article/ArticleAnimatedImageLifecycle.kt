package com.xmankevin.lightspot.util.article
import android.graphics.drawable.Animatable
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.os.Build

/** Coil GIF / Animated WebP 等可动画 Drawable 的生命周期控制。 */
fun setCoilAnimatablePlaying(drawable: Drawable?, playing: Boolean) {
    if (drawable == null) return
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && drawable is AnimatedImageDrawable) {
        if (playing) drawable.start() else drawable.stop()
        return
    }
    if (drawable is Animatable) {
        if (playing) {
            if (!drawable.isRunning) drawable.start()
        } else {
            if (drawable.isRunning) drawable.stop()
        }
    }
}

fun isCoilAnimatableDrawable(drawable: Drawable?): Boolean {
    if (drawable == null) return false
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && drawable is AnimatedImageDrawable) return true
    return drawable is Animatable
}
