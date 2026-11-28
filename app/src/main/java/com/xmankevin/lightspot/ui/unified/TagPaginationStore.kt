package com.xmankevin.lightspot.ui.unified

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * 标签分页同步：关注主题设置页与添加标签面板共用同一套分页结果，避免分页不一致与重复计算。
 * 关注主题页在计算 tagPages 后写入；PagedFlowTagLayout（面板侧）优先读缓存并用 [referenceContentWidthPx] 参与计算。
 */
object TagPaginationStore {
    var referenceContentWidthPx by mutableFloatStateOf(0f)
    var cachedPages by mutableStateOf<List<List<String>>?>(null)
    var cachedTags by mutableStateOf<List<String>?>(null)
}
