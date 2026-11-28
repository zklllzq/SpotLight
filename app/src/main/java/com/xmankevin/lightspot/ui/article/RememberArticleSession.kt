package com.xmankevin.lightspot.ui.article

import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel

@Composable
fun rememberArticleSessionViewModel(): ArticleSessionViewModel {
    val activity = checkNotNull(LocalActivity.current as? ComponentActivity) {
        "ArticleSession 必须挂在 ComponentActivity"
    }
    return viewModel(viewModelStoreOwner = activity, factory = ArticleSessionViewModel.Factory())
}
