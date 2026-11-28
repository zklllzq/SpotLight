package com.xmankevin.lightspot.ui.adaptive

/**
 * 大屏子级（右栏）导航动画的方向。
 */
enum class PaneNavDirection {
    Push,    // 新增层级（从右至左滑入）
    Pop,     // 返回前序层级（当前层向右滑出）
    Replace  // 同级替换内容（仅 alpha 渐变淡入淡出，消除闪烁与整页滑移）
}
