package com.xmankevin.lightspot.ui.screens.debug

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.ui.unified.DisplayText
import com.xmankevin.lightspot.ui.unified.chrome.HdrVerificationPressGlowChromeTuning
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeHost
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeProfile
import com.xmankevin.lightspot.ui.unified.chrome.rememberUnifiedInteractiveChromeState
/**
 * 遗留测试条：与验证页一致，走 [UnifiedInteractiveChromeHost] + PressGlow，禁止直调 HdrGlow Surface。
 * 全屏看图必须走 [com.xmankevin.lightspot.data.article.ArticleFullscreenGalleryCoordinator]，禁止本文件再挂裸 AsyncImage。
 */
@Composable
fun HdrGlowTestBar(
    pressing: Boolean,
    onPressChange: (pressing: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    @Suppress("UNUSED_PARAMETER")
    val ignoredPressing = pressing
    @Suppress("UNUSED_PARAMETER")
    val ignoredOnPressChange = onPressChange
    val chromeState = rememberUnifiedInteractiveChromeState()
    val active = chromeState.isFingerDown || chromeState.releaseAnimProgress >= 0f
    UnifiedInteractiveChromeHost(
        profile = UnifiedInteractiveChromeProfile.FrostedPanel,
        enabled = true,
        onClick = {},
        modifier = modifier
            .fillMaxWidth()
            .height(72.dp)
            .background(
                if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                else MaterialTheme.colorScheme.surfaceVariant,
                RoundedCornerShape(16.dp),
            ),
        shape = RectangleShape,
        tuning = HdrVerificationPressGlowChromeTuning,
        state = chromeState,
        transformEnabled = false,
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            DisplayText(
                text = if (active) "按压中⋯（观察本卡 HDR 白光晕）" else "长按此处测试按压光晕",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}
