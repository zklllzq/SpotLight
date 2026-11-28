package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.ui.unified.DisplayText
import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.xmankevin.lightspot.data.prefs.ArticleAutoCacheMode
import com.xmankevin.lightspot.data.article.autocache.ArticleContentAutoCache
import com.xmankevin.lightspot.ui.adaptive.LocalAdaptiveInfo
import com.xmankevin.lightspot.ui.adaptive.shouldShowCandybarLandscapeSwitch
import com.xmankevin.lightspot.ui.adaptive.shortestWindowDpOf
import com.xmankevin.lightspot.ui.unified.SettingsSubpageLazyScaffold
import com.xmankevin.lightspot.ui.unified.UnifiedCard
import com.xmankevin.lightspot.ui.unified.UnifiedCardGroupPosition
import com.xmankevin.lightspot.ui.unified.UnifiedCardTextToTrailingSpacing
import com.xmankevin.lightspot.ui.unified.UnifiedMenuSettingRow
import com.xmankevin.lightspot.ui.unified.UnifiedMenu
import com.xmankevin.lightspot.ui.unified.UnifiedMenuItem
import com.xmankevin.lightspot.ui.unified.UnifiedSectionLabelItem
import com.xmankevin.lightspot.ui.unified.UnifiedSectionLabelSpacerItem
import com.xmankevin.lightspot.ui.unified.UnifiedSwitch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun articleAutoCacheModeLabel(mode: ArticleAutoCacheMode): String = when (mode) {
    ArticleAutoCacheMode.OFF -> "关"
    ArticleAutoCacheMode.WLAN_ONLY -> "仅 WLAN"
    ArticleAutoCacheMode.ALWAYS -> "始终"
}

@Composable
fun MoreSettingsScreen(
    onBack: () -> Unit,
    listState: LazyListState,
    viewModel: MoreSettingsViewModel = viewModel(factory = MoreSettingsViewModel.Factory()),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val mode by viewModel.articleAutoCacheMode.collectAsStateWithLifecycle()
    var menuExpanded by remember { mutableStateOf(false) }

    val hdrDisplayEnabled by viewModel.hdrDisplayEnabled.collectAsStateWithLifecycle()
    val forceCandybarLandscapeUi by viewModel.forceCandybarLandscapeUi.collectAsStateWithLifecycle()
    // D11：非 HDR capable 设备 HDR 开关置灰 + 副标题说明
    val isHdrCapable = remember { viewModel.isHdrCapable }
    val adaptiveInfo = LocalAdaptiveInfo.current
    val configuration = LocalConfiguration.current
    val showCandybarLandscapeSwitch = shouldShowCandybarLandscapeSwitch(
        shortestWindowDp = adaptiveInfo?.shortestWindowDp ?: shortestWindowDpOf(configuration),
        isHingeSeparating = adaptiveInfo?.isHingeSeparating == true,
    )
    val showHdrCard = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    val showInterfaceDisplayGroup = showHdrCard || showCandybarLandscapeSwitch

    fun applyMode(m: ArticleAutoCacheMode) {
        menuExpanded = false
        viewModel.setArticleAutoCacheMode(m) {
            if (m != ArticleAutoCacheMode.OFF) {
                scope.launch {
                    val items = withContext(Dispatchers.IO) {
                        viewModel.getCachedFeedItems()
                    }
                    ArticleContentAutoCache.schedule(
                        context.applicationContext,
                        items,
                        reason = "feed_cache_mode",
                        force = true,
                    )
                }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
    SettingsSubpageLazyScaffold(
        title = "更多设置",
        onBack = onBack,
        listState = listState,
        backToTopCliId = "list.top.more_settings",
        listModifier = Modifier.clickable(
            indication = null,
            interactionSource = remember { MutableInteractionSource() }
        ) {
            focusManager.clearFocus()
            menuExpanded = false
        },
    ) {
        item(key = "auto_cache_section") {
            UnifiedSectionLabelItem(
                text = "自动缓存",
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item(key = "auto_cache_card") {
            UnifiedMenuSettingRow(
                label = "自动缓存文章内容",
                selectedText = articleAutoCacheModeLabel(mode),
                description = "按发布时间优先预缓存近 7 天内资讯的正文与图片等资源；可在关 / 仅 WLAN / 始终（含蜂窝）之间切换。",
                onCardClick = { menuExpanded = true },
                groupPosition = UnifiedCardGroupPosition.Single,
                cliId = "settings.more.auto_cache",
            ) {
                UnifiedMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                ) {
                    UnifiedMenuItem(
                        text = { DisplayText("关") },
                        onClick = { applyMode(ArticleAutoCacheMode.OFF) },
                        selected = mode == ArticleAutoCacheMode.OFF,
                        cliId = "settings.more.auto_cache.option.OFF",
                    )
                    UnifiedMenuItem(
                        text = { DisplayText("仅 WLAN") },
                        onClick = { applyMode(ArticleAutoCacheMode.WLAN_ONLY) },
                        selected = mode == ArticleAutoCacheMode.WLAN_ONLY,
                        cliId = "settings.more.auto_cache.option.WLAN_ONLY",
                    )
                    UnifiedMenuItem(
                        text = { DisplayText("始终") },
                        onClick = { applyMode(ArticleAutoCacheMode.ALWAYS) },
                        selected = mode == ArticleAutoCacheMode.ALWAYS,
                        cliId = "settings.more.auto_cache.option.ALWAYS",
                    )
                }
            }
        }

        // v14810 优化7：「界面显示」组（HDR + 直板机横屏）；横屏开关 release 同样生效
        // 平板 / 折叠大屏默认已是父子级，不显示直板机横屏开关
        if (showInterfaceDisplayGroup) {
            item(key = "interface_display_spacer") {
                UnifiedSectionLabelSpacerItem(modifier = Modifier.fillMaxWidth())
            }
            item(key = "interface_display_section") {
                UnifiedSectionLabelItem(
                    text = "界面显示",
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (showHdrCard) {
            item(key = "hdr_display_switch_card") {
                UnifiedCard(
                    onClick = {},
                    groupPosition = if (showCandybarLandscapeSwitch) {
                        UnifiedCardGroupPosition.First
                    } else {
                        UnifiedCardGroupPosition.Single
                    },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            DisplayText(
                                text = "HDR 显示",
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (isHdrCapable) MaterialTheme.colorScheme.onSurface
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.size(4.dp))
                            DisplayText(
                                text = if (isHdrCapable)
                                    "开启后图片/视频/按压光晕以 HDR 显示，关闭则全部回落 SDR 以省电。"
                                else "本设备不支持 HDR 显示，开关不可用。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.size(UnifiedCardTextToTrailingSpacing))
                        UnifiedSwitch(
                            checked = hdrDisplayEnabled && isHdrCapable,
                            enabled = isHdrCapable,
                            onCheckedChange = { enabled ->
                                viewModel.setHdrDisplayEnabled(enabled)
                            },
                            cliId = "settings.more.hdr",
                        )
                    }
                }
            }
        }
        // 直板机横屏开关（v14810 优化7：release 生效；HDR 卡在同组上方）
            if (showCandybarLandscapeSwitch) {
            item(key = "force_candybar_landscape_card") {
            UnifiedCard(
                onClick = {},
                groupPosition = if (showHdrCard) {
                    UnifiedCardGroupPosition.Last
                } else {
                    UnifiedCardGroupPosition.Single
                },
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        DisplayText(
                            text = "直板机横屏分栏",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.size(4.dp))
                        DisplayText(
                            text = "打开后可旋转；仅横屏走父子级，竖屏保持单栏。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.size(UnifiedCardTextToTrailingSpacing))
                    UnifiedSwitch(
                        checked = forceCandybarLandscapeUi,
                        onCheckedChange = { enabled ->
                            viewModel.setForceCandybarLandscapeUi(enabled)
                        },
                        cliId = "settings.more.candybar",
                    )
                }
            }
        }
        }
        }

    }
    }
}
