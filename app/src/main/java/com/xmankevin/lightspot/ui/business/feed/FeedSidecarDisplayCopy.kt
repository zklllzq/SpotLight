package com.xmankevin.lightspot.ui.business.feed

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import com.xmankevin.lightspot.data.feed.FeedDisplayCopySidecarSync
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.ui.screens.DisplayCopyState
import com.xmankevin.lightspot.ui.unified.ReportPanelContentPending
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 资讯列表格式化文案（DCS sidecar）的稳定读取口。实例在列表内不变，取它本身不会重组；
 * 卡片经 [rememberForLink] 只订阅自己那条 link 的标题 / 摘要片段，
 * sidecar 批量回来时只有文案真正变化的卡片重组，滑动中不会整列重组。
 */
@Stable
@JvmInline
value class FeedDisplayCopySource(private val state: State<DisplayCopyState>) {
    val current: DisplayCopyState get() = state.value

    companion object {
        val Empty = FeedDisplayCopySource(
            object : State<DisplayCopyState> {
                override val value = DisplayCopyState()
            },
        )
    }
}

@Immutable
data class FeedCardDisplayCopy(
    val formattedTitle: String?,
    val formattedDescSnippet: String?,
)

@Composable
fun FeedDisplayCopySource.rememberForLink(link: String): FeedCardDisplayCopy {
    val forLink by remember(this, link) {
        derivedStateOf {
            val copy = current
            FeedCardDisplayCopy(copy.formattedTitles[link], copy.formattedDescSnippets[link])
        }
    }
    return forLink
}

@Composable
internal fun rememberFeedSidecarDisplayCopy(
    items: List<FeedItem>,
    translations: Map<String, com.xmankevin.lightspot.data.prefs.TranslationCacheEntry> = emptyMap(),
    perItemShowOriginal: Map<String, Boolean> = emptyMap(),
    searchQuery: String = "",
): FeedDisplayCopySource {
    val produced = produceState<DisplayCopyState?>(
        initialValue = null,
        items.map { it.link },
        translations,
        perItemShowOriginal,
        searchQuery,
    ) {
        val store = FeedCoverDependencies.feedDisplayCopySidecarStore()
        val quick = withContext(Dispatchers.Default) {
            FeedDisplayCopySidecarSync.readTitlesQuick(
                store = store,
                items = items,
                translations = translations,
                perItemShowOriginal = perItemShowOriginal,
            )
        }
        if (value == null || searchQuery.isBlank()) {
            value = DisplayCopyState(
                formattedTitles = quick.formattedTitles,
                formattedDescSnippets = value?.formattedDescSnippets.orEmpty(),
            )
        }
        value = withContext(Dispatchers.Default) {
            val maps = FeedDisplayCopySidecarSync.readDisplayMapsEnsuringSidecar(
                store = store,
                items = items,
                translations = translations,
                perItemShowOriginal = perItemShowOriginal,
                searchQuery = searchQuery,
            )
            DisplayCopyState(
                formattedTitles = maps.formattedTitles,
                formattedDescSnippets = maps.formattedDescSnippets,
            )
        }
    }
    val awaitingFirstCopy by remember(produced) { derivedStateOf { produced.value == null } }
    // 首份标题算出来前卡片没有标题行，高度偏矮；在统一面板里登记待定，面板按最终高度一次拉起。
    // 首份只做内存格式化标题（不格式化摘要、不写盘），之后补齐时标题文字一致，高度不再变。
    ReportPanelContentPending(pending = awaitingFirstCopy && items.isNotEmpty())
    return remember(produced) {
        FeedDisplayCopySource(derivedStateOf { produced.value ?: DisplayCopyState() })
    }
}
