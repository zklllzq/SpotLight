package com.xmankevin.lightspot.ui.business
import com.xmankevin.lightspot.ui.unified.UnifiedDialog
import com.xmankevin.lightspot.ui.unified.UnifiedSectionLabel
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.xmankevin.lightspot.data.insight.follow.FollowAttentionRank
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.data.insight.profile.AiUserProfileHistorySnapshot
import com.xmankevin.lightspot.data.insight.profile.AiUserProfileTextDiff
import com.xmankevin.lightspot.util.display.DisplayCopyGateway
import com.xmankevin.lightspot.util.display.DisplayTextKind
/** VM/Screen 预计算的展示序；business 层 Dialog 不再直连 [com.xmankevin.lightspot.AppContainer]。 */
data class AiUserProfileChangeDisplayOrder(
    val beforeTopics: List<String> = emptyList(),
    val afterTopics: List<String> = emptyList(),
    val beforeTags: List<String> = emptyList(),
    val afterTags: List<String> = emptyList(),
)

suspend fun computeAiUserProfileChangeDisplayOrder(
    before: AiUserProfileHistorySnapshot?,
    after: AiUserProfileHistorySnapshot?,
): AiUserProfileChangeDisplayOrder {
    val beforeSnap = before ?: AiUserProfileHistorySnapshot()
    val afterSnap = after ?: AiUserProfileHistorySnapshot()
    val inputs = FollowAttentionRank.computeRankInputs()
    return AiUserProfileChangeDisplayOrder(
        beforeTopics = FollowAttentionRank.orderTopicsForDisplay(beforeSnap.topFollowTopics, inputs),
        afterTopics = FollowAttentionRank.orderTopicsForDisplay(afterSnap.topFollowTopics, inputs),
        beforeTags = FollowAttentionRank.orderTagsForDisplay(beforeSnap.topFollowTags, inputs),
        afterTags = FollowAttentionRank.orderTagsForDisplay(afterSnap.topFollowTags, inputs),
    )
}

private data class StringListDiff(
    val added: List<String>,
    val removed: List<String>,
    val unchanged: List<String>,
)

private fun diffStringLists(before: List<String>, after: List<String>): StringListDiff {
    val beforeNorm = before.map { it.trim() }.filter { it.isNotEmpty() }
    val afterNorm = after.map { it.trim() }.filter { it.isNotEmpty() }
    val beforeSet = beforeNorm.toSet()
    val afterSet = afterNorm.toSet()
    return StringListDiff(
        added = afterNorm.filter { it !in beforeSet },
        removed = beforeNorm.filter { it !in afterSet },
        unchanged = afterNorm.filter { it in beforeSet },
    )
}

private fun hasListDiff(diff: StringListDiff): Boolean =
    diff.added.isNotEmpty() || diff.removed.isNotEmpty()

private fun buildTrackChangesAnnotatedString(
    segments: List<AiUserProfileTextDiff.Segment>,
    normalColor: Color,
    deletedColor: Color,
    insertColor: Color,
    insertBackground: Color,
): AnnotatedString = buildAnnotatedString {
    for (segment in segments) {
        when (segment.op) {
            AiUserProfileTextDiff.Op.Equal ->
                withStyle(SpanStyle(color = normalColor)) { append(segment.text) }
            AiUserProfileTextDiff.Op.Delete ->
                withStyle(
                    SpanStyle(
                        color = deletedColor,
                        textDecoration = TextDecoration.LineThrough,
                    ),
                ) { append(segment.text) }
            AiUserProfileTextDiff.Op.Insert ->
                withStyle(
                    SpanStyle(
                        color = insertColor,
                        fontWeight = FontWeight.SemiBold,
                        background = insertBackground,
                        textDecoration = TextDecoration.Underline,
                    ),
                ) { append(segment.text) }
        }
    }
}

@Composable
private fun ProfileChangeSectionLabel(
    text: String,
    isFirstSection: Boolean,
) {
    UnifiedSectionLabel(
        text = text,
        modifier = Modifier.fillMaxWidth(),
        isFirstSection = isFirstSection,
    )
}

@Composable
private fun ProfileSummaryDiffBlock(
    beforeText: String,
    afterText: String,
    normalColor: Color,
    deletedColor: Color,
    insertColor: Color,
    insertBackground: Color,
) {
    var annotated by remember(beforeText, afterText) { mutableStateOf<AnnotatedString?>(null) }
    LaunchedEffect(beforeText, afterText, normalColor, deletedColor, insertColor, insertBackground) {
        annotated = withContext(Dispatchers.Default) {
            val segments = when {
                beforeText.isEmpty() && afterText.isEmpty() ->
                    listOf(AiUserProfileTextDiff.Segment(AiUserProfileTextDiff.Op.Equal, "（无内容）"))
                beforeText.isEmpty() ->
                    AiUserProfileTextDiff.safeDiffOperations("", afterText)
                afterText.isEmpty() ->
                    AiUserProfileTextDiff.safeDiffOperations(beforeText, "")
                else ->
                    AiUserProfileTextDiff.safeDiffOperations(beforeText, afterText)
            }
            buildTrackChangesAnnotatedString(
                segments = segments,
                normalColor = normalColor,
                deletedColor = deletedColor,
                insertColor = insertColor,
                insertBackground = insertBackground,
            )
        }
    }
    val body = annotated
    if (body == null) {
        CircularProgressIndicator(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            strokeWidth = 2.dp,
        )
    } else {
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun ProfileListDiffBlock(
    before: List<String>,
    afterOrdered: List<String>,
    normalColor: Color,
    deletedColor: Color,
    insertColor: Color,
) {
    val beforeSet = remember(before) { before.toSet() }
    val afterSet = remember(afterOrdered) { afterOrdered.toSet() }
    val line = remember(before, afterOrdered, normalColor, deletedColor, insertColor) {
        buildAnnotatedString {
            afterOrdered.forEach { item ->
                if (length > 0) append("、")
                if (item in beforeSet) {
                    withStyle(SpanStyle(color = normalColor)) { append(item) }
                } else {
                    withStyle(
                        SpanStyle(
                            color = insertColor,
                            fontWeight = FontWeight.SemiBold,
                            textDecoration = TextDecoration.Underline,
                        ),
                    ) { append(item) }
                }
            }
            before.filter { it !in afterSet }.forEach { item ->
                if (length > 0) append("、")
                withStyle(
                    SpanStyle(
                        color = deletedColor,
                        textDecoration = TextDecoration.LineThrough,
                    ),
                ) { append(item) }
            }
        }
    }
    if (line.text.isBlank()) {
        Text(
            text = "（无）",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    } else {
        Text(
            text = line,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
fun AiUserProfileChangeDialog(
    before: AiUserProfileHistorySnapshot?,
    after: AiUserProfileHistorySnapshot?,
    displayOrder: AiUserProfileChangeDisplayOrder,
    onDismiss: () -> Unit,
) {
    val beforeSnap = before ?: AiUserProfileHistorySnapshot()
    val afterSnap = after ?: AiUserProfileHistorySnapshot()

    val orderedBeforeTopics = displayOrder.beforeTopics.ifEmpty { beforeSnap.topFollowTopics }
    val orderedAfterTopics = displayOrder.afterTopics.ifEmpty { afterSnap.topFollowTopics }
    val orderedBeforeTags = displayOrder.beforeTags.ifEmpty { beforeSnap.topFollowTags }
    val orderedAfterTags = displayOrder.afterTags.ifEmpty { afterSnap.topFollowTags }

    val beforeSummary = remember(beforeSnap) {
        DisplayCopyGateway.formatForDisplay(beforeSnap.readerSummary.trim(), DisplayTextKind.Body)
    }
    val afterSummary = remember(afterSnap) {
        DisplayCopyGateway.formatForDisplay(afterSnap.readerSummary.trim(), DisplayTextKind.Body)
    }
    val followTopicsDiff = remember(orderedBeforeTopics, orderedAfterTopics) {
        diffStringLists(orderedBeforeTopics, orderedAfterTopics)
    }
    val followTagsDiff = remember(orderedBeforeTags, orderedAfterTags) {
        diffStringLists(orderedBeforeTags, orderedAfterTags)
    }
    val niThemesDiff = remember(beforeSnap, afterSnap) {
        diffStringLists(beforeSnap.notInterestedThemes, afterSnap.notInterestedThemes)
    }
    val niSamplesDiff = remember(beforeSnap, afterSnap) {
        diffStringLists(beforeSnap.notInterestedSampleTitles, afterSnap.notInterestedSampleTitles)
    }

    val diffHint = remember {
        DisplayCopyGateway.formatForDisplay(
            "删除线·置灰为删减，主题色·下划线为新增；分区展示读者总结与结构化字段变化。",
            DisplayTextKind.Body,
        )
    }
    val normalColor = MaterialTheme.colorScheme.onSurface
    val deletedColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
    val insertColor = MaterialTheme.colorScheme.primary
    val insertBackground = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)

    val showSummary = beforeSummary.isNotBlank() || afterSummary.isNotBlank()
    val showFollowTopics = beforeSnap.topFollowTopics.isNotEmpty() ||
        afterSnap.topFollowTopics.isNotEmpty()
    val showFollowTags = beforeSnap.topFollowTags.isNotEmpty() ||
        afterSnap.topFollowTags.isNotEmpty()
    val showNiThemes = beforeSnap.notInterestedThemes.isNotEmpty() ||
        afterSnap.notInterestedThemes.isNotEmpty()
    val showNiSamples = beforeSnap.notInterestedSampleTitles.isNotEmpty() ||
        afterSnap.notInterestedSampleTitles.isNotEmpty()

    var sectionIndex = 0

    UnifiedDialog(
        onDismissRequest = onDismiss,
        title = "画像变化",
        showDismissButton = false,
        confirmText = "关闭",
        confirmIcon = Icons.Default.Close,
        onConfirm = onDismiss,
        content = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = diffHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))

                if (showSummary) {
                    ProfileChangeSectionLabel("读者总结", isFirstSection = sectionIndex++ == 0)
                    ProfileSummaryDiffBlock(
                        beforeText = beforeSummary,
                        afterText = afterSummary,
                        normalColor = normalColor,
                        deletedColor = deletedColor,
                        insertColor = insertColor,
                        insertBackground = insertBackground,
                    )
                }

                if (showFollowTopics) {
                    ProfileChangeSectionLabel("关注主题", isFirstSection = sectionIndex++ == 0)
                    if (hasListDiff(followTopicsDiff)) {
                        ProfileListDiffBlock(
                            before = orderedBeforeTopics,
                            afterOrdered = orderedAfterTopics,
                            normalColor = normalColor,
                            deletedColor = deletedColor,
                            insertColor = insertColor,
                        )
                    } else {
                        Text(
                            text = orderedAfterTopics.joinToString("、"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = normalColor,
                        )
                    }
                }

                if (showFollowTags) {
                    ProfileChangeSectionLabel("关注标签", isFirstSection = sectionIndex++ == 0)
                    if (hasListDiff(followTagsDiff)) {
                        ProfileListDiffBlock(
                            before = orderedBeforeTags,
                            afterOrdered = orderedAfterTags,
                            normalColor = normalColor,
                            deletedColor = deletedColor,
                            insertColor = insertColor,
                        )
                    } else {
                        Text(
                            text = orderedAfterTags.joinToString("、"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = normalColor,
                        )
                    }
                }

                if (showNiThemes) {
                    ProfileChangeSectionLabel("不感兴趣主题", isFirstSection = sectionIndex++ == 0)
                    if (hasListDiff(niThemesDiff)) {
                        ProfileListDiffBlock(
                            before = beforeSnap.notInterestedThemes,
                            afterOrdered = afterSnap.notInterestedThemes,
                            normalColor = normalColor,
                            deletedColor = deletedColor,
                            insertColor = insertColor,
                        )
                    } else {
                        Text(
                            text = afterSnap.notInterestedThemes.joinToString("、"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = normalColor,
                        )
                    }
                }

                if (showNiSamples) {
                    ProfileChangeSectionLabel("不感兴趣样例", isFirstSection = sectionIndex++ == 0)
                    if (hasListDiff(niSamplesDiff)) {
                        ProfileListDiffBlock(
                            before = beforeSnap.notInterestedSampleTitles,
                            afterOrdered = afterSnap.notInterestedSampleTitles,
                            normalColor = normalColor,
                            deletedColor = deletedColor,
                            insertColor = insertColor,
                        )
                    } else {
                        Text(
                            text = afterSnap.notInterestedSampleTitles.joinToString("、"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = normalColor,
                            modifier = Modifier.padding(bottom = 4.dp),
                        )
                    }
                }

                if (!showSummary && !showFollowTopics && !showFollowTags && !showNiThemes && !showNiSamples) {
                    Text(
                        text = "（无画像内容）",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
    )
}
