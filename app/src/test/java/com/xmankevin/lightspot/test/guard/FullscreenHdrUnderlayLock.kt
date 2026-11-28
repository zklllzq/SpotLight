package com.xmankevin.lightspot.test.guard

/**
 * 全屏静图靠窗口 COLOR_MODE_HDR 直接画 gainmap，禁止再挂 UltraHdrGLSurfaceView underlay（与正文 HDR Surface 双开闪屏）。
 * [articleFamily] 为 `SourceGuard.readFamily("ui/screens/ArticleScreen.kt")`（已去注释）。
 */
fun fullscreenNeverMountsUltraHdrUnderlay(articleFamily: String): Boolean {
    val sync = KotlinAst.functionTail(articleFamily, "syncFullscreenHdrStillUnderlay")
    return !articleFamily.contains("UltraHdrGLSurfaceView(") &&
        !sync.hasCode("addView(") &&
        sync.hasCode("removeView(legacy)")
}
