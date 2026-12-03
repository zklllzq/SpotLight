package com.xmankevin.lightspot.util.video

import android.content.Context
import android.widget.Toast
import com.xmankevin.lightspot.ui.unified.showDisplayToast
import android.util.Log
import com.xmankevin.lightspot.service.PodcastPlaybackGraph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicReference
import com.xmankevin.lightspot.util.coroutines.runCatchingCancellable

/**
 * 保证**应用内同一时刻最多一个活跃视频播放器**（ExoPlayer 或 WebView 视频）。
 *
 * 典型调用流：
 *   1. 视频块进入 Preparing：`acquire(blockId) { releaseMyPlayer() }`
 *   2. 若有其它块持有 token，先回调它的 release lambda → 当前块成为新 owner
 *   3. 进入 acquire 的同时触发 [pausePodcastIfPlayingWithFade]（300ms 淡出再 pause 播客）
 *   4. 视频块结束播放或离开可见区：`release(blockId, positionMs)`
 *   5. 下次同 blockId 进入时 `savedPositionMs(blockId)` 可取回断点位置（续播）
 *
 * 线程安全：
 * - [currentOwner] 用 [AtomicReference] 单写单读；
 * - [positionMap] 用 [ConcurrentHashMap]；
 * - acquire/release 不强制在主线程。
 *
 * 与 PodcastPlaybackService 的互斥（**2026-04-17 checkpoint 验证同进程 + 已有 fadeVolumeTo**）：
 * - 不走 AudioFocus（对 WebView 声源失效，详见 plan §10-D.9）
 * - 直接 `podcastPlaybackController.fadeVolumeTo(0f, 300) → pause() → fadeVolumeTo(1f, 0)`
 * - "关视频不自动恢复播客"落到用户可控（不做 GAIN_TRANSIENT 恢复）
 */
object ActiveVideoPlayerCoordinator {

    private const val TAG = "ActiveVideoPlayer"

    /** 当前活跃 owner 记录。`release` 回调为拿走 token 时需要调用的释放函数。 */
    private data class Owner(val blockId: String, val release: () -> Unit)

    private val currentOwner = AtomicReference<Owner?>(null)

    /** blockId → 最近一次 release 时的播放位置（毫秒）。用于双向续播（Inline ↔ Fullscreen）。 */
    private val positionMap = ConcurrentHashMap<String, Long>()

    internal fun resolveScopeDispatcher(
        mainDispatcherProvider: () -> CoroutineDispatcher = { Dispatchers.Main.immediate },
    ): CoroutineDispatcher = runCatching { mainDispatcherProvider() }.getOrDefault(Dispatchers.Default)

    private val scopeDispatcher = resolveScopeDispatcher()
    private val scope = CoroutineScope(SupervisorJob() + scopeDispatcher)

    /**
     * 请求成为活跃播放器。
     *
     * @param blockId 本块唯一标识（由 ArticleContentParser 产出的稳定 blockId）
     * @param releaseSelf 当其它块要 acquire 时，用来释放**自己**的播放器资源（pause+release ExoPlayer/WebView）。
     *                    **不应**在这个回调里做 UI 切换动画，只做资源释放。
     */
    fun acquire(blockId: String, releaseSelf: () -> Unit): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("ActiveVideoPlayerCoordinator.acquire") {
        val newOwner = Owner(blockId, releaseSelf)
        while (true) {
            val prev = currentOwner.get()
            if (prev?.blockId == blockId) {
                // 同 block 重入（例如从 Buffering → Playing），更新回调
                if (currentOwner.compareAndSet(prev, newOwner)) return
                continue
            }
            if (currentOwner.compareAndSet(prev, newOwner)) {
                prev?.release?.invoke()
                return
            }
        }
    }

    /** 只记进度，不清 owner。全屏前和周期回写用这条。 */
    fun notePosition(blockId: String, positionMs: Long) {
        positionMap[blockId] = positionMs.coerceAtLeast(0L)
    }

    /**
     * 主动释放 token（播放结束 / 离开可见区等）。
     * @param positionMs 保存播放位置，供下次续播；传 0 等同清零
     */
    fun release(blockId: String, positionMs: Long): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("ActiveVideoPlayerCoordinator.release") {
        positionMap[blockId] = positionMs.coerceAtLeast(0L)
        // 只有在当前 owner 是自己时才清 owner（避免误清别人的）
        val prev = currentOwner.get()
        if (prev?.blockId == blockId) {
            currentOwner.compareAndSet(prev, null)
        }
    }

    /** 查询某 block 上次保存的播放位置（不存在返回 0）。 */
    fun savedPositionMs(blockId: String): Long = positionMap[blockId] ?: 0L

    /** 是否为当前活跃 owner。 */
    fun isOwnerOf(blockId: String): Boolean = currentOwner.get()?.blockId == blockId

    /** 清空所有：适用于退出 ArticleScreen / 彻底关闭视频模块。positionMap 保留（续播跨页）。 */
    fun forceReleaseCurrent() {
        val prev = currentOwner.getAndSet(null)
        prev?.release?.invoke()
    }

    /** 清空续播位置（例如用户手动清缓存时）。 */
    fun clearAllPositions() {
        positionMap.clear()
    }

    /**
     * App 退后台时暂停内嵌视频（ExoPlayer/WebView），不触碰播客 [PodcastPlaybackService]。
     */
    fun pauseEmbeddedVideoOnAppBackground(): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("ActiveVideoPlayerCoordinator.pauseEmbeddedVideoOnAppBackground") {
        val ownerId = currentOwner.get()?.blockId
        Log.i(TAG, "pauseEmbeddedVideoOnAppBackground: owner=$ownerId")
        forceReleaseCurrent()
    }

    // ---- Podcast 互斥 ----

    /**
     * 若播客正在播放：300ms 淡出 → pause → 音量恢复 1f（为用户下次手动 resume 准备）
     * 并在主线程弹 Toast 提示。若播客未在播放则什么都不做。
     *
     * 线程：可在任意线程调用，内部切 Main.immediate。
     */
    fun pausePodcastIfPlayingWithFade(context: Context): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("ActiveVideoPlayerCoordinator.pausePodcastIfPlayingWithFade") {
        val controller = PodcastPlaybackGraph.runtime?.podcastPlaybackController ?: return
        val isPlaying = controller.playbackState.value.isPlaying
        if (!isPlaying) return
        val appCtx = context.applicationContext
        scope.launch {
            runCatchingCancellable {
                controller.fadeVolumeTo(0f, 300)
                controller.pause()
                controller.fadeVolumeTo(1f, 0)
            }
            runCatching {
                showDisplayToast(appCtx, "已暂停播客，关闭视频后可手动恢复", Toast.LENGTH_SHORT)
            }
        }
    }
}
