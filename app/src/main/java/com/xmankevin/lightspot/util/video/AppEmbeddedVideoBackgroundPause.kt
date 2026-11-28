package com.xmankevin.lightspot.util.video

import android.app.Application
import androidx.annotation.VisibleForTesting
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ProcessLifecycleOwner

/**
 * 内嵌视频后台暂停的**唯一策略入口**（v14801 · Android 17）。
 *
 * - [install]：在 [Application.onCreate] 注册 ProcessLifecycle `ON_STOP`。
 * - [onUserLeaveHostActivity]：宿主 Activity（[com.xmankevin.lightspot.MainActivity]）在
 *   `onUserLeaveHint` 时调用，早于 Compose onDispose，确保 coordinator 仍能拿到 owner。
 *
 * 同一次退后台可能先后触发 user-leave 与 process-stop；[requestPauseIfNeeded] 去重，只 pause 一次。
 */
object AppEmbeddedVideoBackgroundPause {

  @Volatile
  private var pauseArmedForBackground = false

  fun install(@Suppress("UNUSED_PARAMETER") application: Application) {
    ProcessLifecycleOwner.get().lifecycle.addObserver(
      LifecycleEventObserver { _, event ->
        when (event) {
          Lifecycle.Event.ON_START -> pauseArmedForBackground = false
          Lifecycle.Event.ON_STOP -> requestPauseIfNeeded()
          else -> Unit
        }
      },
    )
  }

  /** 主界面用户按 HOME / 切最近任务时调用（须在 Activity 层转发，Application 无等价回调）。 */
  fun onUserLeaveHostActivity() {
    requestPauseIfNeeded()
  }

  private fun requestPauseIfNeeded() {
    if (pauseArmedForBackground) return
    pauseArmedForBackground = true
    ActiveVideoPlayerCoordinator.pauseEmbeddedVideoOnAppBackground()
  }

  @VisibleForTesting
  internal fun resetForTest() {
    pauseArmedForBackground = false
    ActiveVideoPlayerCoordinator.forceReleaseCurrent()
  }
}
