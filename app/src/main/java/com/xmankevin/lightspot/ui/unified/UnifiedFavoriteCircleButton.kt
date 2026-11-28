package com.xmankevin.lightspot.ui.unified
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedChromeProfile

/** 收藏后的金色底。播客卡头和播客全页共用。 */
private val UnifiedFavoriteActiveContainer = Color(0xFFFFD700)

/** 收藏圆钮：收藏后金底白星，未收藏走普通圆钮。 */
@Composable
fun UnifiedFavoriteCircleButton(
    isFavorite: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    chromeProfile: UnifiedChromeProfile = UnifiedChromeProfile.Default,
    cliId: String? = null,
) {
    UnifiedCircleButton(
        onClick = onClick,
        icon = if (isFavorite) Icons.Default.Star else Icons.Outlined.StarBorder,
        modifier = modifier,
        contentDescription = if (isFavorite) "已收藏" else "收藏",
        containerColor = if (isFavorite) UnifiedFavoriteActiveContainer else null,
        iconTint = if (isFavorite) Color.White else null,
        chromeProfile = chromeProfile,
        cliId = cliId,
    )
}
