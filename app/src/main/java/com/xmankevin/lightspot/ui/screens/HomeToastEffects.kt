package com.xmankevin.lightspot.ui.screens

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.xmankevin.lightspot.ui.unified.showDisplayToast

/** 首页 toast 出口：收藏 / 收藏摘要 / 通用 toast 去重后经 [showDisplayToast] 弹出并回写 VM 清除。 */
@Composable
internal fun HomeToastEffects(
    viewModel: HomeViewModel,
    toastFields: ToastFields,
    showFavoriteToast: Boolean,
    showFavoriteSummaryToasts: Boolean,
) {
    val context = LocalContext.current
    val toastDedup = remember { HomeToastDedupState() }
    LaunchedEffect(toastFields.favoriteToastMessage, showFavoriteToast) {
        if (!showFavoriteToast) return@LaunchedEffect
        toastFields.favoriteToastMessage?.let { msg ->
            if (toastDedup.shouldShow(msg)) {
                showDisplayToast(context, msg, Toast.LENGTH_SHORT)
                toastDedup.markShown(msg)
                viewModel.clearFavoriteToast()
            }
        }
    }
    LaunchedEffect(toastFields.favoriteAutoSummaryGenerating, showFavoriteSummaryToasts) {
        if (!showFavoriteSummaryToasts) return@LaunchedEffect
        if (toastFields.favoriteAutoSummaryGenerating) {
            viewModel.clearFavoriteAutoSummaryGenerating()
        }
    }
    LaunchedEffect(toastFields.favoriteAutoSummarySkipReason, showFavoriteSummaryToasts) {
        if (!showFavoriteSummaryToasts) return@LaunchedEffect
        toastFields.favoriteAutoSummarySkipReason?.let { reason ->
            showDisplayToast(context, "收藏摘要未生成：$reason", Toast.LENGTH_LONG)
            viewModel.clearFavoriteAutoSummarySkipReason()
        }
    }
    LaunchedEffect(toastFields.toastMessage) {
        toastFields.toastMessage?.let { msg ->
            if (!shouldShowHomeFeedToastMessage(msg, toastDedup)) return@let
            showDisplayToast(context, msg, Toast.LENGTH_SHORT)
            toastDedup.markShown(msg)
            viewModel.clearToastMessage()
        }
    }
}
