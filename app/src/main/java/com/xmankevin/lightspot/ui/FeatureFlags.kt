package com.xmankevin.lightspot.ui

import com.xmankevin.lightspot.BuildConfig

/**
 * 功能可见性开关（v14810 优化6）。
 */
object FeatureFlags {
    /**
     * 未真实定义好/未运行的功能（阅读洞察、研究简报、问题盒子、关注对象）仅 debug 构建可见。
     * release 隐藏全部入口；既有本地数据保留不删，功能后续真实启用时直接恢复。
     */
    val showResearchTools: Boolean = BuildConfig.DEBUG
}
