package com.xmankevin.lightspot.data.prefs

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * 调试包：正文块级图片一律按加载失败处理，不读缓存、不联网，直接出「外部打开」（能在应用内播的视频出「播放」）。
 * 正文首帧就要读到，否则会先挂一帧加载，所以用同步读的偏好文件，不走 DataStore。
 */
internal object DebugArticleImageFailureStore {
    private const val PrefsName = "debug_article_media"
    private const val ForceFailureKey = "force_article_image_failure"

    @Volatile
    private var state: MutableStateFlow<Boolean>? = null

    fun state(context: Context): StateFlow<Boolean> = obtain(context)

    fun set(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(ForceFailureKey, enabled).apply()
        obtain(context).value = enabled
    }

    private fun obtain(context: Context): MutableStateFlow<Boolean> =
        state ?: synchronized(this) {
            state ?: MutableStateFlow(prefs(context).getBoolean(ForceFailureKey, false)).also { state = it }
        }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PrefsName, Context.MODE_PRIVATE)
}
