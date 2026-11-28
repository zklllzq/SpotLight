package com.xmankevin.lightspot.test.guard

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 单键 JSON DataStore 必须继承 JsonPreferenceStore，禁止再 private val jsonStore 持有；data/prefs 内不得再有独立 JSON 实例。
 * 列表型 store 已迁到 SQLite（见 [ListStoreSqlGuardTest]），不在此列。
 */
class JsonPreferenceStoreInheritGuardTest {

    @Test
    fun singleKeyStores_inheritJsonPreferenceStore() {
        val required = listOf(
            "data/prefs/WafChallengeRegistryDataStore.kt",
            "data/prefs/AiUserProfileDataStore.kt",
        )
        for (rel in required) {
            val src = SourceGuard.read(rel)
            assertTrue("$rel 必须 : JsonPreferenceStore", src.hasCode(": JsonPreferenceStore<"))
            assertTrue("$rel 不得再持有 jsonStore", !src.hasCode("private val jsonStore"))
        }
    }

    /** 多键 store 按键组合 [JsonPreferenceStore]；禁止再手写 JSON 解析。 */
    @Test
    fun multiKeyStores_composeJsonPreferenceStorePerJsonKey() {
        val composed = mapOf(
            "data/prefs/InboxTriageDataStore.kt" to listOf(
                "\"inbox_triage_home_snapshot_json\"",
                "\"inbox_triage_home_heaps_json\"",
                "\"inbox_triage_label_by_link\"",
                "\"inbox_triage_user_rules_json\"",
            ),
        )
        for ((rel, keys) in composed) {
            val src = SourceGuard.read(rel)
            assertTrue("$rel 必须组合 JsonPreferenceStore", src.hasCode("JsonPreferenceStore<"))
            for (key in keys) {
                assertTrue("$rel 键 $key 必须由 JsonPreferenceStore 承载（keyName = $key）", src.hasCode("keyName = $key,"))
            }
            assertTrue("$rel 不得再手写 decodeFromString", !src.hasCode("decodeFromString"))
            assertTrue("$rel 不得再手写 encodeToString", !src.hasCode("encodeToString"))
        }
    }

    /** data/prefs 内不得再有独立 `Json {}` / `Gson()`：统一 [JsonPreferenceStore.sharedJson]。 */
    @Test
    fun dataPrefs_noStandaloneJsonInstances() {
        val instance = Regex("""\bGson(Builder)?\s*\(|(^|[^.\w])Json\s*(\(\s*\w*\s*\))?\s*\{""")
        val hits = SourceGuard.relativePaths { rel, text ->
            rel.startsWith("data/prefs/") &&
                text.lineSequence()
                    .filterNot { line ->
                        val t = line.trimStart()
                        t.startsWith("//") || t.startsWith("*") || t.startsWith("/*")
                    }
                    .any { instance.containsMatchIn(it) }
        }
        assertTrue("data/prefs 内仍有独立 JSON 实例: $hits", hits.isEmpty())
    }
}
