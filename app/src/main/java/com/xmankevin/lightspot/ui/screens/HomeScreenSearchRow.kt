package com.xmankevin.lightspot.ui.screens

import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import com.xmankevin.lightspot.ui.unified.UnifiedSearchField
import com.xmankevin.lightspot.ui.unified.UnifiedCircleButton
import com.xmankevin.lightspot.ui.unified.UnifiedCircleFieldMorph
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.sp
import com.xmankevin.lightspot.data.llm.aisearch.SearchState
import com.xmankevin.lightspot.ui.screens.home.HomeSearchImeWindowEffect
import com.xmankevin.lightspot.ui.unified.DisplayText
import com.xmankevin.lightspot.util.display.DisplayTextKind

@Composable
internal fun RowScope.HomeScreenSearchRow(
    searchFocusedState: MutableState<Boolean>,
    searchTextFieldValueState: MutableState<TextFieldValue>,
    searchFocusRequester: FocusRequester,
    openTagPanelForSearch: () -> Unit,
    exitSearch: () -> Unit,
    homeSearch: HomeSearchViewModel,
    searchState: SearchState,
    focusManager: FocusManager,
    keyboardController: SoftwareKeyboardController?,
) {
    var searchFocused by searchFocusedState
    var searchTextFieldValue by searchTextFieldValueState
    HomeSearchImeWindowEffect(enabled = searchFocused)
    var searchBoundsInWindow by remember { mutableStateOf<Rect?>(null) }
    var searchOpen by remember { mutableStateOf(false) }
    val queryShown = searchTextFieldValue.text.isNotBlank()
    val searchSession = searchState.isSearchMode || queryShown
    val searchExpanded = searchFocused || searchOpen || searchSession
    LaunchedEffect(searchOpen) {
        if (searchOpen) searchFocusRequester.requestFocus()
    }
    LaunchedEffect(searchFocused, searchSession) {
        if (!searchFocused && !searchSession) searchOpen = false
    }
    val trailingIcon = when {
        searchSession -> Icons.Filled.SubdirectoryArrowLeft
        searchExpanded -> Icons.Default.Add
        else -> Icons.Outlined.Search
    }
    val trailingDescription = when {
        searchSession -> "退出搜索"
        searchExpanded -> "选择标签"
        else -> "搜索"
    }
    val cliId = homeSearchCircleCliId(searchSession, searchExpanded)
    UnifiedCircleFieldMorph(
        expanded = searchExpanded,
        modifier = Modifier.weight(1f).fillMaxWidth(),
        leading = {
            DisplayText(
                text = "聚光",
                kind = DisplayTextKind.Title,
                style = androidx.compose.material3.MaterialTheme.typography.labelLarge.copy(
                    fontSize = 18.sp,
                    lineHeight = androidx.compose.ui.unit.TextUnit.Unspecified,
                ),
                maxLines = 1,
            )
        },
        circle = { circleModifier ->
            UnifiedCircleButton(
                onClick = {
                    when {
                        searchSession -> exitSearch()
                        searchExpanded -> {
                            keyboardController?.hide()
                            openTagPanelForSearch()
                        }
                        else -> searchOpen = true
                    }
                },
                icon = trailingIcon,
                contentDescription = trailingDescription,
                modifier = circleModifier,
                cliId = cliId,
            )
        },
        field = { morphModifier ->
            UnifiedSearchField(
                value = searchTextFieldValue,
                compactToolbar = true,
                cliId = "home.search",
                onValueChange = { next ->
                    val textChanged = next.text != searchTextFieldValue.text
                    searchTextFieldValue = next
                    if (textChanged) {
                        homeSearch.search(next.text)
                    }
                },
                placeholder = "搜索资讯⋯",
                modifier = morphModifier
                    .testTag("search_field")
                    .focusRequester(searchFocusRequester)
                    .onGloballyPositioned { searchBoundsInWindow = it.boundsInWindow() }
                    .onFocusChanged { searchFocused = it.isFocused },
            )
        },
    )
}

private fun homeSearchCircleCliId(searchSession: Boolean, searchExpanded: Boolean): String {
    var cliId = "home.search"
    if (searchExpanded) cliId = "home.search.tags"
    if (searchSession) cliId = "home.search.clear"
    return cliId
}
