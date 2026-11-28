package com.xmankevin.lightspot.native

import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class CpuWeightPrefetchSourceTest {

    @Test
    fun generatePrefetchesCpuWeightWithFadviseWillneed() {
        val src = locate("mnn_jni.cpp").readCode()
        assertTrue(src.contains("prefetchCpuWeightPages"))
        assertTrue(src.contains("POSIX_FADV_WILLNEED"))
        assertTrue(src.contains("prefetchCpuWeightPages(\"generate\")"))
        assertTrue(src.contains("g_cpu_weight_path"))
        assertTrue("禁止再对权重做整文件触页", !src.contains("touchedPages"))
        assertTrue(!src.contains("MAP_SHARED"))
    }

    private fun locate(name: String): File = listOf(
        SourceGuard.repoFile("app/src/main/cpp/$name"),
        SourceGuard.repoFile("app/src/main/cpp/$name"),
        File("../app/src/main/cpp/$name"),
    ).firstOrNull { it.isFile } ?: error("找不到 $name")
}
