package com.xmankevin.lightspot.cli

import com.xmankevin.lightspot.ui.unified.observe.UnifiedObserveHookStore

/**
 * 把命令行观测接到 unified 钩子上（unified 不 import cli）。滚动登记 / 命中层 / Tab 命中 ID 与改造前一样全构建生效；
 * 命中框修饰符仅调试包安装（正式包 cli 修饰符本为空操作，不装即零开销）。
 */
fun installUnifiedObserveHookStore(debug: Boolean) {
    UnifiedObserveHookStore.scrollerAttached = { state, surface -> CliHitTargets.registerScroller(state, surface) }
    UnifiedObserveHookStore.scrollerDetached = { state -> CliHitTargets.unregisterScroller(state) }
    UnifiedObserveHookStore.preferredHitLayer = { layer -> CliHost.preferredHitLayer = layer }
    UnifiedObserveHookStore.tabHitId = { route -> CliProductSurface.tabRoutes[route] }
    if (!debug) return
    UnifiedObserveHookStore.hit = { modifier, id, layer -> modifier.cliHit(id, layer) }
    UnifiedObserveHookStore.listViewport = { modifier, surface -> modifier.cliListViewport(surface) }
    UnifiedObserveHookStore.chromeOcclusion = { modifier, role -> modifier.cliChromeOcclusion(role) }
    UnifiedObserveHookStore.screenNode = { modifier, spec -> modifier.cliScreenNode(spec) }
}
