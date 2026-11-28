package com.xmankevin.lightspot.ui.unified

import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * 独立可复制文本作用域：每个列表项 / 卡片内的文案各自一份 [SelectionContainer]，
 * 使选区手柄与 registrar 随该项一起进入、离开组合。
 *
 * **禁止**包住 `LazyColumn` / `LazyRow`：子项回收后 `SelectionManager` 会按已失效的
 * selectableId 查表并抛 `NoSuchElementException`（release 1.4.7.16 文章页拖动手柄闪退）。
 */
@Composable
fun SelectableCopyText(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    SelectionContainer(modifier = modifier, content = content)
}
