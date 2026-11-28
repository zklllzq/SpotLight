package com.xmankevin.lightspot.ui.unified
import android.animation.ValueAnimator
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.view.View
import android.view.Window
import android.view.WindowManager
import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat

import com.xmankevin.lightspot.ui.unified.chrome.UnifiedOverlayBackdropScrimAlpha

/**
 * 窗口 [androidx.compose.ui.window.Dialog] 回落路径的窗口级效果：透明背景、FLAG_DIM_BEHIND 遮罩淡入淡出。
 * 同窗 overlay 路径不走这里（见 [UnifiedDialogOverlayLayer]）。
 */
internal fun View.resolveDialogWindow(): Window? {
    (parent as? DialogWindowProvider)?.window?.let { return it }
    var parent: Any? = rootView.parent
    while (parent != null) {
        try {
            val getWindow = parent.javaClass.getMethod("getWindow")
            (getWindow.invoke(parent) as? Window)?.let { return it }
        } catch (_: Exception) {
        }
        parent = try {
            parent.javaClass.getMethod("getParent").invoke(parent)
        } catch (_: Exception) {
            null
        }
    }
    return null
}

internal fun Context.findHostActivityWindow(): Window? {
    var ctx: Context? = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx.window
        ctx = ctx.baseContext
    }
    return null
}

/**
 * 面板之上的弹窗窗口与 Activity 一样沉浸：内容画进状态栏/导航栏，系统栏透明。
 * 不这样做时，这扇窗口会把状态栏铺成全黑，弹窗最大高度也按矮一截的窗口来算。
 */
@Suppress("DEPRECATION")
internal fun Window.applyUnifiedDialogAbovePanelEdgeToEdge(anchor: Window) {
    WindowCompat.setDecorFitsSystemWindows(this, false)
    addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
    addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN)
    statusBarColor = android.graphics.Color.TRANSPARENT
    navigationBarColor = android.graphics.Color.TRANSPARENT
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        isStatusBarContrastEnforced = false
        isNavigationBarContrastEnforced = false
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        attributes = attributes.apply {
            layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
    }
    val anchorController = WindowInsetsControllerCompat(anchor, anchor.decorView)
    val controller = WindowInsetsControllerCompat(this, decorView)
    controller.isAppearanceLightStatusBars = anchorController.isAppearanceLightStatusBars
    controller.isAppearanceLightNavigationBars = anchorController.isAppearanceLightNavigationBars
}

/**
 * 面板之上的弹窗必须能成为输入法目标，输入栏才能拉起键盘。
 * [FLAG_NOT_FOCUSABLE] 单独或再叠 [FLAG_ALT_FOCUSABLE_IM]，这台设备上都点不醒键盘。
 * 窗口不跟键盘改大小，避免收起时被瞬间撑满把动画掐掉。
 */
internal fun Window.applyUnifiedDialogAbovePanelTextInput() {
    clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)
    clearFlags(WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM)
    setSoftInputMode(
        WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING or
            WindowManager.LayoutParams.SOFT_INPUT_STATE_UNSPECIFIED,
    )
}

/**
 * 面板上的弹窗窗口，同一时刻最多一扇（只在面板宿主开着且有弹窗时存在）。
 * 取消按钮跑在面板的组合里，顺着调用方 View 找不到这扇窗口，所以由窗口创建方登记。
 */
private var activeDialogImeWindow: Window? = null

internal fun registerDialogImeWindow(window: Window) {
    activeDialogImeWindow = window
}

internal fun unregisterDialogImeWindow(window: Window) {
    if (activeDialogImeWindow === window) activeDialogImeWindow = null
}

/**
 * 用面板或 Activity 的 token 调 hideSoftInputFromWindow 会在 PHASE_CLIENT_VIEW_SERVED 失败，键盘不会滑走，
 * 所以面板上的弹窗必须用登记的那扇窗口。禁止 insetsController.hide(ime)：ADJUST_NOTHING 下会被当成已经收起。
 */
internal fun View.hideImeAnimatedOnOwnWindow() {
    val window = activeDialogImeWindow?.takeIf { it.decorView.isAttachedToWindow }
        ?: resolveDialogWindow()
        ?: context.findHostActivityWindow()
        ?: return
    val imm = window.context.getSystemService(android.view.inputmethod.InputMethodManager::class.java)
        ?: return
    val token = (window.currentFocus ?: window.decorView).windowToken ?: return
    imm.hideSoftInputFromWindow(token, 0)
}

/** 与卡片 enter/exit 同量级；窗口 Dialog 回落路径 dim 用。 */
private const val DialogBlurInDurationMs = DialogOverlayAnimMs.toLong()
private const val DialogBlurOutDurationMs = DialogOverlayAnimMs.toLong()

/**
 * Dialog 窗口属性：遮罩/模糊走 [applyDialogWindowEffects] 的窗口级 [FLAG_DIM_BEHIND]，
 * 卡片宽度仍由 [DialogProperties.usePlatformDefaultWidth]（默认 true，与 1.4.7.01 一致）控制。
 */
internal fun unifiedDialogWindowProperties(
    dismissOnBackPress: Boolean = true,
    dismissOnClickOutside: Boolean = true,
    usePlatformDefaultWidth: Boolean = true,
    decorFitsSystemWindows: Boolean = true,
) = DialogProperties(
    dismissOnBackPress = dismissOnBackPress,
    dismissOnClickOutside = dismissOnClickOutside,
    usePlatformDefaultWidth = usePlatformDefaultWidth,
    decorFitsSystemWindows = decorFitsSystemWindows,
)

internal fun applyDialogWindowTransparentBackground(view: View) {
    view.resolveDialogWindow()?.setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
}

internal fun applyDialogWindowEffects(
    window: Window?,
    onDimAmount: (Float) -> Unit = {},
): ValueAnimator? {
    if (window == null) return null
    window.setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
    window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
    window.attributes = window.attributes.apply { dimAmount = 0f }
    val dimAnimator = ValueAnimator.ofFloat(0f, UnifiedOverlayBackdropScrimAlpha).apply {
        duration = DialogBlurInDurationMs
        addUpdateListener { animation ->
            if (!window.decorView.isAttachedToWindow) {
                cancel()
                return@addUpdateListener
            }
            val dim = animation.animatedValue as Float
            window.attributes = window.attributes.apply {
                dimAmount = dim
            }
            onDimAmount(dim)
        }
        start()
    }
    return dimAnimator
}

private fun clearDialogWindowFlags(window: Window) {
    window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
    window.attributes = window.attributes.apply {
        dimAmount = 0f
    }
}

internal fun clearDialogWindowEffects(
    window: Window?,
    animator: ValueAnimator?,
    onDimAmount: (Float) -> Unit = {},
) {
    animator?.cancel()
    if (window == null) return
    if (!window.decorView.isAttachedToWindow) {
        clearDialogWindowFlags(window)
        return
    }
    val startDim = window.attributes.dimAmount.coerceIn(0f, UnifiedOverlayBackdropScrimAlpha)
    if (startDim > 0f) {
        ValueAnimator.ofFloat(1f, 0f).apply {
            duration = DialogBlurOutDurationMs
            addUpdateListener { animation ->
                if (!window.decorView.isAttachedToWindow) {
                    cancel()
                    return@addUpdateListener
                }
                val fraction = animation.animatedValue as Float
                val dim = startDim * fraction
                window.attributes = window.attributes.apply {
                    dimAmount = dim
                }
                onDimAmount(dim)
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    clearDialogWindowFlags(window)
                }

                override fun onAnimationCancel(animation: Animator) {
                    clearDialogWindowFlags(window)
                }
            })
            start()
        }
    } else {
        clearDialogWindowFlags(window)
    }
}
