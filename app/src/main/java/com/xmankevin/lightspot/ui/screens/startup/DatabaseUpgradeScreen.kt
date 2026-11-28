package com.xmankevin.lightspot.ui.screens.startup

import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.R
import com.xmankevin.lightspot.core.migration.ColdStartMigrationFailurePolicy
import com.xmankevin.lightspot.core.migration.MigrationPublicUi
import com.xmankevin.lightspot.core.migration.MigrationRunningUserMessage
import com.xmankevin.lightspot.ui.business.UnifiedResourceImage
import com.xmankevin.lightspot.ui.unified.DisplayText
import com.xmankevin.lightspot.ui.unified.UnifiedCapsuleButton
import com.xmankevin.lightspot.util.display.DisplayTextKind
/**
 * 仅在确有数据库升级任务或升级失败时展示。普通冷启动不组此页，由品牌启动页接到首页；
 * 本页首帧后品牌启动页淡出露出本页。
 * Debug 更多设置可用假数据预览同款布局，不跑迁移。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DatabaseUpgradeScreen(
    ui: MigrationPublicUi,
    onRetry: () -> Unit,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
    onUpgradeChromeFirstFrame: (() -> Unit)? = null,
    contentAlpha: Float = 1f,
    scrimAlpha: Float = 1f,
) {
    val bg = MaterialTheme.colorScheme.background
    val onBg = MaterialTheme.colorScheme.onBackground
    LaunchedEffect(Unit) {
        androidx.compose.runtime.withFrameNanos { }
        androidx.compose.runtime.withFrameNanos { }
        onUpgradeChromeFirstFrame?.invoke()
    }
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = scrimAlpha }
                .background(bg),
        )
        val context = LocalContext.current
        val reduceMotion = remember(context) {
            ColdStartAccessibilityPolicy.isReduceMotion(
                Settings.Global.getFloat(
                    context.contentResolver,
                    Settings.Global.ANIMATOR_DURATION_SCALE,
                    1f,
                ),
            )
        }
        var announcedPhase by remember { mutableStateOf<String?>(null) }
        var liveAnnounce by remember { mutableStateOf("") }
        val phaseLabel = if (ui.failed) {
            ui.message.ifBlank {
                ColdStartMigrationFailurePolicy.headline(ui.failureKind)
            }
        } else {
            ui.message.ifBlank { MigrationRunningUserMessage }
        }
        val failureDetail = if (ui.failed) {
            ui.detail.ifBlank {
                ColdStartMigrationFailurePolicy.detail(ui.message, ui.failureKind).orEmpty()
            }.takeIf { it.isNotBlank() && it != phaseLabel }
        } else {
            null
        }
        val errorFocus = remember { FocusRequester() }
        LaunchedEffect(ui.phase, phaseLabel, ui.failed) {
            if (ColdStartAccessibilityPolicy.shouldLiveAnnouncePhase(announcedPhase, phaseLabel)) {
                announcedPhase = phaseLabel
                liveAnnounce = ColdStartAccessibilityPolicy.liveAnnouncement(phaseLabel)
            }
        }
        LaunchedEffect(ui.failed, ui.message) {
            if (ui.failed && ui.message.isNotBlank()) {
                runCatching { errorFocus.requestFocus() }
            }
        }
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = contentAlpha },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = maxHeight)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                UnifiedResourceImage(
                    resId = R.mipmap.ic_launcher_round,
                    contentDescription = ColdStartAccessibilityPolicy.BRAND_CONTENT_DESCRIPTION,
                    modifier = Modifier.size(96.dp),
                )
                Spacer(Modifier.height(24.dp))
                CompositionLocalProvider(LocalContentColor provides onBg) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(0.dp)
                            .semantics {
                                liveRegion = LiveRegionMode.Polite
                                contentDescription = liveAnnounce
                            },
                    )
                    if (ui.failed) {
                        DisplayText(
                            text = phaseLabel,
                            kind = DisplayTextKind.Body,
                            color = onBg,
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(errorFocus)
                                .focusable(),
                        )
                        if (failureDetail != null) {
                            DisplayText(
                                text = failureDetail,
                                kind = DisplayTextKind.Body,
                                color = onBg,
                                textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    } else {
                        DisplayText(
                            text = phaseLabel,
                            kind = DisplayTextKind.Body,
                            color = onBg,
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (ui.totalUnits > 0) {
                        DisplayText(
                            text = ColdStartAccessibilityPolicy.quantityLabel(ui.completedUnits, ui.totalUnits),
                            kind = DisplayTextKind.Body,
                            color = onBg,
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (reduceMotion) {
                        val track = MaterialTheme.colorScheme.surfaceVariant
                        val bar = MaterialTheme.colorScheme.primary
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .background(track)
                                .semantics {
                                    contentDescription = ColdStartAccessibilityPolicy.progressBarDescription(ui.percent)
                                },
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(ui.percent.coerceIn(0, 100) / 100f)
                                    .height(4.dp)
                                    .background(bar),
                            )
                        }
                    } else {
                        LinearProgressIndicator(
                            progress = { ui.percent / 100f },
                            modifier = Modifier
                                .fillMaxWidth()
                                .semantics {
                                    contentDescription = ColdStartAccessibilityPolicy.progressBarDescription(ui.percent)
                                },
                        )
                    }
                    DisplayText(
                        text = "${ui.percent}%",
                        kind = DisplayTextKind.Raw,
                        color = onBg,
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clearAndSetSemantics { },
                    )
                }
                }
                if (ui.failed) {
                    Spacer(Modifier.height(16.dp))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier.defaultMinSize(
                                minWidth = ColdStartAccessibilityPolicy.MIN_ACTION_SIZE_DP.dp,
                                minHeight = ColdStartAccessibilityPolicy.MIN_ACTION_SIZE_DP.dp,
                            ),
                            contentAlignment = Alignment.Center,
                        ) {
                            UnifiedCapsuleButton(
                                onClick = onExit,
                                text = "退出",
                                icon = Icons.Default.Close,
                            )
                        }
                        if (ui.canRetry) {
                            Box(
                                modifier = Modifier.defaultMinSize(
                                    minWidth = ColdStartAccessibilityPolicy.MIN_ACTION_SIZE_DP.dp,
                                    minHeight = ColdStartAccessibilityPolicy.MIN_ACTION_SIZE_DP.dp,
                                ),
                                contentAlignment = Alignment.Center,
                            ) {
                                UnifiedCapsuleButton(
                                    onClick = onRetry,
                                    text = "重试",
                                    icon = Icons.Default.Refresh,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
