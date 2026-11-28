package com.xmankevin.lightspot.cli

import android.content.Context
import java.io.File

/**
 * 落盘基线：只看磁盘文件，不把内存旗标当落盘。
 */
object CliPersistSnapshot {
    fun capture(context: Context): Map<String, String> {
        val out = linkedMapOf<String, String>()
        listOf(
            File(context.filesDir, "datastore"),
            File(context.filesDir, "databases"),
            context.filesDir,
            context.noBackupFilesDir,
        ).forEach { root ->
            if (!root.exists()) return@forEach
            root.walkTopDown()
                .maxDepth(3)
                .filter { it.isFile }
                .forEach { file ->
                    out[file.absolutePath] = "${file.length()}:${file.lastModified()}"
                }
        }
        return out
    }
}
