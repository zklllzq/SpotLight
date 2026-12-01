package com.xmankevin.lightspot.util

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ReleaseMinifyKeepRulesGuardTest {

    private fun repoFile(relative: String): File {
        val fromModule = File(relative)
        if (fromModule.isFile) return fromModule
        val fromRoot = SourceGuard.repoFile("app/$relative")
        if (fromRoot.isFile) return fromRoot
        return File("../app/$relative")
    }

    @Test
    fun releaseUsesOptimizeDefaultProguardFile() {
        val gradle = repoFile("build.gradle.kts").readCode()
        assertTrue(
            "AGP 9 禁止 proguard-android.txt，须用 proguard-android-optimize.txt",
            gradle.contains("getDefaultProguardFile(\"proguard-android-optimize.txt\")"),
        )
        assertTrue(
            "不得再引用 proguard-android.txt",
            !gradle.contains("getDefaultProguardFile(\"proguard-android.txt\")"),
        )
    }

    @Test
    fun proguardDoesNotBlanketKeepAppOrLibraries() {
        val rules = repoFile("proguard-rules.pro").readCode()
        val active = rules.lineSequence().map { it.trim() }.filterNot { it.startsWith("#") }.joinToString("\n")
        assertTrue("应用包不得整包 keep（会关掉 R8 优化与混淆）", !active.contains("-keep class com.xmankevin.lightspot.** { *; }"))
        assertTrue("不得再 keep Gson", !active.contains("com.google.gson"))
        assertTrue("不得整包 keep kotlin.**", !active.contains("class kotlin.** { *; }"))
        assertTrue("不得整包 keep kotlin.coroutines", !active.contains("-keep class kotlin.coroutines.** { *; }"))
        assertTrue("不得再 keep kotlin.reflect", !active.contains("kotlin.reflect"))
    }

    @Test
    fun proguardKeepsNameBoundMembersAndLineNumbers() {
        val rules = repoFile("proguard-rules.pro").readCode()
        assertTrue(
            "JNI 按名回调 onChunk 须保留",
            rules.contains("-keep interface com.xmankevin.lightspot.native.MnnNative\$StreamChunkListener") &&
                rules.contains("implements com.xmankevin.lightspot.native.MnnNative\$StreamChunkListener"),
        )
        val jni = repoFile("src/main/cpp/mnn_jni.cpp").readCode()
        assertTrue("JNI 侧回调名须与 keep 规则一致", jni.contains("GetMethodID(cls, \"onChunk\""))
        assertTrue("须保留行号便于 mapping 还原", rules.contains("-keepattributes SourceFile, LineNumberTable"))
        assertTrue("ViewModel 反射构造器须保留", rules.contains("class * extends androidx.lifecycle.ViewModel"))
        assertTrue(
            "须 keep Compose gestures",
            rules.contains("-keep class androidx.compose.foundation.gestures.** { *; }"),
        )
        assertTrue(
            "不得再 keep 已不存在的 PointerInputScopeImpl",
            !rules.contains("-keep class androidx.compose.ui.input.pointer.PointerInputScopeImpl"),
        )
    }

    @Test
    fun pdfReflectedMembers_keptUnderSameNames() {
        val rules = repoFile("proguard-rules.pro").readCode()
        val host = repoFile("src/main/java/com/xmankevin/lightspot/ui/business/ArticlePdfViewerHost.kt").readCode()
        assertTrue(
            "PDF 宿主反射的阅读器视图取值方法须 keep，否则正式包横竖屏恢复与回顶动画失效",
            rules.contains("class androidx.pdf.compose.PdfViewerState") &&
                rules.contains("androidx.pdf.view.PdfView getPdfView\$pdf_compose();") &&
                host.hasCode("getMethod(\"getPdfView\\\$pdf_compose\")"),
        )
        assertTrue(
            "PDF 宿主反射的惯性滚动器字段须 keep，否则正式包回顶停不住惯性",
            rules.contains("class androidx.pdf.view.PdfView") &&
                rules.contains("androidx.pdf.view.RelativeScroller scroller;") &&
                host.hasCode("getDeclaredField(\"scroller\")"),
        )
    }
}
