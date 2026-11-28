package com.xmankevin.lightspot.ui.screens

import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import com.xmankevin.lightspot.ui.article.rememberArticleSessionViewModel

@Composable
fun rememberHomeSearchViewModel(): HomeSearchViewModel {
    val activity = checkNotNull(LocalActivity.current as? ComponentActivity) {
        "HomeSearch 必须挂在 ComponentActivity"
    }
    val articleSession = rememberArticleSessionViewModel()
    return viewModel(
        viewModelStoreOwner = activity,
        factory = HomeSearchViewModel.Factory(articleSession.sessionWriter),
    )
}
