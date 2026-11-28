package com.xmankevin.lightspot.data.json

import com.xmankevin.lightspot.data.llm.inference.InferenceExecutionReport
import com.xmankevin.lightspot.data.llm.inference.InferenceExecutionRuntimeSnapshot
import com.xmankevin.lightspot.data.prefs.core.JsonPreferenceStore
import com.xmankevin.lightspot.test.guard.SourceGuard
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 回归：旧 JSON 缺字段时 Kotlin 非空属性必须落默认值，不得为 null。
 *
 * 线上表现（2026-09-17 debug log）：打开「推理任务详情」时
 * `InferenceExecutionReport.formatThermalDetailLines` 对 `thermalTier` 调 `isBlank` 抛 NPE，
 * 因为 v14810 之前写入的历史记录 JSON 里没有 `thermalTier` 字段。本测试一律从 **JSON 文本** 出发。
 */
class LightSpotJsonDefaultsTest {

    private val json = LightSpotJsonEngine.shared

    @Serializable
    private data class Sample(
        val required: String,
        val withDefault: String = "fallback",
        val nullable: String? = null,
        val count: Int = 7,
        val flag: Boolean = true,
        val items: List<String> = emptyList(),
    )

    @Serializable
    private data class Renamed(
        @SerialName("snake_case") val camelCase: String = "default",
    )

    @Serializable
    private data class Outer(val inner: Sample, val label: String = "outer")

    @Serializable
    private enum class Mode { A, B }

    @Serializable
    private data class WithEnum(val mode: Mode = Mode.A)

    @Test
    fun `missing field falls back to kotlin default instead of null`() {
        val decoded = json.decodeFromString(Sample.serializer(), """{"required":"a"}""")
        assertEquals("a", decoded.required)
        assertEquals("fallback", decoded.withDefault)
        assertNull(decoded.nullable)
        assertEquals(7, decoded.count)
        assertTrue(decoded.flag)
        assertEquals(emptyList<String>(), decoded.items)
    }

    @Test
    fun `explicit json null on defaulted field also falls back to kotlin default`() {
        val decoded = json.decodeFromString(Sample.serializer(), """{"required":"a","withDefault":null}""")
        assertEquals("fallback", decoded.withDefault)
    }

    @Test
    fun `unknown enum value falls back to default`() {
        assertEquals(Mode.A, json.decodeFromString(WithEnum.serializer(), """{"mode":"ZZZ"}""").mode)
    }

    @Test
    fun `unknown keys are ignored`() {
        val decoded = json.decodeFromString(Sample.serializer(), """{"required":"a","future":{"x":1}}""")
        assertEquals("a", decoded.required)
    }

    @Test
    fun `quoted numbers and booleans are accepted`() {
        val decoded = json.decodeFromString(Sample.serializer(), """{"required":"a","count":"3","flag":"false"}""")
        assertEquals(3, decoded.count)
        assertEquals(false, decoded.flag)
    }

    @Test
    fun `complete json keeps every value`() {
        val raw = """{"required":"a","withDefault":"b","nullable":"c","count":1,"flag":false,"items":["x"]}"""
        assertEquals(Sample("a", "b", "c", 1, false, listOf("x")), json.decodeFromString(Sample.serializer(), raw))
    }

    @Test
    fun `missing non-null field without default throws so decode can fall back`() {
        val error = runCatching { json.decodeFromString(Sample.serializer(), """{"withDefault":"b"}""") }
            .exceptionOrNull()
        assertTrue("应抛 SerializationException，实际：$error", error is SerializationException)
    }

    @Test
    fun `JsonPreferenceStore decode falls back to default on unrecoverable json`() {
        val default = Sample(required = "default")
        var reported: Throwable? = null
        val decoded = JsonPreferenceStore.decode(
            raw = """{"withDefault":"b"}""",
            serializer = Sample.serializer(),
            default = default,
            onDecodeError = { _, e -> reported = e },
        )
        assertEquals(default, decoded)
        assertTrue("应上报解码失败", reported is SerializationException)
    }

    @Test
    fun `serial name is honored when filling defaults`() {
        assertEquals("default", json.decodeFromString(Renamed.serializer(), "{}").camelCase)
        assertEquals("v", json.decodeFromString(Renamed.serializer(), """{"snake_case":"v"}""").camelCase)
    }

    @Test
    fun `nested objects also get defaults`() {
        val decoded = json.decodeFromString(Outer.serializer(), """{"inner":{"required":"a"}}""")
        assertEquals("fallback", decoded.inner.withDefault)
        assertEquals("outer", decoded.label)
    }

    @Test
    fun `round trip keeps equality and omits nulls`() {
        val original = Sample("a", "b", null, 1, false, listOf("x", "y"))
        val encoded = json.encodeToString(Sample.serializer(), original)
        assertTrue("null 字段不落盘: $encoded", !encoded.contains("nullable"))
        assertTrue("默认值照写: $encoded", encoded.contains("\"withDefault\":\"b\""))
        assertEquals(original, json.decodeFromString(Sample.serializer(), encoded))
    }

    @Test
    fun `legacy inference snapshot without thermalTier no longer crashes report`() {
        val legacyJson = """
            {"deviceModel":"m","osVersion":"o","appVersionName":"v","appVersionCode":"1",
             "cpuCores":8,"availMemGb":"1.0","totalMemGb":"8.0","lowMemory":false,
             "thermalStatus":"正常","thermalStatusShort":"发热正常"}
        """.trimIndent()
        val snap = json.decodeFromString(InferenceExecutionRuntimeSnapshot.serializer(), legacyJson)
        assertEquals("", snap.thermalTier)
        assertNull(snap.battTempC)
        assertNull(snap.cpuCapRatio)
        assertEquals(emptyList<String>(), InferenceExecutionReport.formatThermalDetailLines(snap))
    }

    /** 同名成员会遮蔽顶层工具：曾因私有 `parseJsonObjectOrNull` 调「自己」无限递归，冷启动栈溢出崩溃。 */
    @Test
    fun `json tree helpers are never shadowed by same-named functions`() {
        val helpers = Regex("""fun\s+(?:[\w?]+\.)?(\w+)\s*\(""").findAll(SourceGuard.read("data/json/JsonTree.kt"))
            .map { it.groupValues[1] }
            .toSet()
        assertTrue("守卫锚点失效：JsonTree 工具函数为空", helpers.size >= 10)
        val declaration = Regex("""fun\s+(?:[\w?]+\.)?(${helpers.joinToString("|")})\s*\(""")
        val offenders = SourceGuard.relativePaths { rel, text ->
            rel != "data/json/JsonTree.kt" && declaration.containsMatchIn(text)
        }
        assertEquals("与 JsonTree 工具同名的函数：$offenders", emptySet<String>(), offenders)
    }

    @Test
    fun `no Gson and no ad-hoc Json instance outside LightSpotJsonEngine`() {
        val gson = Regex("""com\.google\.gson|(^|[^.\w])(Gson|GsonBuilder)\(\)""")
        val adHocJson = Regex("""(^|[^.\w])Json\s*(\(\s*\w*\s*\))?\s*\{""")
        val offenders = SourceGuard.relativePaths { rel, text ->
            rel != "data/json/LightSpotJsonEngine.kt" &&
                text.lineSequence()
                    .filterNot { line ->
                        val t = line.trimStart()
                        t.startsWith("//") || t.startsWith("*") || t.startsWith("/*")
                    }
                    .any { gson.containsMatchIn(it) || adHocJson.containsMatchIn(it) }
        }
        assertEquals(
            "落盘/网络 JSON 必须走 LightSpotJsonEngine（否则缺字段默认值、宽松读法不一致）；越界文件：$offenders",
            emptySet<String>(),
            offenders,
        )
    }
}
