package com.xmankevin.lightspot.util

import com.xmankevin.lightspot.test.guard.SourceGuard

import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * 读 assembleRelease 产出的 mapping.txt。
 * 未打 Release 时 skip，避免只跑单测变红。
 *
 * 策略：应用类参与混淆；只有按名字绑定的成员（JNI native 所在类、C++ 按名回调的接口）保持原名。
 */
class ReleaseMinifyMappingGuardTest {

    private fun mappingFile(): File {
        val candidates = listOf(
            File("build/outputs/mapping/release/mapping.txt"),
            SourceGuard.repoFile("app/build/outputs/mapping/release/mapping.txt"),
            File("../app/build/outputs/mapping/release/mapping.txt"),
        )
        return candidates.firstOrNull { it.isFile } ?: candidates.first()
    }

    private val classLine = Regex("""^(com\.xmankevin\.lightspot\.\S+) -> (\S+):$""")

    @Test
    fun jniBoundNamesSurviveWhileAppIsObfuscated() {
        val mapping = mappingFile()
        assumeTrue("先跑 :app:assembleRelease 才会有 mapping.txt", mapping.isFile)
        val classes = mapping.useLines { lines ->
            lines.mapNotNull { classLine.find(it)?.destructured?.let { (from, to) -> from to to } }.toMap()
        }

        val mustKeepNames = listOf(
            "com.xmankevin.lightspot.native.MnnNative",
            "com.xmankevin.lightspot.native.MnnEmbeddingNative",
            "com.xmankevin.lightspot.native.MnnNative\$StreamChunkListener",
            "com.xmankevin.lightspot.data.llm.aisearch.PackedVectorIndex",
        )
        mustKeepNames.forEach { fqcn ->
            val target = classes[fqcn]
            assertTrue("$fqcn 不得被 R8 rename/repackage（JNI 按名绑定），实际 -> $target", target == null || target == fqcn)
        }

        val renamed = classes.count { (from, to) -> from != to }
        assertTrue(
            "应用类须参与混淆：${classes.size} 个里只改名 $renamed 个，疑似又整包 keep 了",
            classes.size > 500 && renamed * 10 >= classes.size * 9,
        )
    }
}
