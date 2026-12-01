package com.xmankevin.lightspot.cli

/**
 * 仿真用户路径的数据模型：命中方式、到达点、单步与整段旅程；以及无需仿真手指的豁免命令集。
 */
enum class CliHitKind {
    TAP,
    SWITCH,
    SLIDER,
    TYPE,
    SWIPE,
    LONG_PRESS,
    DOUBLE_TAP,
}

enum class CliArriveKind {
    NONE,
    TAB_HOME,
    TAB_PODCAST,
    SETTINGS,
    ARTICLE_MENU,
}

data class CliUserStep(
    val hitId: String,
    val kind: CliHitKind,
    val toOn: Boolean? = null,
    val fraction: Float? = null,
    /** 滑动沿纵向：fraction 是命中框高度的比例，正数向下。默认横向。 */
    val vertical: Boolean = false,
    val text: String? = null,
    /** 竖向滑块（[vertical] 的 [CliHitKind.SLIDER]）：按此轨道换算 [fraction] 的终点。 */
    val trackId: String? = null,
    /** 滑块只在滚动时出现：没露出来先在这里短滑一下。 */
    val revealId: String? = null,
    val coverageNeedle: String = hitId,
    val waitForHit: Boolean = false,
)

data class CliUserJourney(
    val arrive: CliArriveKind,
    val settingsPage: String? = null,
    val steps: List<CliUserStep>,
)

object CliHitCoverage {
    val exemptIds: Set<String> = setOf(
        "ping",
        "handbook",
        "catalog",
        "how",
        "serial",
        "observe.logs",
        "observe.ui",
        "observe.persist",
        "observe.runtime",
        "observe.queue",
        "observe.env",
        "app.background",
        "app.foreground",
        "panel.dismiss",
        "debug.tts",
        "ai.home.insight.batch",
        "article.gallery.close",
        "ui.tap",
        "ui.long_press",
        "ui.double_tap",
        "ui.toggle",
        "ui.type",
        "ui.swipe",
        "ui.slide",
    ) + CliListScrollSurfaces.commandIds
}
