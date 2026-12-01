package com.xmankevin.lightspot.cli

/**
 * 按 [CliUserPath] 走完到达 + 仿真手指。缺命中回「缺少真实内容」，禁止改路由或直写 VM。
 */
object CliUserGesture {
    fun run(name: String, args: Map<String, String>): String? {
        if (name == "article.open" || name == "article.open.by_link") {
            return CliArticleOpen.tap(args)
        }
        if (name == "podcast.player.collapse") {
            // 全页已经打开时，左上角就是收起钮。等它出现再点。
            // 看不到这个钮、屏幕上却是文章时，不许改去甩列表找展开钮。
            if (CliFinger.waitVisible("podcast.player.collapse")) {
                return CliFinger.tap("podcast.player.collapse")
            }
            if (CliFinger.isOnScreen("article.close")) {
                return "${CliFinger.MissingHit}:podcast.player.collapse"
            }
        }
        if (name == "home.refresh") {
            return CliHomeRefreshRunner.run()
        }
        if (name == "home.feed.mode") {
            val journey = CliUserPath.resolve(name, args) ?: return CliFinger.Unwired
            arrive(journey, args)?.let { return it }
            val desired = CliUserPath.parseEnabled(args) ?: return "${CliFinger.MissingHit}:home.feed.mode"
            val nowAi = CliMainThread.run { CliHost.homeFeedAiMode?.invoke() == true }
            if (CliHomeFeedMode.alreadyThere(nowAi, desired)) {
                android.util.Log.i("LightSpotCli", "home.feed.mode already desired=$desired")
                return null
            }
            return CliFinger.tap("home.feed.mode")
        }
        val journey = CliUserPath.resolve(name, args) ?: return CliFinger.Unwired
        arrive(journey, args)?.let { return it }
        for (step in journey.steps) {
            if (step.waitForHit && !CliFinger.waitVisible(step.hitId)) {
                return "${CliFinger.MissingHit}:${step.hitId}"
            }
            val error = when (step.kind) {
                CliHitKind.TAP -> CliFinger.tap(step.hitId)
                CliHitKind.LONG_PRESS -> CliFinger.longPress(step.hitId)
                CliHitKind.DOUBLE_TAP -> CliFinger.doubleTap(step.hitId)
                CliHitKind.SWITCH -> {
                    val toOn = step.toOn ?: return "${CliFinger.MissingHit}:${step.hitId}"
                    CliSwitchTap.to(step.hitId, toOn) { false }
                }
                CliHitKind.SLIDER -> if (step.vertical) {
                    CliFinger.dragAlongTrack(step.hitId, step.trackId ?: step.hitId, step.fraction ?: 0f, step.revealId)
                } else {
                    CliFinger.swipeSlider(step.hitId, step.fraction ?: 0f)
                }
                CliHitKind.SWIPE -> CliFinger.swipe(step.hitId, step.fraction ?: 0f, vertical = step.vertical)
                CliHitKind.TYPE -> {
                    val text = step.text ?: return "${CliFinger.MissingHit}:${step.hitId}"
                    CliFinger.type(step.hitId, text)
                }
            }
            if (error != null) return error
        }
        return null
    }

    private fun arrive(journey: CliUserJourney, args: Map<String, String>): String? = when (journey.arrive) {
        CliArriveKind.NONE -> null
        CliArriveKind.TAB_HOME -> CliStepArrive.tab(CliTabIndex.HOME, "nav.tab.home")
        CliArriveKind.TAB_PODCAST -> CliStepArrive.tab(CliTabIndex.PODCAST, "nav.tab.podcast")
        CliArriveKind.SETTINGS -> {
            val page = journey.settingsPage ?: return CliFinger.Unwired
            CliSettingsArrive.openPage(page)
        }
        CliArriveKind.ARTICLE_MENU -> CliArticleMenu.ensureOpen(args["link"])
    }
}
