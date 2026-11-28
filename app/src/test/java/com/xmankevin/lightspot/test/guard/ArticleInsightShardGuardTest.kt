package com.xmankevin.lightspot.test.guard

import org.junit.Assert.assertTrue
import org.junit.Test

/** ArticleInsight 整表键须拆成文件分片，DataStore 不得再长期持有 article_insight_map。 */
class ArticleInsightShardGuardTest {

    @Test
    fun articleInsightUsesKeyedJsonShards() {
        val store = SourceGuard.read("data/prefs/ArticleInsightDataStore.kt")
        val shards = SourceGuard.read("data/prefs/KeyedJsonShardStore.kt")
        val step = SourceGuard.read("core/migration/LightSpotV14903Migration.kt")
        assertTrue(shards.hasCode("class KeyedJsonShardStore"))
        assertTrue(store.hasCode("KeyedJsonShardStore<ArticleInsight>"))
        assertTrue(store.hasText("article_insight_shards"))
        assertTrue(store.hasCode("migrateWholeMapToShardsIfNeeded"))
        assertTrue(step.hasText("article_insight_shard_v14903"))
    }
}
