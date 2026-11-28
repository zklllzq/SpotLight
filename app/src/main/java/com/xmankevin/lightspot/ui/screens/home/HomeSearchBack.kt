package com.xmankevin.lightspot.ui.screens.home

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import com.xmankevin.lightspot.ui.unified.LayeredBackHandler
import com.xmankevin.lightspot.ui.unified.rememberImeBackConsumption

/**
 * 搜索模式系统返回：上层覆盖时让位；收起键盘当帧不得 [clearSearch] 退出搜索。
 * OEM IME 收起常先 hide 再 onBackInvoked，须与 [rememberImeBackConsumption] 同帧下降沿对齐。
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalComposeUiApi::class)
@Composable
fun HomeSearchBackHandler(
    isSearchMode: Boolean,
    coveredByUpperLayer: Boolean,
    onExitSearch: () -> Unit,
) {
    val imeBack = rememberImeBackConsumption()
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    LayeredBackHandler(
        enabled = isSearchMode,
        coveredByUpperLayer = coveredByUpperLayer,
    ) {
        if (imeBack.consume) {
            keyboardController?.hide()
            focusManager.clearFocus()
            imeBack.onConsumed()
        } else {
            onExitSearch()
        }
    }
}
