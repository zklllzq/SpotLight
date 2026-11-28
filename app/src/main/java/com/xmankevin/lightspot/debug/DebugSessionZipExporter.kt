package com.xmankevin.lightspot.debug

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import com.xmankevin.lightspot.BuildConfig
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class DebugSessionExportResult(
    val ok: Boolean,
    val fileName: String? = null,
    val displayPath: String? = null,
    val message: String,
)

private class WrittenZip(
    val bytes: ByteArray,
    val publicDownload: Boolean,
)

object DebugSessionZipExporter {
    private const val TAG = "DebugSessionZipExporter"

    fun exportRecent24h(context: Context): DebugSessionExportResult {
        if (!BuildConfig.DEBUG) {
            return DebugSessionExportResult(false, message = "只有调试包可以导出。")
        }
        val dir = DebugSessionDiskLog.sessionDirOrNull()
            ?: return DebugSessionExportResult(false, message = "日志目录还没准备好。")
        val now = System.currentTimeMillis()
        val selected = DebugSessionStorePolicy.selectRecentByMtime(
            DebugSessionDiskLog.listShardMetas(),
            now,
        )
        if (selected.isEmpty()) {
            return DebugSessionExportResult(false, message = "近 24 小时没有日志文件。")
        }
        val protect = selected.map { it.name }.toSet()
        DebugSessionDiskLog.setZipProtectNames(protect)
        DebugSessionDiskLog.pauseWrites()
        return try {
            val zipBytes = ByteArrayOutputStream().use { raw ->
                ZipOutputStream(raw).use { zip ->
                    for (meta in selected) {
                        val file = File(dir, meta.name)
                        if (!file.isFile) continue
                        zip.putNextEntry(ZipEntry(meta.name))
                        file.inputStream().use { it.copyTo(zip) }
                        zip.closeEntry()
                    }
                }
                raw.toByteArray()
            }
            val writtenSha = DebugSessionStorePolicy.sha256Hex(zipBytes)
            val fileName = "SpotLight-session-${SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())}.zip"
            val written = writeAndReread(context, fileName, zipBytes)
                ?: return DebugSessionExportResult(false, message = "没有写进下载目录。")
            val displayPath = DebugSessionStorePolicy.exportToastPath(fileName, written.publicDownload)
            val rereadSha = DebugSessionStorePolicy.sha256Hex(written.bytes)
            if (!DebugSessionStorePolicy.shouldClearSession(writtenSha, rereadSha)) {
                return DebugSessionExportResult(
                    ok = false,
                    fileName = fileName,
                    displayPath = displayPath,
                    message = "保存失败，本机会话没有清空。",
                )
            }
            DebugSessionDiskLog.clearSessionShards()
            DebugSessionExportResult(
                ok = true,
                fileName = fileName,
                displayPath = displayPath,
                message = DebugSessionStorePolicy.exportToastMessage(true, displayPath, ""),
            )
        } catch (e: Exception) {
            Log.e(TAG, "exportRecent24h failed", e)
            DebugSessionExportResult(false, message = "保存失败。")
        } finally {
            DebugSessionDiskLog.setZipProtectNames(emptySet())
            DebugSessionDiskLog.resumeWrites()
        }
    }

    private fun writeAndReread(context: Context, fileName: String, bytes: ByteArray): WrittenZip? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                    put(MediaStore.MediaColumns.MIME_TYPE, "application/zip")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                }
                val uri: Uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: return writeFallbackAndReread(context, fileName, bytes)
                context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                    ?: return writeFallbackAndReread(context, fileName, bytes)
                val reread = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: return writeFallbackAndReread(context, fileName, bytes)
                WrittenZip(reread, publicDownload = true)
            } else {
                writeFallbackAndReread(context, fileName, bytes, publicDownloads = true)
            }
        } catch (e: Exception) {
            Log.w(TAG, "MediaStore write failed, fallback", e)
            writeFallbackAndReread(context, fileName, bytes)
        }
    }

    private fun writeFallbackAndReread(
        context: Context,
        fileName: String,
        bytes: ByteArray,
        publicDownloads: Boolean = false,
    ): WrittenZip? = runCatching {
        val dir = if (publicDownloads) {
            @Suppress("DEPRECATION")
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS).also {
                if (!it.exists()) it.mkdirs()
            }
        } else {
            context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
        }
        val file = File(dir, fileName)
        FileOutputStream(file).use { it.write(bytes) }
        WrittenZip(file.readBytes(), publicDownload = publicDownloads)
    }.getOrNull()
}
