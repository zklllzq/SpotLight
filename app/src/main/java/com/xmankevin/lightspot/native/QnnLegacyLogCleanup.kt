package com.xmankevin.lightspot.native

import android.content.Context
import java.io.File

/** 升级时删除历史 QNN 诊断落盘（两包各自 filesDir）。 */
object QnnLegacyLogCleanup {

    fun deleteStaleFiles(context: Context) {
        val mnnData = File(context.filesDir, "mnn_data")
        listOf(
            File(mnnData, "qnn_env.log"),
            File(mnnData, "qnn_probe.log"),
            File(context.filesDir, "qnn_probe.log"),
        ).forEach { f ->
            runCatching { if (f.isFile) f.delete() }
        }
    }
}
