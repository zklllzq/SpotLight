package com.xmankevin.lightspot.ui.adaptive

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 大屏自适应布局专用的尺寸与间距 Token
 */
object AdaptiveLayoutTokens {
    /**
     * 侧边导航栏 (UnifiedNavigationRail) 的宽度
     */
    val NavigationRailWidth: Dp = 80.dp

    /**
     * 父子级双窗格中，左侧列表窗格的默认宽度
     */
    val ListPaneMinWidth: Dp = 360.dp
    val ListPaneMaxWidth: Dp = 420.dp

    /**
     * 设置菜单目录的默认宽度
     */
    val SettingsDirectoryWidth: Dp = 320.dp

    /**
     * 播客播放器/字幕详情窗格的默认宽度
     */
    val PodcastPlayerPaneMinWidth: Dp = 380.dp

    /**
     * 文章详情正文阅读区的推荐最大宽度 (避免长行阅读疲劳)
     */
    val ArticleMaxContentWidth: Dp = 720.dp

    /**
     * 文章中媒体块 (图片、视频等) 的推荐最大宽度
     */
    val ArticleMaxMediaWidth: Dp = 960.dp

    /**
     * 自适应列表网格中卡片之间的默认间距
     */
    val CardSpacing: Dp = 12.dp

    /**
     * 双窗格之间的间距
     */
    val PaneGap: Dp = 16.dp

    /**
     * 设置 Tab 右栏子页 / 子栈详情（如推理执行情况）滚动内容区相对窗格边缘的内边距：
     * 大屏分栏时即相对分割线与屏幕右缘的水平间距，与 [SettingsScreen] 右栏子页一致。
     */
    val SettingsChildPaneContentInset: Dp = 16.dp

    /**
     * 左侧窗格（资讯/播客/设置列表）拖拽分割线的物理最小边界定义。
     * 便于全局维护和多折叠屏统一设计。
     */
    val AdaptiveListPaneMinWidth: Dp = 390.dp

    /**
     * 平板 / 展开折叠屏：窗口短边 ≥ 此值才启用父子级双窗格。
     * 直板机横屏宽边在 Android 17 WindowMetrics 下可达 Medium/Expanded（≥600/840dp），
     * 但短边仍约 360–480，与 [android.content.res.Configuration.smallestScreenWidthDp] / sw600dp 一致。
     */
    const val LargeScreenShortestWidthDp: Int = 600

    /**
     * 针对铰链 (Hinge) 物理折痕的安全内边距，确保内容不被物理阻隔或发生裁切
     */
    val HingeSafetyPadding: Dp = 16.dp
}
