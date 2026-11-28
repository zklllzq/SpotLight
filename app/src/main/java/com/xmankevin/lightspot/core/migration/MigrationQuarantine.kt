package com.xmankevin.lightspot.core.migration

import android.content.Context
import java.io.File

/**
 * 同盘隔离区：破坏性删除前先 rename；终态提交成功后才 GC。
 */
object MigrationQuarantine {
    const val DIR_NAME = "migration_quarantine"

    fun dir(context: Context): File = File(context.filesDir, DIR_NAME).apply { mkdirs() }

    fun isolateFile(context: Context, source: File, name: String): Boolean {
        if (!source.exists()) return true
        val dest = File(dir(context), name)
        dest.parentFile?.mkdirs()
        if (dest.exists()) dest.deleteRecursively()
        return source.renameTo(dest) || runCatching {
            source.copyRecursively(dest, overwrite = true)
            source.deleteRecursively()
            true
        }.getOrDefault(false)
    }

    fun isolateSqlite(context: Context, dbFile: File, name: String): Boolean {
        var ok = isolateFile(context, dbFile, name)
        listOf("-wal", "-shm", "-journal").forEach { suffix ->
            val extra = File(dbFile.path + suffix)
            if (extra.exists()) {
                ok = isolateFile(context, extra, name + suffix) && ok
            }
        }
        return ok
    }

    fun gcNamed(context: Context, name: String) {
        File(dir(context), name).takeIf { it.exists() }?.deleteRecursively()
        listOf("-wal", "-shm", "-journal").forEach { suffix ->
            File(dir(context), name + suffix).takeIf { it.exists() }?.delete()
        }
    }

    fun gc(context: Context) {
        val q = File(context.filesDir, DIR_NAME)
        if (q.exists()) q.deleteRecursively()
    }
}
