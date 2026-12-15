package com.xmankevin.lightspot.ui.unified
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.TextFieldColors
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.ui.unified.display.displayCopyForUi
import com.xmankevin.lightspot.util.display.DisplayTextKind
import com.xmankevin.lightspot.ui.unified.chrome.frostedChromeBarColor
import com.xmankevin.lightspot.ui.unified.chrome.unifiedButtonScrimAlpha
import com.xmankevin.lightspot.ui.unified.chrome.unifiedInteractiveChromeBorderColor
import com.xmankevin.lightspot.ui.unified.chrome.unifiedTopBarSelectableFrostedBarColor
import com.xmankevin.lightspot.ui.unified.glass.LocalOverlayChromeHost
import com.xmankevin.lightspot.ui.unified.observe.unifiedHitIf
/**
 * 把 inner TextField 测成文字区全宽，使点按空白处也能落光标、拖选能覆盖整段。
 * wrap-content 的 inner 只会命中字形，空白处手势会落到 chrome 观察层。
 *
 * 单行必须放开 [Constraints.maxHeight]，否则 innerTextField 吃满 40.dp，
 * 字顶对齐、圆环按行盒去定位会套在字上。测成文字高后由本 Layout 垂直居中。
 */
@Composable
private fun UnifiedTextFieldEditableSlot(
    singleLine: Boolean,
    content: @Composable () -> Unit,
) {
    Layout(
        content = content,
        modifier = if (singleLine) Modifier.fillMaxSize() else Modifier.fillMaxWidth(),
    ) { measurables, constraints ->
        val width = if (constraints.hasBoundedWidth) {
            constraints.maxWidth
        } else {
            constraints.minWidth
        }
        val child = measurables.firstOrNull()?.measure(
            constraints.copy(
                minWidth = width,
                maxWidth = width,
                minHeight = 0,
                maxHeight = if (singleLine) {
                    Constraints.Infinity
                } else {
                    constraints.maxHeight
                },
            ),
        )
        val height = when {
            singleLine && constraints.hasBoundedHeight -> constraints.maxHeight
            constraints.hasBoundedHeight -> {
                val measured = child?.height ?: 0
                maxOf(measured, constraints.minHeight).coerceAtMost(constraints.maxHeight)
            }
            else -> (child?.height ?: 0).coerceAtLeast(constraints.minHeight)
        }
        layout(width, height) {
            child?.let { placeable ->
                val y = ((height - placeable.height) / 2).coerceAtLeast(0)
                placeable.place(0, y)
            }
        }
    }
}

/**
 * String 适配：正文放在 [TextFieldState]，光标留在状态里。
 * 只在正文变化时回写父级，选区/光标变化不触发父级重组，避免选择柄闪灭。
 * 父级改写回传值（裁剪、替换）会同步回输入框；父级若不更新 value（直接拒收）不会重组，输入框仍显示所输内容。
 */
@Composable
private fun rememberSyncedTextFieldValue(
    value: String,
    onValueChange: (String) -> Unit,
): TextFieldState {
    val state = remember { TextFieldState(value) }
    var echoed by remember { mutableStateOf(value) }
    val latestExternal = rememberUpdatedState(value)
    val latestOnChange = rememberUpdatedState(onValueChange)
    LaunchedEffect(state) {
        snapshotFlow { state.text.toString() }.collect { text ->
            if (latestExternal.value != text && echoed != text) {
                echoed = text
                latestOnChange.value(text)
            }
        }
    }
    SideEffect {
        if (value != echoed) {
            echoed = value
            state.edit {
                replace(0, length, value)
                if (selection.end > length) selection = androidx.compose.ui.text.TextRange(length)
            }
        }
    }
    return state
}

/**
 * 调用方仍交 [TextFieldValue]（含外部把光标拨到末尾）。内核用 [TextFieldState] 持有正文和光标。
 */
@Composable
internal fun rememberTextFieldStateFromValue(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
): TextFieldState {
    val state = remember { TextFieldState(value.text, value.selection) }
    var echoed by remember { mutableStateOf(value) }
    val latestOnChange = rememberUpdatedState(onValueChange)
    LaunchedEffect(state) {
        snapshotFlow { state.text.toString() to state.selection }.collect { (text, selection) ->
            val next = TextFieldValue(text, selection)
            if (next.text != echoed.text || next.selection != echoed.selection) {
                echoed = next
                latestOnChange.value(next)
            }
        }
    }
    SideEffect {
        if (value.text != echoed.text || value.selection != echoed.selection) {
            echoed = value
            state.edit {
                if (asCharSequence().toString() != value.text) replace(0, length, value.text)
                selection = value.selection
            }
        }
    }
    return state
}

/**
 * 全站输入内核：系统插入符 + 层内主题色圆环把手。
 * [UnifiedFormField] / [UnifiedSearchField] 与自定义 chrome（摘要关键词等）都必须走这里，
 * 禁止业务层再写 [BasicTextField]。须放在 [UnifiedFormFieldChromeHost] 内，
 * 系统 HandlePopup 才由宿主设为透明。
 */
@Composable
internal fun UnifiedTextFieldInput(
    state: TextFieldState,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    textStyle: TextStyle,
    cursorBrush: Brush,
    interactionSource: MutableInteractionSource,
    decorationBox: @Composable (innerTextField: @Composable () -> Unit) -> Unit,
) {
    val focused by interactionSource.collectIsFocusedAsState()
    var textLayout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val handleColor = unifiedTextFieldHandleColorFromCursorBrush(cursorBrush)
        ?: MaterialTheme.colorScheme.primary
    BasicTextField(
        state = state,
        modifier = modifier,
        textStyle = textStyle,
        cursorBrush = cursorBrush,
        lineLimits = if (singleLine) {
            TextFieldLineLimits.SingleLine
        } else {
            TextFieldLineLimits.MultiLine()
        },
        interactionSource = interactionSource,
        onTextLayout = { textLayout = it() },
        decorator = TextFieldDecorator { innerTextField ->
            decorationBox {
                UnifiedTextFieldEditableSlot(singleLine = singleLine) {
                    Box {
                        innerTextField()
                        UnifiedTextFieldInLayerHandles(
                            text = state.text,
                            selection = state.selection,
                            onSelectionChange = { range -> state.edit { selection = range } },
                            layoutResult = textLayout,
                            visible = focused,
                            color = handleColor,
                            modifier = Modifier.matchParentSize(),
                        )
                    }
                }
            }
        },
    )
}

/** 与资讯 TAB 顶栏搜索框一致：leading / 占位 / 输入文字 icon 尺寸。 */
internal val UnifiedCompactFieldIconSize = 20.dp

/**
 * 对齐 Material3 [OutlinedTextFieldDefaults.DecorationBox] 的 leading 间距：
 * [textFieldHorizontalIconPadding] ≈ (48−24)/2 = **12.dp**（左缘→icon、icon→文字）。
 * 自绘 Row 须显式还原，禁止用 4.dp 把间距收窄。
 */
internal val CompactFieldLeadingIconEdgePadding = 12.dp

/** 无 leading 时文字区起始内边距（原 compact contentPadding.start）。 */
internal val CompactFieldTextStartPaddingWithoutLeading = 4.dp

/** trailing 区左右内边距（原 DecorationBox trailing Box padding）。 */
internal val CompactFieldTrailingPadding = 4.dp

/**
 * 顶栏 compact 搜索框 frosted 判定（可单测；Compose 层读 [LocalTopBarBackdrop]）。
 */
internal object CompactToolbarSearchFieldChrome {
    val frostedContainerColor: Color = Color.Transparent

    fun useFrostedGlassBackground(hasHazeState: Boolean, blurEnabled: Boolean): Boolean {
        @Suppress("UNUSED_PARAMETER")
        val _hasHaze = hasHazeState
        return blurEnabled
    }
}

@Composable
internal fun compactToolbarSearchFieldColors(
    scheme: androidx.compose.material3.ColorScheme,
    frosted: Boolean,
): TextFieldColors = if (frosted) {
    OutlinedTextFieldDefaults.colors(
        focusedContainerColor = CompactToolbarSearchFieldChrome.frostedContainerColor,
        unfocusedContainerColor = CompactToolbarSearchFieldChrome.frostedContainerColor,
        disabledContainerColor = CompactToolbarSearchFieldChrome.frostedContainerColor,
        focusedBorderColor = scheme.outlineVariant,
        unfocusedBorderColor = scheme.outlineVariant,
        focusedTextColor = scheme.onSurface,
        unfocusedTextColor = scheme.onSurface,
    )
} else {
    OutlinedTextFieldDefaults.colors(
        focusedContainerColor = frostedChromeBarColor().copy(alpha = unifiedButtonScrimAlpha()),
        unfocusedContainerColor = frostedChromeBarColor().copy(alpha = unifiedButtonScrimAlpha()),
        focusedBorderColor = scheme.outlineVariant,
        unfocusedBorderColor = scheme.outlineVariant,
        focusedTextColor = scheme.onSurface,
        unfocusedTextColor = scheme.onSurface,
    )
}

/**
 * 统一搜索框（TextFieldValue）：对齐资讯 TAB 顶栏搜索框
 * （[TopBarHomeSearchRowHeight] + 20.dp icon + bodyLarge 占位/输入）。
 * @param elevated 为 true 时增加轻微阴影，用于内嵌在 UnifiedPanel/UnifiedCard 等组件内时增强层次感
 * @param compactToolbar 已废弃：全站统一 compact；保留参数以免调用方编译失败。
 */
@Composable
fun UnifiedSearchField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "搜索⋯",
    leadingIcon: ImageVector = Icons.Outlined.Search,
    contentDescription: String? = null,
    trailingContent: @Composable (() -> Unit)? = null,
    elevated: Boolean = false,
    @Suppress("UNUSED_PARAMETER")
    compactToolbar: Boolean = true,
    cliId: String? = null,
) {
    val state = rememberTextFieldStateFromValue(value, onValueChange)
    CompactAlignedTextField(
        state = state,
        modifier = modifier.unifiedHitIf(cliId),
        label = null,
        placeholder = placeholder,
        leadingIcon = leadingIcon,
        leadingIconContentDescription = contentDescription,
        trailingContent = trailingContent,
        singleLine = true,
        containerColor = null,
        borderColor = null,
        textColor = null,
        placeholderColor = null,
        labelColor = null,
        leadingIconTint = null,
        elevated = elevated,
        topBarBorder = true,
        topBarAligned = true,
    )
}

/**
 * 统一搜索框：对齐资讯 TAB 顶栏搜索框。
 * [trailingContent] 可选，渲染在输入框右侧。
 */
@Composable
fun UnifiedSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "搜索⋯",
    leadingIcon: ImageVector = Icons.Outlined.Search,
    contentDescription: String? = null,
    trailingContent: @Composable (() -> Unit)? = null,
    elevated: Boolean = false,
    cliId: String? = null,
) {
    val state = rememberSyncedTextFieldValue(value, onValueChange)
    CompactAlignedTextField(
        state = state,
        modifier = modifier.unifiedHitIf(cliId),
        label = null,
        placeholder = placeholder,
        leadingIcon = leadingIcon,
        leadingIconContentDescription = contentDescription,
        trailingContent = trailingContent,
        singleLine = true,
        containerColor = null,
        borderColor = null,
        textColor = null,
        placeholderColor = null,
        labelColor = null,
        leadingIconTint = null,
        elevated = elevated,
        topBarBorder = true,
        topBarAligned = true,
    )
}

/**
 * 全站输入框核心：对齐资讯 TAB 顶栏搜索框。
 * - 单行：固定 [TopBarHomeSearchRowHeight]（40.dp）
 * - 多行：minHeight 40.dp，icon / 字号 / 内边距同规格
 * - label 外置，避免 Material 浮动标签拉高
 */
@Composable
private fun CompactAlignedTextField(
    state: TextFieldState,
    modifier: Modifier,
    label: String?,
    placeholder: String,
    leadingIcon: ImageVector?,
    leadingIconContentDescription: String?,
    trailingContent: @Composable (() -> Unit)?,
    singleLine: Boolean,
    containerColor: Color?,
    borderColor: Color?,
    textColor: Color?,
    placeholderColor: Color?,
    labelColor: Color?,
    leadingIconTint: Color?,
    elevated: Boolean,
    topBarBorder: Boolean,
    topBarAligned: Boolean,
) {
    val scheme = MaterialTheme.colorScheme
    val overlayChrome = resolveOverlayFormFieldChrome(
        overlayChromeHost = LocalOverlayChromeHost.current,
        containerColor = containerColor,
        borderColor = borderColor,
        topBarBorder = topBarBorder,
        topBarAligned = topBarAligned,
    )
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val resolvedBorder = when {
        borderColor != null -> borderColor
        focused -> scheme.primary
        overlayChrome.borderColor != null -> overlayChrome.borderColor
        overlayChrome.topBarBorder -> unifiedInteractiveChromeBorderColor()
        else -> scheme.outlineVariant
    }
    val resolvedText = textColor ?: scheme.onSurface
    val resolvedPlaceholder = placeholderColor ?: scheme.onSurface
    val resolvedLabel = labelColor ?: scheme.onSurfaceVariant
    val resolvedIconTint = leadingIconTint ?: scheme.onSurface
    val resolvedContainer = overlayChrome.containerColor ?: unifiedTopBarSelectableFrostedBarColor()
        .copy(alpha = unifiedTagFrostedScrimAlpha(selected = false))
    val useGlassChrome = overlayChrome.topBarBorder &&
        unifiedTextFieldUsesGlassChrome(overlayChrome.containerColor)
    val textStyle: TextStyle = MaterialTheme.typography.bodyLarge.copy(color = resolvedText)
    val fieldHeightModifier: Modifier = if (singleLine) {
        Modifier.height(TopBarHomeSearchRowHeight)
    } else {
        Modifier.heightIn(min = TopBarHomeSearchRowHeight)
    }
    Column(modifier = modifier.fillMaxWidth()) {
        if (label != null) {
            Text(
                text = displayCopyForUi(label, DisplayTextKind.Subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = resolvedLabel,
            )
            Spacer(modifier = Modifier.height(6.dp))
        }
        UnifiedTextFieldChromeShell(
            interactionSource = interactionSource,
            modifier = Modifier
                .fillMaxWidth()
                .then(fieldHeightModifier),
            useGlassChrome = useGlassChrome,
            solidContainerColor = resolvedContainer,
            elevated = elevated,
            topBarAligned = overlayChrome.topBarAligned,
            topBarBorder = overlayChrome.topBarBorder,
            borderColor = resolvedBorder,
        ) {
            UnifiedTextFieldInput(
                state = state,
                modifier = Modifier
                    .fillMaxWidth()
                    .then(fieldHeightModifier),
                singleLine = singleLine,
                textStyle = textStyle,
                cursorBrush = SolidColor(scheme.primary),
                interactionSource = interactionSource,
                decorationBox = { innerTextField ->
                    // 自绘 Row + CenterVertically：占位/输入文字与 icon 在 40.dp 内垂直居中。
                    // 禁止 OutlinedTextFieldDefaults.DecorationBox（多行/minHeight 时文字顶对齐）。
                    // 水平间距对齐原 DecorationBox：左缘→icon 12.dp、icon→文字 12.dp。
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (singleLine) {
                                    Modifier.fillMaxHeight()
                                } else {
                                    Modifier.heightIn(min = TopBarHomeSearchRowHeight)
                                },
                            )
                            .padding(
                                start = if (leadingIcon != null) {
                                    0.dp
                                } else {
                                    CompactFieldTextStartPaddingWithoutLeading
                                },
                                end = CompactFieldTrailingPadding,
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Start,
                    ) {
                        if (leadingIcon != null) {
                            Icon(
                                imageVector = leadingIcon,
                                contentDescription = leadingIconContentDescription,
                                modifier = Modifier
                                    .padding(
                                        start = CompactFieldLeadingIconEdgePadding,
                                        end = CompactFieldLeadingIconEdgePadding,
                                    )
                                    .size(UnifiedCompactFieldIconSize),
                                tint = resolvedIconTint,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .then(
                                    if (singleLine) Modifier.fillMaxHeight() else Modifier,
                                ),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (state.text.isEmpty() && placeholder.isNotEmpty()) {
                                Text(
                                    text = displayCopyForUi(placeholder, DisplayTextKind.Description),
                                    style = textStyle,
                                    color = resolvedPlaceholder,
                                    maxLines = if (singleLine) 1 else Int.MAX_VALUE,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            innerTextField()
                        }
                        if (trailingContent != null) {
                            Box(modifier = Modifier.padding(start = CompactFieldTrailingPadding)) {
                                trailingContent()
                            }
                        }
                    }
                },
            )
        }
    }
}

/**
 * 统一表单输入框（TextFieldValue）：对齐资讯 TAB 顶栏搜索框规格。
 */
@Composable
fun UnifiedFormField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String = "",
    leadingIcon: ImageVector? = null,
    trailingContent: @Composable (() -> Unit)? = null,
    singleLine: Boolean = true,
    containerColor: Color? = null,
    borderColor: Color? = null,
    textColor: Color? = null,
    placeholderColor: Color? = null,
    labelColor: Color? = null,
    leadingIconTint: Color? = null,
    elevated: Boolean = false,
    topBarBorder: Boolean = true,
    topBarAligned: Boolean = true,
    cliId: String? = null,
) {
    val state = rememberTextFieldStateFromValue(value, onValueChange)
    CompactAlignedTextField(
        state = state,
        modifier = modifier.unifiedHitIf(cliId),
        label = label,
        placeholder = placeholder,
        leadingIcon = leadingIcon,
        leadingIconContentDescription = null,
        trailingContent = trailingContent,
        singleLine = singleLine,
        containerColor = containerColor,
        borderColor = borderColor,
        textColor = textColor,
        placeholderColor = placeholderColor,
        labelColor = labelColor,
        leadingIconTint = leadingIconTint,
        elevated = elevated,
        topBarBorder = topBarBorder,
        topBarAligned = topBarAligned,
    )
}

/**
 * 统一表单输入框：对齐资讯 TAB 顶栏搜索框规格。
 * @param topBarBorder false 时描边用 outlineVariant（弹窗内表单等，避免顶栏风格顶边线）。
 * @param topBarAligned false 时不套顶栏弱阴影。
 */
@Composable
fun UnifiedFormField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String = "",
    leadingIcon: ImageVector? = null,
    trailingContent: @Composable (() -> Unit)? = null,
    singleLine: Boolean = true,
    containerColor: Color? = null,
    borderColor: Color? = null,
    textColor: Color? = null,
    placeholderColor: Color? = null,
    labelColor: Color? = null,
    leadingIconTint: Color? = null,
    elevated: Boolean = false,
    topBarBorder: Boolean = true,
    topBarAligned: Boolean = true,
    cliId: String? = null,
) {
    val state = rememberSyncedTextFieldValue(value, onValueChange)
    CompactAlignedTextField(
        state = state,
        modifier = modifier.unifiedHitIf(cliId),
        label = label,
        placeholder = placeholder,
        leadingIcon = leadingIcon,
        leadingIconContentDescription = null,
        trailingContent = trailingContent,
        singleLine = singleLine,
        containerColor = containerColor,
        borderColor = borderColor,
        textColor = textColor,
        placeholderColor = placeholderColor,
        labelColor = labelColor,
        leadingIconTint = leadingIconTint,
        elevated = elevated,
        topBarBorder = topBarBorder,
        topBarAligned = topBarAligned,
    )
}
