package com.xmankevin.lightspot.core.migration

import android.content.Context
import java.io.File
import java.io.FileOutputStream

/**
 * 迁移账本双代槽位：独立文件 + fsync，不走 SharedPreferences XML。
 * ColorOS 会把 prefs 多行字符串在 `</string>` 前塞缩进空格，导致 checksum 跨进程失败。
 */
class FileMigrationSlotBackend(
    private val dir: File,
) : MigrationSlotBackend {

    override fun readActiveSlotName(): String? {
        val raw = readText(File(dir, ACTIVE_NAME))?.trim()
        return raw.takeIf { it == "a" || it == "b" }
    }

    override fun readSlot(slot: String): String? = readText(File(dir, slotFileName(slot)))

    override fun writeSlot(slot: String, encoded: String): Boolean =
        writeAtomic(File(dir, slotFileName(slot)), encoded)

    override fun writeActiveSlotName(slot: String): Boolean =
        writeAtomic(File(dir, ACTIVE_NAME), slot.trim())

    private fun readText(file: File): String? {
        if (!file.isFile) return null
        return runCatching { file.readText(Charsets.UTF_8) }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    private fun writeAtomic(file: File, content: String): Boolean {
        return try {
            dir.mkdirs()
            val tmp = File(dir, file.name + ".tmp")
            FileOutputStream(tmp).use { fos ->
                fos.write(content.toByteArray(Charsets.UTF_8))
                fos.flush()
                fos.fd.sync()
            }
            if (file.exists() && !file.delete()) return false
            if (!tmp.renameTo(file)) {
                tmp.copyTo(file, overwrite = true)
                tmp.delete()
                file.isFile
            } else {
                true
            }
        } catch (_: Exception) {
            false
        }
    }

    companion object {
        const val DIR_NAME = "migration_ledger"
        private const val ACTIVE_NAME = "active"

        fun slotFileName(slot: String): String = "slot_$slot"

        fun from(context: Context): FileMigrationSlotBackend {
            val dir = File(context.filesDir, DIR_NAME)
            dir.mkdirs()
            val backend = FileMigrationSlotBackend(dir)
            migrateFromSharedPreferencesIfNeeded(context, backend)
            return backend
        }

        fun migrateFromSharedPreferencesIfNeeded(
            context: Context,
            backend: FileMigrationSlotBackend,
        ) {
            val hasFileLedger = !backend.readSlot("a").isNullOrBlank() ||
                !backend.readSlot("b").isNullOrBlank()
            if (hasFileLedger) {
                clearLegacyPrefSlots(context)
                return
            }
            val prefs = context.getSharedPreferences(
                MigrationStateBootstrap.PREFS_NAME,
                Context.MODE_PRIVATE,
            )
            val slotA = prefs.getString(SharedPreferencesMigrationSlotBackend.KEY_SLOT_A, null)
            val slotB = prefs.getString(SharedPreferencesMigrationSlotBackend.KEY_SLOT_B, null)
            if (slotA.isNullOrBlank() && slotB.isNullOrBlank()) return
            slotA?.let { trimmed ->
                val value = trimmed.trimEnd { ch -> ch == ' ' || ch == '\t' }
                if (value.isNotBlank()) backend.writeSlot("a", value)
            }
            slotB?.let { trimmed ->
                val value = trimmed.trimEnd { ch -> ch == ' ' || ch == '\t' }
                if (value.isNotBlank()) backend.writeSlot("b", value)
            }
            prefs.getString(SharedPreferencesMigrationSlotBackend.KEY_ACTIVE, null)
                ?.trim()
                ?.takeIf { it == "a" || it == "b" }
                ?.let { backend.writeActiveSlotName(it) }
            clearLegacyPrefSlots(context)
        }

        private fun clearLegacyPrefSlots(context: Context) {
            context.getSharedPreferences(MigrationStateBootstrap.PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .remove(SharedPreferencesMigrationSlotBackend.KEY_ACTIVE)
                .remove(SharedPreferencesMigrationSlotBackend.KEY_SLOT_A)
                .remove(SharedPreferencesMigrationSlotBackend.KEY_SLOT_B)
                .commitMigrationWatermark()
        }
    }
}
