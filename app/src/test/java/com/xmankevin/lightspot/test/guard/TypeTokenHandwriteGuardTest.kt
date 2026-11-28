package com.xmankevin.lightspot.test.guard

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 序列化器只许经编译期生成入口取得（`X.serializer()` / [com.xmankevin.lightspot.data.prefs.core.JsonPreferenceStore.serializerOf]）；
 * 禁止 Gson `TypeToken` 回潮，禁止 `serializer(typeOf<…>())` 之类运行时反射查找（混淆后易失配）。
 */
class TypeTokenHandwriteGuardTest {
    @Test
    fun mainSources_resolveSerializersAtCompileTimeOnly() {
        val reflective = Regex("""\bTypeToken\b|serializer\(\s*typeOf<|serializerOrNull\(|serializersModule\.serializer""")
        val hits = SourceGuard.relativePaths { _, text ->
            text.lineSequence()
                .filterNot { line ->
                    val t = line.trimStart()
                    t.startsWith("//") || t.startsWith("*") || t.startsWith("/*")
                }
                .any { reflective.containsMatchIn(it) }
        }
        assertTrue("存在运行时反射取序列化器: $hits", hits.isEmpty())
    }
}
