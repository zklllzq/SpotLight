package com.xmankevin.lightspot.data.podcast

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

/**
 * 播放命令串行消费：单条命令失败（含其内部取消 / 超时）只结束这一条，后续命令照常处理；
 * 承载作用域被取消时 ensureActive 退出循环（docs/architecture/constraints.md ADR-03）。
 */
internal fun <C : Any> CoroutineScope.launchPlaybackCommandLoop(
    commands: ReceiveChannel<C>,
    handle: suspend (C) -> Unit,
) = launch {
    for (command in commands) {
        try {
            handle(command)
        } catch (e: CancellationException) {
            currentCoroutineContext().ensureActive()
        } catch (e: Throwable) {
            Log.w("PodcastPlaybackEngine", "command failed: ${command::class.simpleName}", e)
        }
    }
}
