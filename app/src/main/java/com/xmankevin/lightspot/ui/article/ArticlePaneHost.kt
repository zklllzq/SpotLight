package com.xmankevin.lightspot.ui.article

import com.xmankevin.lightspot.data.article.TransitionGate

import androidx.compose.animation.core.Transition
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.snapshotFlow
import com.xmankevin.lightspot.ui.adaptive.RotationPageStatePreserver
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 进程级记忆：当前已完成「重正文」首次挂载并仍处于打开态的文章 link。
 *
 * 内部委托 [com.xmankevin.lightspot.ui.adaptive.RotationPageStatePreserver]；对外 API 与单槽语义不变。
 *
 * 用途：大屏横竖屏切换会触发 `useNavigationRail` 翻转，资讯详情落在互斥的 Compose 子树
 * （横屏右栏 vs 竖屏 overlay / 子栈），同一篇文章的 [androidx.compose.runtime.Composable] 实例
 * 会被 dispose 后在另一分支重建。重建后 [rememberArticleHeavyContentReady] 默认回到 `false`
 * 并重新走转场门控，表现为「正文回到 loading 占位再出现」=「重载」。
 *
 * 该对象在配置变化（旋转）时随进程存活，使重挂载能识别「此前已展示过正文」从而立即挂载、跳过门控；
 * 而 [com.xmankevin.lightspot.data.article.ArticleSessionCoordinator.openArticle] / `finalizeCloseArticle`
 * 会在真正的换篇/关闭时重置，保证首次进入仍按转场错峰挂载。
 *
 * **单槽语义**：同一时刻仅一篇文章处于「已展示」态；[markPresented] 切换到新 link 时，
 * 旧 link 的 presented 标记会被清空，与委托前的 `presentedKey: String?` 单值行为等价。
 */
object ArticleHeavyContentGateMemory {
    @Volatile
    private var activeContentKey: String? = null

    /** 正文重内容已实际挂载时记录当前 link；切换 link 时清旧槽。 */
    fun markPresented(contentKey: String?) {
        if (!contentKey.isNullOrBlank()) {
            activeContentKey?.let { RotationPageStatePreserver.stateFor(it).presented = false }
            RotationPageStatePreserver.stateFor(contentKey).presented = true
            activeContentKey = contentKey
        }
    }

    /** 该 link 是否此前已挂载过正文（且未经历换篇/关闭重置）。 */
    fun isPresented(contentKey: String?): Boolean =
        !contentKey.isNullOrBlank() &&
            activeContentKey == contentKey &&
            RotationPageStatePreserver.stateFor(contentKey).presented

    /**
     * 重置记忆：[contentKey] 为 null 时无条件清空（关闭文章）；否则仅当与记录一致时清空，
     * 避免误清当前正在展示的其它文章。换篇/重新打开时调用，确保首次进入重新走门控。
     */
    fun reset(contentKey: String? = null) {
        if (contentKey == null || activeContentKey == contentKey) {
            activeContentKey?.let { RotationPageStatePreserver.stateFor(it).presented = false }
            activeContentKey = null
        }
    }
}

/**
 * 统一控制资讯详情「重正文」挂载时机。
 *
 * 优先监听 [LocalArticlePaneTransition] / [paneTransition] 的 enter→idle；无转场上下文时回退固定 delay。
 *
 * 横竖屏切换重挂载（[ArticleHeavyContentGateMemory.isPresented] 命中）时立即挂载、跳过转场门控，
 * 避免旋转后正文回到 loading 占位形成「重载」观感。
 */
@Composable
fun rememberArticleHeavyContentReady(
    contentKey: String?,
    enabled: Boolean = true,
    fastPath: Boolean = false,
    isClosing: Boolean = false,
    paneTransition: Transition<*>? = LocalArticlePaneTransition.current,
): Boolean {
    val restorePresented = ArticleHeavyContentGateMemory.isPresented(contentKey)
    var ready by remember(contentKey) {
        mutableStateOf(restorePresented && enabled && !contentKey.isNullOrBlank())
    }
    LaunchedEffect(contentKey, enabled, fastPath, isClosing, paneTransition) {
        if (!enabled || contentKey.isNullOrBlank()) {
            ready = false
            return@LaunchedEffect
        }
        if (isClosing) {
            // 关闭中：若此前已挂载过正文，保持挂载，让重正文（含图片 / 视频 TextureView / 嵌入 WebView）
            // 随退场 slide+fade 作为同一子树整体滑出，避免在退场首帧被换成占位而提前拆除独立 View，
            // 产生「内容残影、与退场动画不同步」。未挂载过（进场中途关闭）则维持 false，无内容可残留。
            if (!ArticleHeavyContentGateMemory.isPresented(contentKey)) ready = false
            return@LaunchedEffect
        }
        if (ArticleHeavyContentGateMemory.isPresented(contentKey)) {
            // 旋转/配置变化导致的重挂载：正文此前已展示，立即挂载，跳过转场门控的 loading 占位。
            ready = true
            return@LaunchedEffect
        }
        ready = false
        // snapshot fastPath 仅缩短 idle 后尾部错峰，不再用更短 fallback 绕过真 idle（Phase D）。
        val tailMs = TransitionGate.tailStaggerMsAfterIdle(fastPath)
        val fallbackMs = TransitionGate.heavyContentDelayMs
        val transition = paneTransition
        if (transition != null) {
            awaitPaneEnterTransitionIdle(transition, fallbackMs)
            delay(tailMs)
            withFrameNanos { }
            withFrameNanos { }
        } else {
            delay(fallbackMs + tailMs)
            withFrameNanos { }
            withFrameNanos { }
        }
        if (!isClosing && enabled && !contentKey.isNullOrBlank()) {
            ready = true
        }
    }
    // 关闭中且此前已挂载：保持挂载至退场结束（finalizeCloseArticle 卸载），消除媒体（图片/视频/嵌入）退场残影。
    val keepMountedDuringClose =
        isClosing && ArticleHeavyContentGateMemory.isPresented(contentKey)
    return ready && enabled && !contentKey.isNullOrBlank() && (!isClosing || keepMountedDuringClose)
}

/**
 * 等待窗格 enter 转场完成：先观测到 [Transition.isRunning] 再等到 idle；
 * 若转场极短或未触发 running，在 [fallbackMs] 内回退超时。
 */
internal suspend fun awaitPaneEnterTransitionIdle(
    transition: Transition<*>,
    fallbackMs: Long,
) {
    withTimeoutOrNull(fallbackMs) {
        var sawRunning = false
        snapshotFlow { transition.isRunning }.first { running ->
            if (running) sawRunning = true
            sawRunning && !running
        }
    }
}
