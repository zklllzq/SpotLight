package com.xmankevin.lightspot.ui.unified

/**
 * 宿主注入给统一层的进程级能力（调试开关、对账 log、功耗遥测）。
 * 统一层不得直读 `BuildConfig` / `util.power` / 首页 trace；由 Application 启动时装配，未装配即关闭/空操作。
 */
object UnifiedHostHookStore {
    @Volatile
    var debugDiagnostics: Boolean = false

    @Volatile
    var tabTrace: (String) -> Unit = {}

    @Volatile
    var hdrGlowMounted: (Boolean) -> Unit = {}
}
