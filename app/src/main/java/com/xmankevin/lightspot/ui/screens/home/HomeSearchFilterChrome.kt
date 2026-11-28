package com.xmankevin.lightspot.ui.screens.home

import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.xmankevin.lightspot.ui.unified.TopBarMode
import com.xmankevin.lightspot.ui.unified.UnifiedTopBar

/**
 * 首页顶部搜索栏与筛选第二行：[UnifiedTopBar] 的 HOME 模式封装，便于与列表主体分层重组。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeSearchFilterChrome(
    modifier: Modifier = Modifier,
    filterVisible: Boolean,
    blendWithNavigationRail: Boolean = false,
    searchContent: @Composable RowScope.() -> Unit,
    filterContent: @Composable () -> Unit,
) {
    UnifiedTopBar(
        mode = TopBarMode.HOME,
        modifier = modifier,
        searchContent = searchContent,
        filterContent = filterContent,
        filterVisible = filterVisible,
        blendWithNavigationRail = blendWithNavigationRail,
    )
}
