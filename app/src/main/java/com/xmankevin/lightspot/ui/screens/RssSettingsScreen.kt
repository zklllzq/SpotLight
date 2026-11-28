package com.xmankevin.lightspot.ui.screens

import android.app.Activity
import com.xmankevin.lightspot.cli.cliHit
import com.xmankevin.lightspot.ui.unified.DisplayText
import com.xmankevin.lightspot.util.display.DisplayTextKind
import android.content.Context
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import com.xmankevin.lightspot.ui.unified.showDisplayToast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.LazyListState
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import com.xmankevin.lightspot.ui.unified.UnifiedDialog
import com.xmankevin.lightspot.ui.unified.UnifiedDialogFooterConfirmButton
import com.xmankevin.lightspot.ui.unified.UnifiedDialogFooterDismissButton
import com.xmankevin.lightspot.ui.unified.UnifiedSectionLabelItem
import androidx.compose.material3.MaterialTheme
import com.xmankevin.lightspot.ui.unified.UnifiedFormField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.viewmodel.compose.viewModel
import com.xmankevin.lightspot.data.source.FeedSource
import com.xmankevin.lightspot.ui.unified.SettingsSubpageLazyScaffold
import com.xmankevin.lightspot.util.source.sortBySourceName
import com.xmankevin.lightspot.ui.unified.UnifiedCard
import com.xmankevin.lightspot.ui.unified.UnifiedCardGroupPosition
import com.xmankevin.lightspot.ui.unified.UnifiedCardRow
import com.xmankevin.lightspot.ui.unified.UnifiedCircleButton
import com.xmankevin.lightspot.ui.unified.unifiedDestructiveActionColor
import com.xmankevin.lightspot.ui.unified.UnifiedBackToTop
import com.xmankevin.lightspot.ui.unified.UnifiedDeleteConfirmDialog
import com.xmankevin.lightspot.ui.unified.cardListSoftAnimateItemModifier
import com.xmankevin.lightspot.ui.unified.rememberCardListSoftMotionPolicy
import com.xmankevin.lightspot.ui.unified.groupPositionOf
import com.xmankevin.lightspot.ui.unified.LocalHomeFeedSkipInitialListAnimations
import com.xmankevin.lightspot.ui.adaptive.RotationPageStatePreserver
import androidx.activity.compose.BackHandler
import kotlinx.coroutines.launch

internal fun buildRssSourceItemKey(source: FeedSource, originalIndex: Int): String =
    "rss_${source.url}_${source.name}_${originalIndex}"

internal fun rssSettingsLazyKeysForMotion(
    sortedWithOriginalIndex: List<Pair<FeedSource, Int>>,
): List<String> = buildList(sortedWithOriginalIndex.size + 1) {
    add("rss_source_count")
    sortedWithOriginalIndex.forEach { (source, originalIndex) ->
        add(buildRssSourceItemKey(source, originalIndex))
    }
}

@Composable
fun RssSettingsScreen(
    onBack: () -> Unit,
    onRefreshRequest: () -> Unit = {},
    listState: LazyListState,
    viewModel: RssSettingsViewModel = viewModel(factory = RssSettingsViewModel.Factory()),
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val sources by viewModel.sources.collectAsStateWithLifecycle()
    var showAddDialog by remember { mutableStateOf(false) }
    var editIndex by remember { mutableStateOf<Int?>(null) }
    var deleteConfirm by remember { mutableStateOf<Pair<FeedSource, Int>?>(null) }
    val hasDialogOpen = showAddDialog || editIndex != null || deleteConfirm != null
    BackHandler(enabled = hasDialogOpen) {
        showAddDialog = false
        editIndex = null
        deleteConfirm = null
    }

    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val sortedWithOriginalIndex = remember(sources) {
        sortBySourceName(sources.mapIndexed { i, s -> s to i }) { it.first.name }
    }
    val resolvedListState = listState
    val presentedOnEnter = remember { RotationPageStatePreserver.isPresented("rss") }
    val rssLazyKeys = remember(sortedWithOriginalIndex) {
        rssSettingsLazyKeysForMotion(sortedWithOriginalIndex)
    }
    val rssCardMotion = rememberCardListSoftMotionPolicy(
        lazyKeys = rssLazyKeys,
        freezeToIdle = presentedOnEnter,
        listState = resolvedListState,
    )
    LaunchedEffect(sources.isNotEmpty()) {
        if (sources.isNotEmpty()) RotationPageStatePreserver.markPresented("rss")
    }

    CompositionLocalProvider(LocalHomeFeedSkipInitialListAnimations provides presentedOnEnter) {
    SettingsSubpageLazyScaffold(
        title = "RSS 订阅",
        onBack = onBack,
        listState = resolvedListState,
        listModifier = Modifier.clickable(
            indication = null,
            interactionSource = remember { MutableInteractionSource() }
        ) {
            focusManager.clearFocus()
            keyboardController?.hide()
        },
        actions = {
            UnifiedCircleButton(
                onClick = { showAddDialog = true },
                icon = Icons.Default.Add,
                contentDescription = "添加",
                cliId = "settings.rss.add",
            )
        },
        overlay = { state, _ ->
            UnifiedBackToTop(
                listState = state,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp),
                cliId = "list.top.rss",
            )
        },
    ) {
        item(key = "rss_source_count") {
            UnifiedSectionLabelItem(
                text = "已订阅 ${sources.size} 个源",
                modifier = cardListSoftAnimateItemModifier(
                    motion = rssCardMotion.motionForKey("rss_source_count"),
                    motionSuppress = false,
                    base = Modifier.fillMaxWidth(),
                ),
            )
        }
        itemsIndexed(
            sortedWithOriginalIndex,
            key = { _, (source, originalIndex) -> buildRssSourceItemKey(source, originalIndex) },
            contentType = { _, _ -> "rss_source" }
        ) { index, (source, originalIndex) ->
            val itemKey = buildRssSourceItemKey(source, originalIndex)
            Box(
                modifier = cardListSoftAnimateItemModifier(
                    motion = rssCardMotion.motionForKey(itemKey),
                    motionSuppress = false,
                ),
            ) {
                RssSourceItem(
                    source = source,
                    originalIndex = originalIndex,
                    onEdit = { editIndex = originalIndex },
                    onDelete = { deleteConfirm = source to originalIndex },
                    groupPosition = groupPositionOf(index, sortedWithOriginalIndex.size)
                )
            }
        }
    }
    }

    if (showAddDialog) {
        AddRssDialog(
            viewModel = viewModel,
            onDismiss = { showAddDialog = false },
            onConfirm = { url, name ->
                viewModel.addSource(url, name) {
                    showAddDialog = false
                    showDisplayToast(context, "已添加", Toast.LENGTH_SHORT)
                    onRefreshRequest()
                }
            }
        )
    }

    deleteConfirm?.let { (source, originalIndex) ->
        UnifiedDeleteConfirmDialog(
            onDismissRequest = { deleteConfirm = null },
            text = "确定要删除「${source.name}」吗？",
            onConfirm = {
                viewModel.removeSource(originalIndex) {
                    showDisplayToast(context, "已删除", Toast.LENGTH_SHORT)
                    onRefreshRequest()
                }
                deleteConfirm = null
            }
        )
    }

    editIndex?.let { idx ->
        val src = sources.getOrNull(idx) ?: return@let
        EditRssDialog(
            initialUrl = src.url,
            initialName = src.name,
            onDismiss = { editIndex = null },
            onConfirm = { url, name ->
                viewModel.updateSource(idx, url, name) {
                    editIndex = null
                    showDisplayToast(context, "已保存", Toast.LENGTH_SHORT)
                    onRefreshRequest()
                }
            }
        )
    }

}

@Composable
private fun RssSourceItem(
    source: FeedSource,
    originalIndex: Int,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    groupPosition: UnifiedCardGroupPosition = UnifiedCardGroupPosition.Single
) {
    var suppressCardClick by remember { mutableStateOf(false) }
    UnifiedCard(
        onClick = {
            if (!suppressCardClick) onEdit()
            suppressCardClick = false
        },
        groupPosition = groupPosition,
        modifier = Modifier.cliHit("settings.rss.open.$originalIndex"),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            UnifiedCardRow(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                leading = {
                    Column {
                        DisplayText(
                            source.name,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        DisplayText(
                            source.url,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                },
                trailing = {
                    Row(
                        modifier = Modifier.pointerInput(Unit) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                suppressCardClick = true
                                waitForUpOrCancellation()
                            }
                        },
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        UnifiedCircleButton(
                            onClick = onEdit,
                            icon = Icons.Default.Edit,
                            contentDescription = "编辑",
                            cliId = "settings.rss.update.$originalIndex",
                        )
                        UnifiedCircleButton(
                            onClick = onDelete,
                            icon = Icons.Default.Delete,
                            contentDescription = "删除",
                            iconTint = unifiedDestructiveActionColor(),
                            cliId = "settings.rss.remove.$originalIndex",
                        )
                    }
                },
            )
        }
    }
}

@Composable
private fun AddRssDialog(
    viewModel: RssSettingsViewModel,
    onDismiss: () -> Unit,
    onConfirm: (url: String, name: String) -> Unit
) {
    var url by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val view = LocalView.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    fun clearFocusAndKeyboard() {
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        val token = (context as? Activity)?.currentFocus?.windowToken ?: view.windowToken
        focusManager.clearFocus()
        keyboardController?.hide()
        token?.let { imm?.hideSoftInputFromWindow(it, 0) }
    }

    UnifiedDialog(
        onDismissRequest = onDismiss,
        title = "添加 RSS 订阅",
        properties = DialogProperties(dismissOnClickOutside = false),
        showDismissButton = false,
        content = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                UnifiedFormField(
                    value = url,
                    onValueChange = { url = it },
                    label = "网址",
                    placeholder = "https://example.com/feed.xml",
                    leadingIcon = Icons.Default.Link,
                    modifier = Modifier.fillMaxWidth(),
                    elevated = false,
                    cliId = "settings.rss.add.url",
                )
                UnifiedFormField(
                    value = name,
                    onValueChange = { name = it },
                    label = "名称（保存时自动获取）",
                    placeholder = "可选",
                    leadingIcon = Icons.Default.Title,
                    modifier = Modifier.fillMaxWidth(),
                    elevated = false,
                    cliId = "settings.rss.add.name",
                )
            }
        },
        confirmContent = {
            UnifiedDialogFooterConfirmButton(
                onClick = {
                    clearFocusAndKeyboard()
                    if (url.isNotBlank()) {
                        loading = true
                        scope.launch {
                            val u = url.trim()
                            val resolved = viewModel.resolveNewSubscription(u)
                            loading = false
                            if (resolved == null) {
                                showDisplayToast(context, "没有找到唯一的订阅地址", Toast.LENGTH_SHORT)
                            } else {
                                val resolvedName = if (name.isNotBlank()) name else (resolved.title ?: resolved.url)
                                onConfirm(resolved.url, resolvedName)
                            }
                        }
                    }
                },
                text = "保存",
                enabled = url.isNotBlank() && !loading,
                loading = loading,
                loadingText = "获取中⋯",
            )
        },
        dismissContent = {
            UnifiedDialogFooterDismissButton(
                onClick = {
                    clearFocusAndKeyboard()
                    onDismiss()
                },
            )
        }
    )
}

@Composable
private fun EditRssDialog(
    initialUrl: String,
    initialName: String,
    onDismiss: () -> Unit,
    onConfirm: (url: String, name: String) -> Unit
) {
    var url by remember { mutableStateOf(initialUrl) }
    var name by remember { mutableStateOf(initialName) }
    val context = LocalContext.current
    val view = LocalView.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    fun clearFocusAndKeyboard() {
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        val token = (context as? Activity)?.currentFocus?.windowToken ?: view.windowToken
        focusManager.clearFocus()
        keyboardController?.hide()
        token?.let { imm?.hideSoftInputFromWindow(it, 0) }
    }

    UnifiedDialog(
        onDismissRequest = onDismiss,
        title = "编辑 RSS 订阅",
        properties = DialogProperties(dismissOnClickOutside = false),
        showDismissButton = false,
        content = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                UnifiedFormField(
                    value = name,
                    onValueChange = { name = it },
                    label = "名称",
                    leadingIcon = Icons.Default.Title,
                    modifier = Modifier.fillMaxWidth(),
                    elevated = false,
                    cliId = "settings.rss.update.name",
                )
                UnifiedFormField(
                    value = url,
                    onValueChange = { url = it },
                    label = "网址",
                    placeholder = "https://...",
                    leadingIcon = Icons.Default.Link,
                    modifier = Modifier.fillMaxWidth(),
                    elevated = false,
                    cliId = "settings.rss.update.url",
                )
            }
        },
        confirmContent = {
            UnifiedDialogFooterConfirmButton(
                onClick = {
                    clearFocusAndKeyboard()
                    onConfirm(url.trim(), name.ifBlank { url })
                },
                text = "保存",
            )
        },
        dismissContent = {
            UnifiedDialogFooterDismissButton(
                onClick = {
                    clearFocusAndKeyboard()
                    onDismiss()
                },
            )
        }
    )
}
