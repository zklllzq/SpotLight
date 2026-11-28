package com.xmankevin.lightspot.data.llm.engine

import android.system.Os
import com.xmankevin.lightspot.native.MnnNative
import java.io.File

/** 进程启动时加载 JNI 并初始化 MNN 数据目录。装配层不得再直接点 [MnnNative]。 */
object MnnRuntimeBootstrap {
    private val SystemAdspDirs = listOf("/vendor/lib/rfsa/adsp", "/system/lib/rfsa/adsp")

    /** [nativeLibDir] 取自 `ApplicationInfo.nativeLibraryDir`，平台允许为 null；为空时只用系统 DSP 目录。 */
    fun initIfNeeded(filesDir: File, nativeLibDir: String?) {
        val adsp = (listOfNotNull(nativeLibDir?.takeIf { it.isNotBlank() }) + SystemAdspDirs).joinToString(";")
        runCatching { Os.setenv("ADSP_LIBRARY_PATH", adsp, true) }
        if (!MnnNative.ensureLoaded()) return
        val mnnDataDir = File(filesDir, "mnn_data").apply { mkdirs() }
        MnnNative.initMnn(mnnDataDir.absolutePath)
    }
}
