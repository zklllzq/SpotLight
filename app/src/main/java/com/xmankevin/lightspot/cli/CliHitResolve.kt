package com.xmankevin.lightspot.cli

/**
 * 命令里的前缀（`article.card.` / `home.favorite.add.`）必须先落到屏幕上已有的那一张卡，
 * 禁止拿前缀当精确 id 去甩列表。
 */
object CliHitResolve {
    fun liveId(hitId: String, needle: String = hitId): String? {
        if (hitId.isNotBlank() && !hitId.endsWith(".") && CliHitTargets.get(hitId) != null) {
            return hitId
        }
        prefixesOf(hitId, needle).forEach { prefix ->
            CliHitTargets.firstLivePrefix(prefix)?.let { return it }
        }
        return null
    }

    fun isSatisfied(hitId: String, needle: String = hitId): Boolean {
        val live = liveId(hitId, needle) ?: return false
        // 中心点在窗口里不够：被顶栏/底栏裁到点不了时必须继续甩，不能当成已经露出。
        return CliHitTargets.tappable(live, CliWindowFrame.capture()) != null
    }

    private fun prefixesOf(hitId: String, needle: String): List<String> =
        buildList {
            if (hitId.endsWith(".")) add(hitId)
            if (needle.endsWith(".")) add(needle)
            if (needle.isNotBlank() && !needle.endsWith(".")) add("$needle.")
        }.distinct()
}
