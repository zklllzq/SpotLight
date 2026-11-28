package com.xmankevin.lightspot.ui.unified.observe

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.Modifier

/**
 * unified 组件的观测钩子（ADR-01：unified 不得依赖 app 其它包）。由应用层在 Application 初始化时安装
 * （命令行观测见 `cli/CliUnifiedObserveBinding`）；未安装时一律直接返回 / 空操作，正式包修饰符零额外开销。
 */
object UnifiedObserveHookStore {
    @Volatile var hit: ((Modifier, String, String) -> Modifier)? = null
    @Volatile var listViewport: ((Modifier, String) -> Modifier)? = null
    @Volatile var chromeOcclusion: ((Modifier, String) -> Modifier)? = null
    @Volatile var scrollerAttached: ((LazyListState, String) -> Unit)? = null
    @Volatile var scrollerDetached: ((LazyListState) -> Unit)? = null
    @Volatile var preferredHitLayer: ((String) -> Unit)? = null
    @Volatile var tabHitId: ((String) -> String?)? = null
    @Volatile var screenNode: ((Modifier, com.xmankevin.lightspot.ui.unified.observe.ScreenNodeSpec) -> Modifier)? = null
}

fun Modifier.unifiedHitIf(id: String?, layer: String = "default"): Modifier {
    if (id == null) return this
    return UnifiedObserveHookStore.hit?.invoke(this, id, layer) ?: this
}

fun Modifier.unifiedHit(id: String, layer: String = "default"): Modifier = unifiedHitIf(id, layer)

fun Modifier.unifiedListViewport(surface: String): Modifier =
    UnifiedObserveHookStore.listViewport?.invoke(this, surface) ?: this

fun Modifier.unifiedChromeOcclusion(role: String): Modifier =
    UnifiedObserveHookStore.chromeOcclusion?.invoke(this, role) ?: this
