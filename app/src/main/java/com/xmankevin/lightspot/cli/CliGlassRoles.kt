package com.xmankevin.lightspot.cli

/**
 * 同窗六角色只读快照。值是 Backdrop 是否非空，禁止为观察关采样。
 */
object CliGlassRoles {
    fun capture(
        page: Boolean,
        topBar: Boolean,
        overlay: Boolean,
        gallery: Boolean,
    ): Map<String, Boolean> = mapOf(
        "Page" to page,
        "TopBarList" to topBar,
        "MenuSample" to (page || topBar),
        "Card" to page,
        "OverlayExport" to overlay,
        "Gallery" to gallery,
    )
}
