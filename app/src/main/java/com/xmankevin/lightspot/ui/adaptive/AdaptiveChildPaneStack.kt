package com.xmankevin.lightspot.ui.adaptive

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

/**
 * 大屏右栏（子级 pane）导航路由：L2 由 activeSubPage 承载，L3/L4 由栈顶覆盖。
 */
sealed class ChildPaneRoute {
    data object None : ChildPaneRoute()
    data class InferenceTaskDetail(val taskId: String) : ChildPaneRoute()
    data class ArticleFromSettings(val articleLink: String) : ChildPaneRoute()
    data class Podcast(val podcastEntryId: String) : ChildPaneRoute()
    /** 设置 L2（更多设置）之上的 L3：HDR 验证（Debug）。 */
    data object HdrVerification : ChildPaneRoute()
    /** 设置 L2（更多设置）之上的 L3：Live Photo 验证（Debug）。 */
    data object LiveVerification : ChildPaneRoute()
    /** 设置 L2（我的习惯）之上的 L3：近期阅读全量。 */
    data object ProfileReadingMore : ChildPaneRoute()
}

fun ChildPaneRoute.encode(): String = when (this) {
    is ChildPaneRoute.None -> "none"
    is ChildPaneRoute.InferenceTaskDetail -> "inference:$taskId"
    is ChildPaneRoute.ArticleFromSettings -> "article:$articleLink"
    is ChildPaneRoute.Podcast -> "podcast:$podcastEntryId"
    is ChildPaneRoute.HdrVerification -> "hdr_verification"
    is ChildPaneRoute.LiveVerification -> "live_verification"
    is ChildPaneRoute.ProfileReadingMore -> "profile_reading_more"
}

fun decodeChildPaneRoute(encoded: String): ChildPaneRoute {
    if (encoded == "none") return ChildPaneRoute.None
    if (encoded == "hdr_verification") return ChildPaneRoute.HdrVerification
    if (encoded == "live_verification") return ChildPaneRoute.LiveVerification
    if (encoded == "profile_reading_more") return ChildPaneRoute.ProfileReadingMore
    val sep = encoded.indexOf(':')
    if (sep <= 0 || sep >= encoded.length - 1) return ChildPaneRoute.None
    val kind = encoded.substring(0, sep)
    val payload = encoded.substring(sep + 1)
    return when (kind) {
        "inference" -> ChildPaneRoute.InferenceTaskDetail(payload)
        "article" -> ChildPaneRoute.ArticleFromSettings(payload)
        "podcast" -> ChildPaneRoute.Podcast(payload)
        else -> ChildPaneRoute.None
    }
}

class ChildPaneStackState internal constructor(
    initial: List<ChildPaneRoute>,
    private val onChanged: (() -> Unit)? = null,
) {
    private val _stack = mutableStateListOf<ChildPaneRoute>().apply {
        if (initial.isEmpty()) add(ChildPaneRoute.None) else addAll(initial)
    }

    val stack: List<ChildPaneRoute> get() = _stack

    val top: ChildPaneRoute
        get() = _stack.lastOrNull() ?: ChildPaneRoute.None

    var lastDirection by mutableStateOf(PaneNavDirection.Push)
        internal set

    val canPop: Boolean
        get() = _stack.size > 1

    fun push(route: ChildPaneRoute) {
        if (route is ChildPaneRoute.None) return
        if (_stack.lastOrNull() == route) return
        lastDirection = PaneNavDirection.Push
        _stack.add(route)
        onChanged?.invoke()
    }

    fun pop(): ChildPaneRoute? {
        if (_stack.isEmpty()) return null
        lastDirection = PaneNavDirection.Pop
        val removed = _stack.removeAt(_stack.lastIndex)
        onChanged?.invoke()
        return removed
    }

    fun popToRoot() {
        if (_stack.size <= 1) return
        lastDirection = PaneNavDirection.Pop
        while (_stack.size > 1) {
            _stack.removeAt(_stack.lastIndex)
        }
        onChanged?.invoke()
    }

    fun replaceTop(route: ChildPaneRoute) {
        lastDirection = PaneNavDirection.Replace
        if (_stack.isEmpty()) {
            _stack.add(route)
        } else {
            _stack[_stack.lastIndex] = route
        }
        onChanged?.invoke()
    }

    fun clear() {
        if (_stack.size > 1 || (_stack.size == 1 && _stack.first() != ChildPaneRoute.None)) {
            lastDirection = PaneNavDirection.Pop
        }
        _stack.clear()
        _stack.add(ChildPaneRoute.None)
        onChanged?.invoke()
    }
}

/**
 * 子级栈由 [com.xmankevin.lightspot.ui.shell.AppShellNavigationViewModel] 持有并写入 SavedStateHandle。
 * [rememberChildPaneStack] 仅会话内预览/单测使用，不跨进程恢复。
 */
@Composable
fun rememberChildPaneStack(
    initial: ChildPaneRoute = ChildPaneRoute.None,
): ChildPaneStackState {
    return remember { ChildPaneStackState(listOf(initial)) }
}
