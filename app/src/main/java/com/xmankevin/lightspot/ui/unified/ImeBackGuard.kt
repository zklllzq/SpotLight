package com.xmankevin.lightspot.ui.unified

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import kotlinx.coroutines.delay

/**
 * 微信键盘等 OEM IME 点「收起」时，常先 [HIDE_SOFT_INPUT_FROM_IME] 卸掉
 * [android.window.ImeOnBackInvokedCallback]，同一手势内再派发 [onBackInvoked]，
 * 落到 Activity 默认回调 → [android.app.Activity.moveTaskToBack]。
 *
 * 本护栏在 IME 可见、或刚收起后的短暂宽限期内消费返回：只藏键盘/清焦点，不退后台。
 * 须组合在页面导航类 [BackHandler] **之后**（后注册优先级更高），保证「先收键盘、再导航」。
 */
internal const val ImeBackGraceAfterHideMs = 400L

/** 纯函数：是否应由 IME 护栏消费本次返回（单测锁定）。 */
fun shouldConsumeBackForIme(
    imeVisible: Boolean,
    graceActive: Boolean,
    imeFallingEdge: Boolean = false,
): Boolean = imeVisible || graceActive || imeFallingEdge

/** IME 返回消费状态：[consume]=本次返回应由 IME 护栏消费（收键盘不退层）；[onConsumed]=消费后重置宽限。 */
class ImeBackConsumptionState(
    val consume: Boolean,
    val onConsumed: () -> Unit,
)

/**
 * 共享「键盘可见 / 刚收起宽限期」返回消费判断（供 [ImeBackGuard] 与弹窗 BackHandler 复用）。
 * 消费返回（收键盘）后须调 [ImeBackConsumptionState.onConsumed] 重置宽限，避免残留导致退层延迟。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun rememberImeBackConsumption(graceAfterHideMs: Long = ImeBackGraceAfterHideMs): ImeBackConsumptionState {
    val imeVisible = WindowInsets.isImeVisible
    var graceActive by remember { mutableStateOf(false) }
    var sawImeVisible by remember { mutableStateOf(false) }
    var lastImeVisible by remember { mutableStateOf(false) }

    LaunchedEffect(imeVisible) {
        if (imeVisible) {
            sawImeVisible = true
            graceActive = false
        } else if (sawImeVisible) {
            graceActive = true
            delay(graceAfterHideMs)
            graceActive = false
            sawImeVisible = false
        }
    }

    val imeFallingEdge = lastImeVisible && !imeVisible
    val consume = shouldConsumeBackForIme(
        imeVisible = imeVisible,
        graceActive = graceActive,
        imeFallingEdge = imeFallingEdge,
    )
    SideEffect { lastImeVisible = imeVisible }
    return ImeBackConsumptionState(consume) {
        graceActive = false
        sawImeVisible = false
        lastImeVisible = false
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ImeBackGuard(
    graceAfterHideMs: Long = ImeBackGraceAfterHideMs,
) {
    val imeBack = rememberImeBackConsumption(graceAfterHideMs)
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    // 不走 UnifiedBackHandler 防抖：收起键与 hide 竞态窗口极短，防抖会漏掉第一次消费。
    androidx.activity.compose.BackHandler(enabled = imeBack.consume) {
        keyboardController?.hide()
        focusManager.clearFocus(force = true)
        imeBack.onConsumed()
    }
}
