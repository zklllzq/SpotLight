package com.xmankevin.lightspot.ui.business.feed

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState

/**
 * 页面级集合（收藏 / 已读 / AI 洞察 / 播客 / 不感兴趣条目…）按单张卡的 [key] 取值：
 * 集合整体变化时，只有这张卡取到的结果真的变了才重组，列表不随一条数据变化整批重组。
 * 页面须把集合保持为 [State] 传入，不得在页面组合阶段读出整份集合。
 */
@Composable
internal fun <S, R> State<S>.rememberSelected(key: Any, select: (S) -> R): R {
    val selectLatest = rememberUpdatedState(select)
    val selected by remember(this, key) { derivedStateOf { selectLatest.value(value) } }
    return selected
}
