package com.xmankevin.lightspot.ui.unified
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import com.xmankevin.lightspot.ui.adaptive.LocalSettingsL2SystemBackCovered

/**
 * 同一 [UnifiedBackHandler] 实例内防抖：挡住 OEM 一次手势连发，
 * **不**用进程级时间戳，避免 L3 刚返回后 L2 的下一记侧滑被误吞。
 */
fun shouldAcceptBackAfterDebounce(
    nowMs: Long,
    lastAcceptedAtMs: Long,
    thresholdMs: Long,
): Boolean = nowMs - lastAcceptedAtMs >= thresholdMs

/**
 * 统一的防抖返回手势处理器。防抖按**本组合实例**计时，不跨层共享。
 *
 * @param enabled 是否启用此返回处理器。
 * @param thresholdMs 同一实例连发防抖阈值（毫秒），默认为 400 毫秒。
 * @param onBack 触发返回时的回调逻辑。
 */
@Composable
fun UnifiedBackHandler(
    enabled: Boolean = true,
    thresholdMs: Long = 400L,
    onBack: () -> Unit,
) {
    val lastAcceptedAtMs = remember { mutableLongStateOf(0L) }
    BackHandler(enabled = enabled) {
        val now = System.currentTimeMillis()
        if (shouldAcceptBackAfterDebounce(now, lastAcceptedAtMs.longValue, thresholdMs)) {
            lastAcceptedAtMs.longValue = now
            onBack()
        }
    }
}

/**
 * 叠层感知的返回处理器（统一「让位」约定）。在 [UnifiedBackHandler] 防抖能力之上，
 * 当本层被更上层叠层覆盖（[coveredByUpperLayer] = true）时自动**不消费**返回键，
 * 让上层处理器先处理返回。
 *
 * 背景：[com.xmankevin.lightspot.ui.adaptive] 的 AdaptiveScaffold 对 pager 内容采用延迟子组合
 * （SubcomposeLayout），使 pager 内注册的 BackHandler 在「声明位置更靠后但非子组合」的顶层叠层
 * 处理器之后才进入 [androidx.activity.OnBackPressedDispatcher]，从而优先级反而偏高。当顶层叠层
 * （如文章详情）盖在本层之上时，若本层仍消费返回键，就会出现返回顺序反转（先收起下层、后关上层）。
 *
 * 约定：凡是「可被更上层叠层覆盖」的层级返回处理器，都应改用本组件，并由调用方传入
 * [coveredByUpperLayer]（典型取值：`selectedArticle != null`、`showArticleOverlay`、
 * `childStack.overlayRouteOrNull() != null` 等「上层是否在场」的判断），从而被覆盖时统一让位。
 *
 * @param enabled 是否启用（业务可见性等常规条件）。
 * @param coveredByUpperLayer 本层是否被更上层叠层覆盖；为 true 时本处理器让位、不消费返回键。
 * @param thresholdMs 防抖阈值（毫秒），与 [UnifiedBackHandler] 一致。
 * @param onBack 触发返回时的回调。
 */
@Composable
fun LayeredBackHandler(
    enabled: Boolean = true,
    coveredByUpperLayer: Boolean = false,
    thresholdMs: Long = 400L,
    onBack: () -> Unit,
) {
    UnifiedBackHandler(
        enabled = enabled && !coveredByUpperLayer,
        thresholdMs = thresholdMs,
        onBack = onBack,
    )
}

/**
 * 设置子页系统返回（竖屏 L2 叠层 / 横屏右栏 L2 共用）。
 *
 * 关整页，走 [UnifiedPageBackHandler]（系统返回不跟手，直接播退出动效）；
 * L3 子栈盖住本页时经 [LocalSettingsL2SystemBackCovered] 让位。
 *
 * @param coveredByUpperLayer 非 null 时覆盖 CompositionLocal（L3 自身页须传 false，避免把自己让掉）。
 */
@Composable
fun SettingsSubpageSystemBack(
    onBack: () -> Unit,
    enabled: Boolean = true,
    coveredByUpperLayer: Boolean? = null,
) {
    val covered = coveredByUpperLayer ?: LocalSettingsL2SystemBackCovered.current
    UnifiedPageBackHandler(
        enabled = enabled && !covered,
        onBack = onBack,
    )
}
