package com.xmankevin.lightspot.cli

enum class CliScreenKind {
    Control,
    Viewport,
    Hook,
    System,
    Handshake,
}

object CliScreenKindPolicy {
    fun kindOf(id: String): CliScreenKind = when {
        id.startsWith("ui.") -> CliScreenKind.Handshake
        id in setOf("ping", "handbook", "catalog", "how", "serial") -> CliScreenKind.Handshake
        id.startsWith("observe.") -> CliScreenKind.Handshake
        id.startsWith("list.scroll.") || id.startsWith("list.top.") -> CliScreenKind.Viewport
        id == "app.background" || id == "app.foreground" -> CliScreenKind.System
        id in setOf(
            "ai.home.insight.batch",
            "debug.tts",
            "debug.inference.export",
            "debug.heap",
            "article.gallery.close",
            "panel.dismiss",
        ) -> CliScreenKind.Hook
        else -> CliScreenKind.Control
    }
}

object CliGesturePreconditionPolicy {
    fun of(id: String): String = when {
        CliScreenKindPolicy.kindOf(id) != CliScreenKind.Control -> "none"
        id == "home.refresh" -> "atTopThenPull"
        id.startsWith("home.article.move_out") || id.startsWith("home.heap.more.move_out") -> "revealSwipe+"
        id == "data.cleanup.confirm" || id == "home.not_interested.confirm" -> "dialogAlreadyOpen"
        else -> "scrollIntoViewport"
    }
}
