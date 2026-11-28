package com.xmankevin.lightspot.cli

/**
 * 首页普通列表 / AI 分流列表开关：只朝命令要的方向走一次。
 * 已在目标态不得先拨反再拨回（mem-245）。
 */
object CliHomeFeedMode {
    fun alreadyThere(nowAi: Boolean, desiredAi: Boolean): Boolean = nowAi == desiredAi
}
