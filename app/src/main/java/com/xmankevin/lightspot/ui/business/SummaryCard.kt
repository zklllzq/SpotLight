package com.xmankevin.lightspot.ui.business
import com.xmankevin.lightspot.ui.unified.chrome.GradientCardChromeScope
import com.xmankevin.lightspot.ui.unified.icon.UnifiedIcon
import com.xmankevin.lightspot.ui.unified.icon.UnifiedIconSize
import com.xmankevin.lightspot.ui.unified.DisplayText
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import androidx.compose.material3.MaterialTheme
import com.xmankevin.lightspot.ui.unified.UnifiedMenuItem
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import com.xmankevin.lightspot.ui.unified.UnifiedCapsuleButton
import com.xmankevin.lightspot.ui.unified.UnifiedCircleButton
import com.xmankevin.lightspot.ui.unified.rememberPullRefreshSpinDegrees
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedFormFieldChromeHost
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedFormFieldChromeTuning
import com.xmankevin.lightspot.ui.unified.CompactFieldLeadingIconEdgePadding
import com.xmankevin.lightspot.ui.unified.CompactFieldTrailingPadding
import com.xmankevin.lightspot.ui.unified.rememberFocusAddButtonMorphLayout
import com.xmankevin.lightspot.ui.unified.TopBarFilterChipSpacing
import com.xmankevin.lightspot.ui.unified.TopBarHomeSearchRowHeight
import com.xmankevin.lightspot.ui.unified.chrome.rememberGradientCardButtonChrome
import com.xmankevin.lightspot.ui.unified.chrome.GradientCardGlassFieldBackground
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.graphics.SolidColor
import com.xmankevin.lightspot.ui.unified.UnifiedTextFieldInput
import com.xmankevin.lightspot.ui.unified.rememberTextFieldStateFromValue
import com.xmankevin.lightspot.ui.unified.UnifiedMenu
import com.xmankevin.lightspot.util.time.formatDailyDatePickerLabel
import com.xmankevin.lightspot.util.display.DisplayTextKind
import com.xmankevin.lightspot.util.time.todayDateYmd
import kotlinx.coroutines.delay

private val SummaryCardPadding = 16.dp
/** 摘要卡正文区收起态裁剪高度 */
internal val SummaryContentCollapsedHeight = 100.dp
/** 对齐资讯 TAB 顶栏搜索框 [TopBarHomeSearchRowHeight]。 */
internal val SummaryKeywordFieldHeight = TopBarHomeSearchRowHeight
/** 出队后等新正文发布的上限；不是动效时长。 */
private const val SummaryLateResultWaitMs = 1_500L


@Composable
private fun SummaryCardHeader(
    title: String,
    titleIcon: ImageVector,
    showDateSelector: Boolean,
    selectedDateYmd: String?,
    dailyDateOptionsYmd: List<String>,
    onDateYmdSelect: (String) -> Unit,
    trailingContent: @Composable (() -> Unit)?,
    onGenerateClick: () -> Unit,
    isLoading: Boolean,
    isWaiting: Boolean = false,
    generateEnabled: Boolean = true,
    cancelledState: Boolean,
    justFailed: Boolean,
    justCompleted: Boolean,
    onClearFocusAndKeyboard: () -> Unit,
    generateCliId: String? = null,
) {
    val gradientBtn = rememberGradientCardButtonChrome()
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f, fill = false),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            UnifiedIcon(
                titleIcon,
                contentDescription = null,
                tint = Color.White,
                size = UnifiedIconSize.Dp24,
            )
            DisplayText(
                text = title,
                kind = DisplayTextKind.Title,
                style = MaterialTheme.typography.titleMedium,
                color = Color.White
            )
        }
        Row(
            modifier = Modifier.zIndex(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (showDateSelector) {
                var dateMenuExpanded by remember { mutableStateOf(false) }
                Box {
                    UnifiedCapsuleButton(
                        cliId = "home.summary.date",
                        onClick = { onClearFocusAndKeyboard(); dateMenuExpanded = true },
                        icon = Icons.Default.CalendarMonth,
                        text = formatDailyDatePickerLabel(selectedDateYmd ?: todayDateYmd()),
                        containerColor = gradientBtn.containerColor,
                        borderColor = gradientBtn.borderColor,
                        iconTint = gradientBtn.iconTint,
                        textColor = gradientBtn.textColor,
                        useShadow = gradientBtn.useShadow,
                    )
                    val density = LocalDensity.current
                    UnifiedMenu(
                        expanded = dateMenuExpanded,
                        onDismissRequest = { dateMenuExpanded = false },
                        maxHeightDp = 240,
                    ) {
                        dailyDateOptionsYmd.forEach { ymd ->
                            UnifiedMenuItem(
                                text = { DisplayText(formatDailyDatePickerLabel(ymd), kind = DisplayTextKind.Description) },
                                onClick = { onDateYmdSelect(ymd) },
                                cliId = "home.summary.date.option.$ymd",
                            )
                        }
                    }
                }
            }
            if (trailingContent != null) {
                trailingContent.invoke()
            }
            val showWaiting = isWaiting && isLoading && !justCompleted && !justFailed && !cancelledState
            val showGenerating = isLoading && !showWaiting && !justCompleted && !justFailed && !cancelledState
            // 常驻转圈只在等待态挂载，离开等待即停帧（§16.3）
            val waitingRotation: (() -> Float)? = if (showWaiting) {
                val waitingSpin = rememberPullRefreshSpinDegrees()
                val readSpin: () -> Float = { waitingSpin.value }
                readSpin
            } else {
                null
            }
            UnifiedCapsuleButton(
                onClick = onGenerateClick,
                cliId = generateCliId,
                icon = when {
                    cancelledState -> Icons.Default.Close
                    justFailed -> Icons.Default.Error
                    justCompleted -> Icons.Default.Check
                    showWaiting -> Icons.Filled.HourglassTop
                    else -> Icons.Default.AutoAwesome
                },
                text = when {
                    cancelledState -> "已取消"
                    justFailed -> "生成失败"
                    justCompleted -> "已完成"
                    showWaiting -> "等待前序任务"
                    showGenerating -> "生成中⋯"
                    else -> "生成"
                },
                resultText = when {
                    cancelledState -> "已取消"
                    justFailed -> "生成失败"
                    justCompleted -> "已完成"
                    else -> null
                },
                // 收藏摘要等场景需在关键词为空时仍可点击，以便触发 toast 与按钮动效
                enabled = true,
                // waiting：沙漏转圈，禁止 capsule Progress 环
                loading = showGenerating,
                clickableWhenLoading = true,
                loadingText = "生成中⋯",
                iconRotationZ = waitingRotation,
                containerColor = gradientBtn.containerColor,
                borderColor = gradientBtn.borderColor,
                iconTint = gradientBtn.iconTint,
                textColor = gradientBtn.textColor,
                useShadow = gradientBtn.useShadow,
            )
        }
    }
}

@Composable
private fun SummaryCardFooter(
    generatedByOnDevice: Boolean,
    generatedAtSuffix: String?,
    cloudModelDisplayName: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        DisplayText(
            text = if (generatedByOnDevice) "由端侧模型生成" else "由 $cloudModelDisplayName 生成",
            kind = DisplayTextKind.Description,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.7f)
        )
        // 三.7：移除「更新于」时间，仅展示资讯来源日期 / 截止至（绝对日历日格式）。
        generatedAtSuffix?.takeIf { it.isNotBlank() }?.let { suffix ->
            DisplayText(
                text = suffix,
                kind = DisplayTextKind.Description,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.7f)
            )
        }
    }
}

/**
 * 与 [SummaryCard] 外层一致的渐变圆角容器（白字内容区），供首页 AI 分流等复用视觉。
 *
 * @param contentPaddingTop 与 [SummaryCard] 的 contentPaddingTop 对齐：首页摘要区首卡与列表顶栏之间仅保留 LazyColumn 的 16dp 时传 `0.dp`，避免与「每日简报」等页相比多出一层 16dp 顶距。
 */
@Composable
fun SummaryGradientCardShell(
    modifier: Modifier = Modifier,
    contentPaddingTop: Dp = SummaryCardPadding,
    contentPaddingBottom: Dp = SummaryCardPadding,
    content: @Composable ColumnScope.() -> Unit
) {
    // 不用 Material Card clip：按压 chrome 须可穿出卡圆角；圆角仅由渐变背板裁切
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = contentPaddingTop, bottom = contentPaddingBottom),
    ) {
        GradientCardChromeScope(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(SummaryCardPadding),
            content = content,
        )
    }
}

/**
 * 统一摘要卡片：标题 + 生成按钮 + 可选关键词输入 + 内容区展开/收起 + 底部技术提示与时间。
 * 用于首页每日/本周/收藏摘要与资讯页文章摘要。
 */
@Composable
fun SummaryCard(
    title: String,
    titleIcon: ImageVector,
    summaryText: String,
    isLoading: Boolean,
    isWaiting: Boolean = false,
    generatedAtSuffix: String?,
    generatedAt: Long?,
    onGenerateClick: () -> Unit,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    showKeywordField: Boolean = false,
    keywordPlaceholder: String = "",
    keywordValue: String = "",
    onKeywordChange: (String) -> Unit = {},
    onTagSelected: (String) -> Unit = {},
    trailingContent: @Composable (() -> Unit)? = null,
    showDateSelector: Boolean = false,
    selectedDateYmd: String? = null,
    dailyDateOptionsYmd: List<String> = emptyList(),
    onDateYmdSelect: (String) -> Unit = {},
    focusManager: FocusManager = LocalFocusManager.current,
    contentPaddingTop: Dp = SummaryCardPadding,
    /** 上次生成是否失败（用于显示「生成失败」与失败图标） */
    lastRunFailed: Boolean = false,
    generatedByOnDevice: Boolean = false,
    /**
     * 云端生成时底栏展示的模型名（如 `DeepSeek V4 Pro`/`DeepSeek V4 Flash`）。
     * 调用方须通过 [com.xmankevin.lightspot.data.remote.CloudModelResolver] 解析（含用户云侧模型 override）。
     */
    cloudModelDisplayName: String = com.xmankevin.lightspot.data.remote.DeepSeekModel.DISPLAY_V4_PRO,
    /**
     * 打开选择标签面板（AI 分类完成时含主题区，否则只列标签；由宿主决定）。
     * [onPanelClosed] 在确认/取消/遮罩关闭后回调，供钉住「添加」按钮至面板结束。
     */
    onOpenTagPanel: (
        currentKeyword: String,
        onTagPicked: (String) -> Unit,
        onPanelClosed: () -> Unit,
    ) -> Unit = { _, _, _ -> },
    instantHeightCollapseWhenCollapsed: Boolean = false,
    /** 收藏摘要等场景：无主题时禁用生成（加载中仍可点击取消）。 */
    requireKeywordForGenerate: Boolean = false,
    generateCliId: String? = null,
) {
    var keywordFocused by remember { mutableStateOf(false) }
    var justCompleted by remember { mutableStateOf(false) }
    var justFailed by remember { mutableStateOf(false) }
    var cancelledState by remember { mutableStateOf(false) }
    var prevLoading by remember { mutableStateOf(isLoading) }
    var previousGeneratedAt by remember { mutableStateOf(generatedAt) }
    val latestRunFailed by rememberUpdatedState(lastRunFailed)
    val latestGeneratedAt by rememberUpdatedState(generatedAt)
    val latestSummaryText by rememberUpdatedState(summaryText)
    // 出队、取消或没有素材都不等于生成成功；只有本轮发布了新正文才显示完成。
    fun completedNow() = !latestRunFailed && latestGeneratedAt != null &&
        latestGeneratedAt != previousGeneratedAt && latestSummaryText.isNotBlank()
    // 加载刚结束、效果还没跑的这一帧直接按结果显示，不先闪回「生成」。
    val settling = prevLoading && !isLoading && !cancelledState
    LaunchedEffect(isLoading) {
        val stopped = prevLoading && !isLoading && !cancelledState
        if (isLoading) {
            previousGeneratedAt = latestGeneratedAt
            cancelledState = false
            justFailed = false
            justCompleted = false
        }
        if (stopped) {
            justFailed = latestRunFailed
            // 生成时间可能比出队晚一帧发布：短等新正文，不把迟到的完成漏成「生成」。
            justCompleted = completedNow() || (!justFailed && withTimeoutOrNull(SummaryLateResultWaitMs) {
                snapshotFlow { completedNow() }.first { it }
            } == true)
        }
        prevLoading = isLoading
        if (justFailed || justCompleted) {
            delay(3000)
            justFailed = false
            justCompleted = false
        }
    }
    val showFailed = !isLoading && (justFailed || (settling && lastRunFailed))
    val showCompleted = !isLoading && !showFailed && (justCompleted || (settling && completedNow()))
    LaunchedEffect(cancelledState) {
        if (cancelledState) {
            delay(3000)
            cancelledState = false
        }
    }
    val hasContent = summaryText.isNotEmpty()
    val keyboardController = LocalSoftwareKeyboardController.current
    fun clearFocusAndKeyboard() {
        focusManager.clearFocus()
        keyboardController?.hide()
    }
    val generateEnabled = !requireKeywordForGenerate || keywordValue.isNotBlank()
    // 不用 Material Card clip：按压按钮/输入栏须可穿出卡圆角；圆角仅由渐变背板裁切
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = contentPaddingTop, bottom = SummaryCardPadding),
    ) {
        GradientCardChromeScope(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(SummaryCardPadding),
        ) {
                SummaryCardHeader(
                    title = title,
                    titleIcon = titleIcon,
                    showDateSelector = showDateSelector,
                    selectedDateYmd = selectedDateYmd,
                    dailyDateOptionsYmd = dailyDateOptionsYmd,
                    onDateYmdSelect = onDateYmdSelect,
                    trailingContent = trailingContent,
                    onGenerateClick = {
                        clearFocusAndKeyboard()
                        if (isLoading) cancelledState = true
                        onGenerateClick()
                    },
                    isLoading = isLoading,
                    isWaiting = isWaiting,
                    cancelledState = cancelledState,
                    justFailed = showFailed,
                    justCompleted = showCompleted,
                    onClearFocusAndKeyboard = { clearFocusAndKeyboard() },
                    generateEnabled = generateEnabled,
                    generateCliId = generateCliId,
                )
                if (showKeywordField) {
                    Spacer(Modifier.height(12.dp))
                    SummaryKeywordField(
                        keywordValue = keywordValue,
                        onKeywordChange = onKeywordChange,
                        keywordPlaceholder = keywordPlaceholder,
                        keywordFocused = keywordFocused,
                        onKeywordFocusChanged = { keywordFocused = it },
                        onTagSelected = onTagSelected,
                        onOpenTagPanel = onOpenTagPanel
                    )
                }
                Spacer(Modifier.height(12.dp))
                if (hasContent) {
                    SummaryContentArea(
                        summaryText = summaryText,
                        expanded = expanded,
                        onExpandedChange = onExpandedChange,
                        onClearFocusAndKeyboard = { clearFocusAndKeyboard() },
                        instantHeightCollapseWhenCollapsed = instantHeightCollapseWhenCollapsed,
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(SummaryContentCollapsedHeight)
                    )
                }
                Spacer(Modifier.height(10.dp))
                SummaryCardFooter(
                    generatedByOnDevice = generatedByOnDevice,
                    generatedAtSuffix = generatedAtSuffix,
                    cloudModelDisplayName = cloudModelDisplayName,
                )
        }
    }
}

/**
 * 摘要关键词输入框：带焦点动画描边 + 「添加」按钮（拉起选择标签面板）。
 * 从 SummaryCard 拆分以降低单个 Composable lambda 体积。
 */
@Composable
private fun SummaryKeywordField(
    keywordValue: String,
    onKeywordChange: (String) -> Unit,
    keywordPlaceholder: String,
    keywordFocused: Boolean,
    onKeywordFocusChanged: (Boolean) -> Unit,
    onTagSelected: (String) -> Unit,
    onOpenTagPanel: (
        currentKeyword: String,
        onTagPicked: (String) -> Unit,
        onPanelClosed: () -> Unit,
    ) -> Unit = { _, _, _ -> },
) {
    val gradientBtn = rememberGradientCardButtonChrome()
    val keyboardController = LocalSoftwareKeyboardController.current
    val keywordShape = RoundedCornerShape(20.dp)
    val keywordBorderColor by animateColorAsState(
        targetValue = if (keywordFocused) Color.White.copy(alpha = 0.5f) else Color.White.copy(alpha = 0.3f),
        animationSpec = tween(150),
        label = "keywordBorderColor"
    )
    val keywordBorderWidth by animateDpAsState(
        targetValue = if (keywordFocused) 2.dp else 1.dp,
        animationSpec = tween(150),
        label = "keywordBorderWidth"
    )
    // 面板打开期间钉住「添加」：对齐顶栏搜索（点添加不清 focus / 不反向 morph），
    // 且 ModalBottomSheet 夺焦后仍保持按钮可见，避免与面板展开同帧抢动画。
    var holdAddForTagPanel by remember { mutableStateOf(false) }
    val addVisible = keywordFocused || holdAddForTagPanel
    val addActionSize = TopBarHomeSearchRowHeight
    val addActionGap = TopBarFilterChipSpacing
    val addMorph = rememberFocusAddButtonMorphLayout(
        addVisible = addVisible,
        actionSize = addActionSize,
        actionGap = addActionGap,
        label = "summaryKeywordAddMorph",
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(SummaryKeywordFieldHeight),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        ) {
            val keywordInteraction = remember { MutableInteractionSource() }
            UnifiedFormFieldChromeHost(
                interactionSource = keywordInteraction,
                shape = keywordShape,
                modifier = Modifier.matchParentSize(),
                onGradientChrome = true,
                tuning = UnifiedFormFieldChromeTuning,
                background = {
                    GradientCardGlassFieldBackground(
                        shape = keywordShape,
                        borderColor = keywordBorderColor,
                        borderWidth = keywordBorderWidth,
                        modifier = Modifier.matchParentSize(),
                    )
                },
            ) {
            // 内边距 / icon / 字号对齐 [UnifiedFormField] compact：左缘→icon 12.dp、icon→文字 12.dp
            Row(
                modifier = Modifier
                    .matchParentSize()
                    .padding(end = CompactFieldTrailingPadding),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                UnifiedIcon(
                    image = Icons.Default.Tag,
                    contentDescription = null,
                    tint = Color.White,
                    size = UnifiedIconSize.Dp20,
                    modifier = Modifier.padding(
                        start = CompactFieldLeadingIconEdgePadding,
                        end = CompactFieldLeadingIconEdgePadding,
                    ),
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.CenterStart,
                ) {
            if (keywordValue.isEmpty()) {
                DisplayText(
                    text = keywordPlaceholder,
                    kind = DisplayTextKind.Description,
                    color = Color.White,
                    style = MaterialTheme.typography.bodyLarge
                )
            }
            // 使用 TextFieldValue 以在外部更新（如点击标签填入）后保持光标在末尾，避免光标错误回到最前
            var fieldState by remember { mutableStateOf(TextFieldValue(keywordValue, TextRange(keywordValue.length))) }
            if (keywordValue != fieldState.text) {
                fieldState = TextFieldValue(keywordValue, TextRange(keywordValue.length))
            }
            UnifiedTextFieldInput(
                state = rememberTextFieldStateFromValue(fieldState) {
                    fieldState = it
                    onKeywordChange(it.text)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight()
                    .onFocusChanged { onKeywordFocusChanged(it.isFocused) },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = Color.White),
                cursorBrush = SolidColor(Color.White),
                interactionSource = keywordInteraction,
                decorationBox = { innerTextField ->
                    innerTextField()
                },
            )
                }
            }
            }
        }
        Spacer(Modifier.width(addMorph.leadingGap))
        Box(
            modifier = Modifier
                .width(addMorph.slotWidth)
                .height(addActionSize)
                // morph 滑入时裁切；完全展开后不裁，避免按压缩放/位移被边界切掉
                .then(
                    if (addMorph.layoutProgress < 0.999f) Modifier.clipToBounds()
                    else Modifier.graphicsLayer { clip = false },
                ),
        ) {
            if (addMorph.layoutProgress > 0f) {
                Box(
                    modifier = Modifier
                        .size(addActionSize)
                        .graphicsLayer {
                            alpha = addMorph.buttonAlpha
                            translationX = addMorph.buttonOffsetXPx
                        },
                ) {
                UnifiedCircleButton(
                    cliId = "home.summary.tags",
                    onClick = {
                        // 对齐顶栏搜索 Add：只收键盘，不清 focus，避免 morph 反向与面板同帧抢动画
                        keyboardController?.hide()
                        holdAddForTagPanel = true
                        onOpenTagPanel(
                            keywordValue,
                            { tag -> onTagSelected(tag) },
                            { holdAddForTagPanel = false },
                        )
                    },
                    icon = Icons.Default.Add,
                    contentDescription = "选择标签",
                    containerColor = gradientBtn.containerColor,
                    borderColor = gradientBtn.borderColor,
                    iconTint = gradientBtn.iconTint,
                    useShadow = gradientBtn.useShadow
                )
                }
            }
        }
    }
}
