package com.xmankevin.lightspot.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.ui.unified.TopBarMode
import com.xmankevin.lightspot.ui.unified.UnifiedTopBar

/**
 * 文章页顶栏浮层（与正文 [ArticleScreen] 的 Scaffold 内容层分离组合边界）。
 * 溢出菜单由 [ArticleTopBarActions] 内 [com.xmankevin.lightspot.ui.unified.UnifiedMenu] 注册，
 * 与全应用其余菜单共用 [com.xmankevin.lightspot.ui.unified.UnifiedMenuOverlayLayer]。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArticleScreenTopChrome(
    article: FeedItem?,
    onBack: () -> Unit,
    onTopBarHeightChange: (Dp) -> Unit,
    onTopBarBottomInWindowPx: ((Int) -> Unit)? = null,
    titleContent: (@Composable () -> Unit)?,
    actions: (@Composable RowScope.() -> Unit)?,
) {
    val density = LocalDensity.current
    Box(modifier = Modifier.fillMaxSize()) {
        UnifiedTopBar(
            modifier = Modifier.onGloballyPositioned { coordinates ->
                onTopBarHeightChange(with(density) { coordinates.size.height.toDp() })
                onTopBarBottomInWindowPx?.invoke(coordinates.boundsInWindow().bottom.toInt())
            },
            mode = TopBarMode.ARTICLE,
            onBack = onBack,
            backCliHitId = "article.close",
            titleContent = titleContent,
            actions = actions,
        )
    }
}
