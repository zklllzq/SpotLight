package com.xmankevin.lightspot.ui.unified.hdr

/**
 * 返回时更亮的光晕乘这一个数。画帧里读，不写快照。平时为 1。
 * 只有正在收回淡出的那一页写入，也只有它能复位：别的页重组不得把淡出中的值打回 1。
 */
internal object ReturnContentFadeStore {
    @Volatile private var owner: Any? = null
    @Volatile var alpha: Float = 1f
        private set

    fun publish(owner: Any, alpha: Float) {
        this.owner = owner
        this.alpha = alpha
    }

    fun release(owner: Any) {
        if (this.owner !== owner) return
        this.owner = null
        alpha = 1f
    }
}
