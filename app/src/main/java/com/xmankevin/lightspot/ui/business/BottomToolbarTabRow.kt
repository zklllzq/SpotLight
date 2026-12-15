package com.xmankevin.lightspot.ui.business

import androidx.compose.foundation.background
import com.xmankevin.lightspot.ui.unified.icon.UnifiedIcon
import com.xmankevin.lightspot.ui.unified.icon.UnifiedIconSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xmankevin.lightspot.ui.unified.AdaptiveTabLabel
import com.xmankevin.lightspot.ui.unified.BottomCapsuleIslandHeight
import com.xmankevin.lightspot.ui.unified.BottomToolbarCapsuleContentHeight
import com.xmankevin.lightspot.ui.unified.BottomToolbarMaxTabWidth
import com.xmankevin.lightspot.ui.unified.BottomToolbarMinTabWidth
import com.xmankevin.lightspot.ui.unified.UnifiedBottomCapsuleBarHitZoneSlot
import com.xmankevin.lightspot.ui.unified.adaptiveTabSelectedColor
import com.xmankevin.lightspot.ui.unified.LocalBottomCapsulePlateStore
import com.xmankevin.lightspot.ui.unified.bottomTabSelectionAmount
import com.xmankevin.lightspot.ui.unified.rememberAdaptiveTabItemColors
import com.xmankevin.lightspot.cli.CliProductSurface
import com.xmankevin.lightspot.cli.cliHit
import com.xmankevin.lightspot.ui.unified.chrome.unifiedInteractiveChromeHitZonePreviewed
import com.xmankevin.lightspot.ui.unified.UnifiedTabBarItem

/** 首页 / 横竖屏 TAB 底栏业务项。 */

data class BottomToolbarItem(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val route: String? = null,
    /** 未读数；大于 0 时在图标右上角显示微信式数字角标（≥100 显示为 99+）。 */
    val badgeCount: Int = 0,
)

fun BottomToolbarItem.toUnifiedTabBarItem(): UnifiedTabBarItem = UnifiedTabBarItem(
    label = label,
    selectedIcon = selectedIcon,
    unselectedIcon = unselectedIcon,
    route = route,
    badgeCount = badgeCount,
)

val DefaultBottomToolbarItems = listOf(
    BottomToolbarItem(
        label = "聚光",
        selectedIcon = Icons.Filled.Highlight,
        unselectedIcon = Icons.Outlined.Highlight,
        route = "home",
    ),
    BottomToolbarItem(
        label = "听见",
        selectedIcon = Icons.HearFilled,
        unselectedIcon = Icons.HearOutline,
        route = "podcast",
    ),
    BottomToolbarItem(
        label = "书房",
        selectedIcon = Icons.StudyFilled,
        unselectedIcon = Icons.StudyOutline,
        route = "settings",
    ),
)

/** [UnifiedBottomCapsuleBar] 内 TAB 切换业务内容（等分槽位）；选中态跟底板滑块位置走。 */
@Composable
fun RowScope.BottomToolbarTabRow(
    items: List<BottomToolbarItem>,
    onItemSelected: (Int) -> Unit,
) {
    items.forEachIndexed { index, item ->
        val selectionAmount = bottomTabSelectionAmount(
            LocalBottomCapsulePlateStore.current.dragIndex,
            index,
        )
        val isSelected = selectionAmount >= 0.5f
        val hitZoneKey = "bottom_tab_$index"
        val isPreviewed = unifiedInteractiveChromeHitZonePreviewed(hitZoneKey)
        val cliId = item.route?.let { CliProductSurface.tabRoutes[it] }
        UnifiedBottomCapsuleBarHitZoneSlot(
            hitZoneKey = hitZoneKey,
            onActivate = { onItemSelected(index) },
            modifier = Modifier
                .weight(1f)
                .widthIn(
                    min = BottomToolbarMinTabWidth,
                    max = BottomToolbarMaxTabWidth,
                )
                .height(BottomToolbarCapsuleContentHeight)
                .testTag(hitZoneKey)
                .then(if (cliId != null) Modifier.cliHit(cliId, layer = "bar") else Modifier),
        ) {
            Column(
                modifier = Modifier.fillMaxHeight(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
            ) {
                val tabColors = rememberAdaptiveTabItemColors(
                    isSelected = isSelected,
                    isPreviewed = isPreviewed && selectionAmount <= 0.001f,
                    selectionAmount = selectionAmount,
                )
                Box(
                    modifier = Modifier.size(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    UnifiedIcon(
                        image = if (isSelected) item.selectedIcon else item.unselectedIcon,
                        contentDescription = item.label,
                        tint = tabColors.iconTint,
                        size = UnifiedIconSize.Dp24,
                    )
                    if (item.badgeCount > 0) {
                        BottomToolbarUnreadBadge(
                            count = item.badgeCount,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .offset(x = 6.dp, y = (-3).dp),
                        )
                    }
                }
                AdaptiveTabLabel(
                    text = item.label,
                    isSelected = isSelected,
                    isPreviewed = isPreviewed,
                    color = tabColors.textColor,
                    lockWeightForAlignment = true,
                )
            }
        }
    }
}

/** 隐藏染色行：无热区、无角标，供岛 CombinedBackdrop 采样。 */
@Composable
fun RowScope.BottomToolbarTabTintRow(
    items: List<BottomToolbarItem>,
) {
    items.forEach { item ->
        Column(
            modifier = Modifier
                .weight(1f)
                .widthIn(
                    min = BottomToolbarMinTabWidth,
                    max = BottomToolbarMaxTabWidth,
                )
                .height(BottomCapsuleIslandHeight),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
        ) {
            UnifiedIcon(
                image = item.selectedIcon,
                contentDescription = null,
                tint = adaptiveTabSelectedColor(),
                size = UnifiedIconSize.Dp24,
            )
            AdaptiveTabLabel(
                text = item.label,
                isSelected = true,
                isPreviewed = false,
                color = adaptiveTabSelectedColor(),
                lockWeightForAlignment = true,
            )
        }
    }
}

@Composable
private fun BottomToolbarUnreadBadge(
    count: Int,
    modifier: Modifier = Modifier,
) {
    val label = if (count > 99) "99+" else count.toString()
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 18.dp, minHeight = 18.dp)
            .clip(RoundedCornerShape(50))
            .background(Color(0xFFFA5151)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = Color.White,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
            ),
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
        )
    }
}
