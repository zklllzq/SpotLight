package com.xmankevin.lightspot.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.xmankevin.lightspot.ui.article.ArticleTitleView
import com.xmankevin.lightspot.ui.unified.DisplayText
import com.xmankevin.lightspot.util.display.DisplayTextKind



@Composable
internal fun ArticleNoBlocksPlaceholder(
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        DisplayText(
            text = "暂无正文内容",
            kind = DisplayTextKind.Description,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** 正文还没挂上时只留标题，不画骨架矩形。 */
@Composable
internal fun ArticleLoadingPlaceholder(
    title: String?,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(com.xmankevin.lightspot.ui.theme.contentAreaBackground())
    ) {
        if (!title.isNullOrBlank()) {
            ArticleTitleView(title = title)
        }
    }
}
