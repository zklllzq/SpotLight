package com.xmankevin.lightspot.data.insight

import com.xmankevin.lightspot.data.prefs.sql.ListSqlStore
import androidx.test.core.app.ApplicationProvider
import com.xmankevin.lightspot.data.prefs.AiUserProfileDataStore
import com.xmankevin.lightspot.data.prefs.TopicClassificationDataStore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

import com.xmankevin.lightspot.data.insight.profile.AiUserProfile
import com.xmankevin.lightspot.data.insight.profile.FollowAttentionMatchSnapshot
import com.xmankevin.lightspot.data.insight.profile.effectiveSliceFromSources
/** effectiveSlice 矩阵：B 空 + 快照 / 仅 C / 画像 B 优先。 */
@RunWith(RobolectricTestRunner::class)
class AiUserProfileConsumerEffectiveSliceTest {

    @Test
    fun effectiveSlice_profileWithBLayer_ignoresSnapshot() {
        val profile = AiUserProfile(
            topFollowTopics = listOf("画像主题"),
            topFollowTags = listOf("画像标签"),
            followTopicCount = 1,
            followTagMappingCount = 2,
        )
        val snapshot = FollowAttentionMatchSnapshot(
            topFollowTopics = listOf("快照主题"),
            topFollowTags = listOf("快照标签"),
            followTopicCount = 9,
            followTagMappingCount = 8,
        )
        val slice = effectiveSliceFromSources(profile, snapshot, rankTopicCount = 0, rankTagCount = 0)
        assertEquals(setOf("画像主题"), slice.topicNamesForMatch)
        assertEquals(setOf("画像标签"), slice.tagsForMatch)
        assertEquals(1, slice.topicFollowCount)
    }

    @Test
    fun effectiveSlice_emptyBLayerWithSnapshot_usesSnapshot() {
        val profile = AiUserProfile(
            readerSummary = "仅有 A 层",
            generatedAtMillis = 1L,
            followTopicCount = 4,
            followTagMappingCount = 6,
        )
        val snapshot = FollowAttentionMatchSnapshot(
            topFollowTopics = listOf("人工智能"),
            topFollowTags = listOf("大模型"),
            followTopicCount = 3,
            followTagMappingCount = 7,
            updatedAtMillis = 100L,
        )
        val slice = effectiveSliceFromSources(profile, snapshot, rankTopicCount = 99, rankTagCount = 88)
        assertEquals(setOf("人工智能"), slice.topicNamesForMatch)
        assertEquals(setOf("大模型"), slice.tagsForMatch)
        assertEquals(3, slice.topicFollowCount)
        assertEquals(7, slice.tagFollowCount)
    }

    @Test
    fun effectiveSlice_emptyBLayerNoSnapshot_usesProfileCountsThenRank() {
        val profile = AiUserProfile(
            readerSummary = "summary",
            followTopicCount = 5,
            followTagMappingCount = 0,
        )
        val slice = effectiveSliceFromSources(profile, snapshot = null, rankTopicCount = 11, rankTagCount = 22)
        assertTrue(slice.topicNamesForMatch.isEmpty())
        assertTrue(slice.tagsForMatch.isEmpty())
        assertEquals(5, slice.topicFollowCount)
        assertEquals(22, slice.tagFollowCount)
    }

    @Test
    fun effectiveSlice_robolectricDataStores_emptyBLayer_readsSnapshotFromDisk() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val profileDs = AiUserProfileDataStore(ctx)
        val topicDs = TopicClassificationDataStore(ctx, ListSqlStore(ctx))
        profileDs.setProfile(
            AiUserProfile(
                readerSummary = "读者画像",
                generatedAtMillis = 1_700_000_000_000L,
            ),
        )
        topicDs.setFollowAttentionMatchSnapshot(
            FollowAttentionMatchSnapshot(
                topFollowTopics = listOf("芯片"),
                topFollowTags = listOf("半导体"),
                followTopicCount = 2,
                followTagMappingCount = 5,
                updatedAtMillis = 1_700_000_000_100L,
            ),
        )
        val slice = effectiveSliceFromSources(
            profile = profileDs.getProfile(),
            snapshot = topicDs.getFollowAttentionMatchSnapshot(),
            rankTopicCount = 0,
            rankTagCount = 0,
        )
        assertEquals(setOf("芯片"), slice.topicNamesForMatch)
        assertEquals(setOf("半导体"), slice.tagsForMatch)
    }
}
