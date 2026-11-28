package com.xmankevin.lightspot.data.prefs.core

import com.xmankevin.lightspot.data.prefs.ConfigExportImport
import com.xmankevin.lightspot.data.prefs.ConfigImportStoreRegistry
import com.xmankevin.lightspot.data.prefs.ExportedConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.reflect.full.findAnnotation
import kotlin.reflect.full.memberProperties

class JsonPreferenceStoreTest {

    @Test
    fun decode_blankAndGarbage_returnsDefault() {
        val type = JsonPreferenceStore.serializerOf<List<String>>()
        val default = emptyList<String>()
        assertEquals(default, JsonPreferenceStore.decode(null, type, default))
        assertEquals(default, JsonPreferenceStore.decode("", type, default))
        assertEquals(default, JsonPreferenceStore.decode("{not-json", type, default))
    }

    @Test
    fun decode_validJson_roundTripsList() {
        val type = JsonPreferenceStore.serializerOf<List<String>>()
        val default = emptyList<String>()
        assertEquals(listOf("a", "b"), JsonPreferenceStore.decode("""["a","b"]""", type, default))
    }

    @Test
    fun decode_garbage_invokesOnDecodeErrorWithRawJson() {
        val type = JsonPreferenceStore.serializerOf<Map<String, Long>>()
        var seen: Pair<String?, Throwable>? = null
        val out = JsonPreferenceStore.decode("{not-json", type, emptyMap<String, Long>()) { json, e ->
            seen = json to e
        }
        assertEquals(emptyMap<String, Long>(), out)
        assertEquals("{not-json", seen?.first)
        assertNotNull(seen?.second)
    }
}

class ExportableStoreRegistryTest {

    private class FakeStore(override val storeId: String) : ExportableStore

    @Test
    fun schemaDispatch_currentAndUnsupported() {
        assertEquals(
            SchemaDispatch.Current,
            ExportableStoreRegistry.dispatchSchemaVersion(0, 1),
        )
        assertEquals(
            SchemaDispatch.Current,
            ExportableStoreRegistry.dispatchSchemaVersion(1, 1),
        )
        assertEquals(
            SchemaDispatch.Unsupported,
            ExportableStoreRegistry.dispatchSchemaVersion(2, 1),
        )
    }

    @Test
    fun registry_derivesKnownKeysFromStoresPlusIgnoredLegacy() {
        val registry = ExportableStoreRegistry(
            stores = listOf(FakeStore("a"), FakeStore("b")),
            ignoredLegacyKeys = setOf("legacy"),
        )
        assertEquals(setOf("a", "b", "legacy"), registry.knownTopLevelKeys)
        assertEquals("a", registry.handlerFor("a")?.storeId)
        assertNull(registry.handlerFor("legacy"))
        assertTrue(registry.isKnownTopLevelKey("legacy"))
        assertFalse(registry.isKnownTopLevelKey("zzz"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun registry_rejectsDuplicateStoreIds() {
        ExportableStoreRegistry(listOf(FakeStore("a"), FakeStore("a")))
    }

    @Test
    fun configImportRegistry_unknownTopLevelKeyIsSkippedAndKnownKeysStay() {
        val registry = ConfigImportStoreRegistry.registry
        assertFalse(registry.isKnownTopLevelKey("future_store_xyz"))
        assertTrue(registry.isKnownTopLevelKey("favorite_links"))
        assertTrue(registry.isKnownTopLevelKey("schema_version"))
        assertTrue(registry.isKnownTopLevelKey("article_summaries"))
        assertNull("旧包废弃字段不得有 handler", registry.handlerFor("article_summaries"))
        assertNotNull(registry.handlerFor("read_later"))
        assertNotNull(registry.handlerFor("podcast_settings"))
        assertNotNull(registry.handlerFor("inference_task_history"))
    }

    @Test
    fun configImportRegistry_coversEveryExportedConfigTopLevelKey() {
        val exportedKeys = ExportedConfig::class.memberProperties
            .mapNotNull { it.findAnnotation<kotlinx.serialization.SerialName>()?.value }
            .toSet()
        assertTrue("守卫锚点失效：ExportedConfig 一个 @SerialName 都没扫到", exportedKeys.size > 10)
        val registry = ConfigImportStoreRegistry.registry
        val missing = exportedKeys.filter { registry.handlerFor(it) == null }
        assertTrue("ExportedConfig 顶层键缺 handler: $missing", missing.isEmpty())
    }

    @Test
    fun finishMessage_reportsSkippedCount() {
        assertEquals("已导入配置并覆盖", ConfigImportResult.ok().finishMessage())
        assertEquals(
            "已导入配置并覆盖，跳过 2 项未知配置",
            ConfigImportResult.ok(2).finishMessage(),
        )
    }

    @Test
    fun exportedConfig_schemaVersion_matchesVersionField() {
        assertEquals(1, ExportedConfig(version = 1).schemaVersion)
        assertEquals(0, ExportedConfig(version = 0).schemaVersion)
    }

    @Test
    fun exportedConfig_toJson_writesSchemaVersionAndRoundTrips() {
        val json = ConfigExportImport.toJson(ExportedConfig(version = 1))
        assertTrue(json.contains("\"schema_version\":1"))
        assertTrue(json.contains("\"version\":1"))
        val parsed = ConfigExportImport.fromJson(json)
        assertNotNull(parsed)
        assertEquals(1, parsed!!.version)
        assertEquals(1, parsed.schemaVersion)
    }

    @Test
    fun exportedConfig_legacyJsonWithoutSchemaVersion_stillParses() {
        val parsed = ConfigExportImport.fromJson("""{"version":1,"favorite_links":[]}""")
        assertNotNull(parsed)
        assertEquals(1, parsed!!.version)
        assertEquals(1, parsed.schemaVersion)
    }
}
