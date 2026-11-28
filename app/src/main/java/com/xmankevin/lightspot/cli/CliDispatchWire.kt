package com.xmankevin.lightspot.cli

/**
 * 接线只认一件事：握手 / 宿主豁免钩子 / 能解析出旅程。
 * 禁止再拿 [CliHost.isBound] 当「界面已接上」。
 */
object CliDispatchWire {
    fun isWired(name: String, args: Map<String, String>): Boolean {
        if (CliWarmPolicy.isHandshake(name)) return true
        if (name in CliHitCoverage.exemptIds) return hostReady(name)
        if (name == "nav.settings.back") return true
        if (name.startsWith("nav.settings.")) {
            val key = name.removePrefix("nav.settings.")
            return key in CliProductSurface.settingsL2Keys
        }
        return CliUserPath.resolve(name, args) != null
    }

    fun hostReady(name: String): Boolean = when {
        name.startsWith("list.scroll.") -> CliHost.windowView != null
        name == "panel.dismiss" -> CliHost.dismissPanel != null
        name == "article.gallery.close" -> CliHost.dismissGallery != null
        name == "app.background" -> CliHost.moveTaskToBack != null
        name == "app.foreground" -> CliHost.bringToFront != null
        name == "debug.tts" -> CliHost.isBound("debug.tts")
        name == "ai.home.insight.batch" -> CliHost.scheduleHomeInsight != null
        name.startsWith("ui.") -> CliHost.windowView != null
        else -> CliWarmPolicy.isHandshake(name)
    }
}
