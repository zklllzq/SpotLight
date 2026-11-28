package com.xmankevin.lightspot.ui.screens.home

import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import kotlinx.coroutines.flow.StateFlow

/**
 * 高亮词单独订，不经 [com.xmankevin.lightspot.data.llm.aisearch.SearchState]。
 * HomeScreen 整树不得因每个字重组；只有列表子树跟针。
 */
@Composable
fun HomeSearchHighlightProvider(
    highlightQuery: StateFlow<String>,
    content: @Composable (String) -> Unit,
) {
    val query by highlightQuery.collectAsStateWithLifecycle()
    content(query)
}
