package com.xmankevin.lightspot.data.insight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.insight.profile.AiUserProfileHistorySnapshot
class AiUserProfileHistorySnapshotTest {

    @Test
    fun toDisplayText_includesAllSections() {
        val snapshot = AiUserProfileHistorySnapshot(
            readerSummary = "喜欢科技资讯",
            topFollowTopics = listOf("AI", "芯片"),
            topFollowTags = listOf("大模型"),
            notInterestedThemes = listOf("娱乐"),
            notInterestedSampleTitles = listOf("某八卦"),
        )
        val text = snapshot.toDisplayText()
        assertTrue(text.contains("读者总结"))
        assertTrue(text.contains("喜欢科技资讯"))
        assertTrue(text.contains("关注 Top 主题：AI、芯片"))
        assertTrue(text.contains("关注 Top 标签：大模型"))
        assertTrue(text.contains("不感兴趣主题：娱乐"))
        assertFalse(text.contains("某八卦"))
        assertFalse(text.contains("不感兴趣样例"))
    }

    @Test
    fun toDisplayText_appliesDisplayFormatterForSummary() {
        val snapshot = AiUserProfileHistorySnapshot(readerSummary = "喜欢AI资讯")
        val text = snapshot.toDisplayText()
        assertTrue(text.contains("喜欢 AI 资讯"))
    }

    @Test
    fun hasVisibleDiff_falseWhenAfterBlank() {
        assertFalse(
            AiUserProfileHistorySnapshot.hasVisibleDiff(
                before = null,
                after = AiUserProfileHistorySnapshot(),
            ),
        )
    }

    @Test
    fun hasVisibleDiff_trueWhenFirstProfile() {
        val after = AiUserProfileHistorySnapshot(readerSummary = "新画像")
        assertTrue(AiUserProfileHistorySnapshot.hasVisibleDiff(before = null, after = after))
    }

    @Test
    fun hasVisibleDiff_falseWhenSameText() {
        val snapshot = AiUserProfileHistorySnapshot(readerSummary = "相同")
        assertFalse(
            AiUserProfileHistorySnapshot.hasVisibleDiff(
                before = snapshot,
                after = snapshot.copy(),
            ),
        )
    }
}
