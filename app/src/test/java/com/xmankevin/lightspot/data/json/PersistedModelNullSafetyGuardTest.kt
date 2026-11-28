package com.xmankevin.lightspot.data.json

import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import kotlinx.serialization.KSerializer
import kotlinx.serialization.serializerOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.reflect.KVisibility
import kotlin.reflect.full.createType
import kotlin.reflect.full.memberProperties
import kotlin.reflect.jvm.isAccessible

/**
 * 全量兜底：data 层每个顶层 `@Serializable data class` 都必须满足「缺字段解码后，非空属性不会是 null」。
 * 2026-09-17 的 `thermalTier` 崩溃即「旧 JSON 缺字段 → 非空属性为 null」。
 *
 * 判定：用 `{}` 经 [LightSpotJsonEngine.shared] 解码
 * - 抛异常 → 合格（`JsonPreferenceStore.decode` 会 catch 并回落 default）；
 * - 解码成功 → 所有非空属性必须真的非空。
 */
class PersistedModelNullSafetyGuardTest {

    private data class Offender(val className: String, val nullProperties: List<String>)

    @Test
    fun everyDataLayerModel_decodesWithoutNullInNonNullProperties() {
        val serializable = dataLayerTopLevelDataClasses().mapNotNull { fqn -> serializerOf(fqn)?.let { fqn to it } }
        assertTrue(
            "守卫锚点失效：data 层 @Serializable 顶层模型扫到 ${serializable.size} 个",
            serializable.size > 50,
        )
        assertTrue(
            "须覆盖线上崩过的 InferenceExecutionRuntimeSnapshot",
            serializable.any { it.first.endsWith("InferenceExecutionRuntimeSnapshot") },
        )

        val offenders = serializable.mapNotNull { (fqn, serializer) -> inspect(fqn, serializer) }
        assertEquals(
            buildString {
                appendLine("以下模型解码后非空属性为 null（缺字段时会在使用点抛 NPE）：")
                offenders.forEach { appendLine("  ${it.className}: ${it.nullProperties.joinToString()}") }
            },
            emptyList<Offender>(),
            offenders,
        )
    }

    private fun serializerOf(fqn: String): KSerializer<Any?>? {
        val kClass = runCatching { Class.forName(fqn).kotlin }.getOrNull() ?: return null
        if (kClass.typeParameters.isNotEmpty()) return null
        return runCatching { serializerOrNull(kClass.createType()) }.getOrNull()
    }

    private fun inspect(fqn: String, serializer: KSerializer<Any?>): Offender? {
        val kClass = Class.forName(fqn).kotlin
        val decoded = runCatching { LightSpotJsonEngine.shared.decodeFromString(serializer, "{}") }.getOrNull() ?: return null
        val nullNonNullProps = kClass.memberProperties
            .filter { it.visibility == KVisibility.PUBLIC && !it.returnType.isMarkedNullable }
            .mapNotNull { property ->
                val value = runCatching {
                    property.isAccessible = true
                    property.getter.call(decoded)
                }.getOrNull()
                property.name.takeIf { value == null }
            }
        return if (nullNonNullProps.isEmpty()) null else Offender(fqn, nullNonNullProps)
    }

    /** 顶层 `data class`（不含嵌套/泛型/私有内部声明）；行首无缩进即视为顶层。 */
    private fun dataLayerTopLevelDataClasses(): List<String> {
        val declaration = Regex("""^(?:internal\s+)?data class (\w+)\s*[(<]""")
        return SourceGuard.listUnder("data")
            .flatMap { file ->
                val text = file.readCode()
                val pkg = Regex("""^package (\S+)""", RegexOption.MULTILINE)
                    .find(text)?.groupValues?.get(1) ?: return@flatMap emptyList()
                text.lineSequence()
                    .mapNotNull { declaration.find(it)?.groupValues?.get(1) }
                    .map { "$pkg.$it" }
                    .toList()
            }
            .distinct()
            .sorted()
    }
}
