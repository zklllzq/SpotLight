package com.xmankevin.lightspot.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.data.llm.orchestration.BackgroundPreVecLane
import com.xmankevin.lightspot.ui.unified.CardListSoftStaggerPlacementMs
import com.xmankevin.lightspot.ui.unified.cardListSoftAnimateItemModifier
import com.xmankevin.lightspot.ui.unified.cardListSoftFrozenSpecs
import com.xmankevin.lightspot.ui.unified.rememberCardListSoftMotionPolicy
import com.xmankevin.lightspot.ui.unified.ListItemMotionSpecs

/** 进退编辑时 placement 瞬时跟高，对齐柔和档错开位移时长。 */
internal const val InferenceTaskListAnimationDurationMs: Int = CardListSoftStaggerPlacementMs

/** 组内卡片间距，与 LazyColumn 内 Spacer 12.dp 一致。 */
internal val InferenceTaskListCardSpacing = 12.dp

@Immutable
internal data class InferenceTaskListMotionPolicy(
    val motionForKey: (String) -> ListItemMotionSpecs,
)

internal object InferenceTaskListLazyKeys {
    fun background(lane: BackgroundPreVecLane): String = "inf_bg_${lane.key}"
    /** 运行/排队共用：组内升降时不换 Lazy key，避免与组标题动画冲突。 */
    fun foreground(taskId: String): String = "inf_fg_$taskId"
    fun running(taskId: String): String = foreground(taskId)
    fun queued(taskId: String): String = foreground(taskId)
    fun history(recordKey: String): String = "inf_hist_$recordKey"
}

/**
 * 筛选 / 新增 / 组别切换：调用卡片列表柔和档，不另写时长。
 * 编辑模式进出：[forceSnapPlacement] 瞬时跟高。
 */
@Composable
internal fun rememberInferenceTaskListMotionPolicy(
    rowLazyKeys: List<String>,
    forceSnapPlacement: Boolean = false,
    listState: LazyListState? = null,
): InferenceTaskListMotionPolicy {
    val cardListSoftPolicy = rememberCardListSoftMotionPolicy(
        lazyKeys = rowLazyKeys,
        freezeToIdle = forceSnapPlacement,
        listState = listState,
    )
    val frozen = remember { cardListSoftFrozenSpecs() }
    return remember(cardListSoftPolicy, forceSnapPlacement, frozen) {
        InferenceTaskListMotionPolicy(
            motionForKey = { lazyKey ->
                if (forceSnapPlacement) frozen else cardListSoftPolicy.motionForKey(lazyKey)
            },
        )
    }
}

/** 组标签 / spacer：不参与 fade，仅随扁平行 placement 慢速位移。 */
@Suppress("ModifierFactoryExtensionFunction")
internal fun LazyItemScope.inferenceTaskListStaticItemModifier(): Modifier =
    Modifier.fillMaxWidth()

/** 卡片 Lazy 项：卡片列表柔和档 animateItem + 进出层。 */
@Composable
internal fun LazyItemScope.InferenceTaskListLazyItem(
    motion: ListItemMotionSpecs,
    modifier: Modifier = Modifier,
    topSpacing: Dp = 0.dp,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = cardListSoftAnimateItemModifier(
            motion = motion,
            motionSuppress = false,
            base = modifier.fillMaxWidth(),
        ),
    ) {
        if (topSpacing > 0.dp) {
            Spacer(Modifier.height(topSpacing))
        }
        content()
    }
}
