package com.xmankevin.lightspot.ui.business

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.xmankevin.lightspot.ui.unified.BottomCapsuleIslandMode
import com.xmankevin.lightspot.ui.unified.UnifiedBottomCapsuleBar

/** 首页 TAB 底栏：统一胶囊视觉 + TAB 业务内容。 */
@Composable
fun BottomToolbarNavBar(
    items: List<BottomToolbarItem>,
    selectedIndex: Int,
    onItemSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    leadingSibling: (@Composable () -> Unit)? = null,
    ) {
    UnifiedBottomCapsuleBar(
        slotCount = items.size,
        modifier = modifier,
        leadingSibling = leadingSibling,
        islandMode = BottomCapsuleIslandMode.Persistent,
        selectedSlotIndex = selectedIndex,
        hiddenTintContent = {
            BottomToolbarTabTintRow(items = items)
        },
        onIslandSlotActivated = onItemSelected,
        islandSlotKeys = items.indices.map { "bottom_tab_$it" },
    ) {
        BottomToolbarTabRow(
            items = items,
            selectedIndex = selectedIndex,
            onItemSelected = onItemSelected,
        )
    }
}

