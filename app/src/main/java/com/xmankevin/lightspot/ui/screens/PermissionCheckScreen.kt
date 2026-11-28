package com.xmankevin.lightspot.ui.screens

import android.content.Intent
import com.xmankevin.lightspot.ui.unified.icon.UnifiedIcon
import com.xmankevin.lightspot.ui.unified.icon.UnifiedIconSize
import com.xmankevin.lightspot.ui.unified.DisplayText
import com.xmankevin.lightspot.util.display.DisplayTextKind
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.ScrollState
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.xmankevin.lightspot.util.platform.BatteryOptimizationHelper
import com.xmankevin.lightspot.util.platform.ColorOsHansExemptionHelper
import com.xmankevin.lightspot.util.platform.LiveUpdatePermissionHelper
import com.xmankevin.lightspot.ui.unified.SettingsSubpageScaffold
import com.xmankevin.lightspot.ui.unified.UnifiedCard
import com.xmankevin.lightspot.ui.unified.UnifiedCardGroupPosition
import com.xmankevin.lightspot.ui.unified.UnifiedCardRow
import com.xmankevin.lightspot.ui.unified.UnifiedCapsuleButton
import com.xmankevin.lightspot.ui.unified.UnifiedSectionLabel

/**
 * 权限检查设置页：展示应用所需权限及当前状态；未授权项卡片右侧提供「前往设置」跳转对应权限设置页。
 */
@Composable
fun PermissionCheckScreen(
    onBack: () -> Unit,
    scrollState: ScrollState,
) {
    val context = LocalContext.current
    val resolvedScrollState = scrollState
    var batteryOptGranted by remember {
        mutableStateOf(BatteryOptimizationHelper.isIgnoringBatteryOptimizations(context))
    }
    var notificationGranted by remember {
        mutableStateOf(LiveUpdatePermissionHelper.isPostNotificationsGranted(context))
    }
    var liveUpdateGranted by remember {
        mutableStateOf(LiveUpdatePermissionHelper.isPromotedNotificationsGranted(context))
    }
    fun refreshRuntimePermissions() {
        notificationGranted = LiveUpdatePermissionHelper.isPostNotificationsGranted(context)
        liveUpdateGranted = LiveUpdatePermissionHelper.isPromotedNotificationsGranted(context)
        batteryOptGranted = BatteryOptimizationHelper.isIgnoringBatteryOptimizations(context)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        refreshRuntimePermissions()
    }
    // v14810 bug4：权限弹窗回调广播 → 立即重读（不等下一次 ON_RESUME）
    val permissionChangedTick by LiveUpdatePermissionHelper.permissionStatesChanged.collectAsStateWithLifecycle()
    LaunchedEffect(permissionChangedTick) {
        refreshRuntimePermissions()
    }

    SettingsSubpageScaffold(
        title = "权限检查",
        onBack = onBack,
        scrollState = resolvedScrollState,
        backToTopCliId = "list.top.permission_check",
    ) {
        UnifiedSectionLabel(
            text = "权限状态",
            modifier = Modifier.fillMaxWidth().padding(start = 8.dp)
        )
        val openAppNotificationSettings: () -> Unit = {
            val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
            context.startActivity(intent)
        }
        // 通知（Android 13+ 需运行时授权）
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            PermissionItem(
                label = "通知",
                description = "播客播放、推理任务等需在通知栏显示",
                granted = notificationGranted,
                groupPosition = UnifiedCardGroupPosition.First,
                onGoToSettings = if (!notificationGranted) openAppNotificationSettings else null,
            )
        }
        if (LiveUpdatePermissionHelper.supportsPromotedNotifications()) {
            PermissionItem(
                label = "Live Update",
                description = if (liveUpdateGranted) {
                    "推理进行中时在状态栏与锁屏显示实时进度（Android 16+）"
                } else {
                    "实时活动由系统「流体云/实时活动」开关控制：在通知设置中找到本应用并打开对应开关"
                },
                granted = liveUpdateGranted,
                groupPosition = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    UnifiedCardGroupPosition.Middle
                } else {
                    UnifiedCardGroupPosition.First
                },
                onGoToSettings = if (!liveUpdateGranted) {
                    {
                        // 先直达（含 OEM 流体云入口的通知设置页），不可达回落应用通知设置
                        if (!LiveUpdatePermissionHelper.openPromotedNotificationSettings(context)) {
                            openAppNotificationSettings()
                        }
                    }
                } else null,
            )
        }
        // 悬浮窗（用于后台保活 1 像素 overlay 等）
        val overlayGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Settings.canDrawOverlays(context)
        } else {
            true
        }
        PermissionItem(
            label = "悬浮窗",
            description = "后台保活与部分功能需要",
            granted = overlayGranted,
            groupPosition = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
                UnifiedCardGroupPosition.Middle else UnifiedCardGroupPosition.First,
            onGoToSettings = if (!overlayGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                {
                    val intent = Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:${context.packageName}")
                    )
                    context.startActivity(intent)
                }
            } else null
        )
        PermissionItem(
            label = "网络",
            description = "拉取资讯、云端推理等",
            granted = true,
            groupPosition = UnifiedCardGroupPosition.Middle,
            onGoToSettings = null
        )
        PermissionItem(
            label = "前台服务与媒体播放",
            description = "播客后台播放、推理任务保活",
            granted = true,
            groupPosition = UnifiedCardGroupPosition.Middle,
            onGoToSettings = null
        )
        PermissionItem(
            label = "电池白名单",
            description = "息屏后继续后台预向量化；未加入时系统会冻结后台任务（会增加耗电与发热）。挡不住 ColorOS Hans。",
            granted = batteryOptGranted,
            groupPosition = UnifiedCardGroupPosition.Middle,
            onGoToSettings = if (!batteryOptGranted) {
                { BatteryOptimizationHelper.requestIgnoreBatteryOptimizations(context) }
            } else null,
        )
        UnifiedCard(onClick = { }, groupPosition = UnifiedCardGroupPosition.Last) {
            Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                DisplayText(
                    text = "ColorOS 应用启动",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                DisplayText(
                    text = "点按钮打开系统设置搜索，找到本应用后打开对应开关。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    UnifiedCapsuleButton(
                        onClick = { ColorOsHansExemptionHelper.openStartupManager(context) },
                        icon = Icons.Default.Settings,
                        text = "搜索自启动",
                        cliId = "settings.permission.startup",
                    )
                    UnifiedCapsuleButton(
                        onClick = { ColorOsHansExemptionHelper.openAssociateStartManager(context) },
                        icon = Icons.Default.Settings,
                        text = "搜索关联启动",
                        cliId = "settings.permission.associate",
                    )
                    UnifiedCapsuleButton(
                        onClick = { ColorOsHansExemptionHelper.openBatteryUnrestricted(context) },
                        icon = Icons.Default.Settings,
                        text = "耗电管理",
                        cliId = "settings.permission.battery",
                    )
                }
            }
        }
    }
}

@Composable
private fun PermissionItem(
    label: String,
    description: String,
    granted: Boolean,
    groupPosition: UnifiedCardGroupPosition,
    onGoToSettings: (() -> Unit)? = null,
) {
    UnifiedCard(onClick = { }, groupPosition = groupPosition) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            UnifiedCardRow(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                leading = {
                    Column {
                        DisplayText(
                            text = label,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        DisplayText(
                            text = description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                },
                trailing = {
                    when {
                        granted -> Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            UnifiedIcon(
                                image = Icons.Default.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                size = UnifiedIconSize.Dp20,
                            )
                            DisplayText(
                                text = "已授权",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        onGoToSettings != null -> UnifiedCapsuleButton(
                            onClick = onGoToSettings,
                            icon = Icons.Default.Settings,
                            text = "前往设置",
                            cliId = "settings.permission.system",
                        )
                    }
                },
            )
        }
    }
}
