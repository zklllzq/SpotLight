package com.xmankevin.lightspot.data.config

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import com.xmankevin.lightspot.BuildConfig
import com.xmankevin.lightspot.data.prefs.ConfigExportImport
import com.xmankevin.lightspot.data.prefs.ExportedConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val RELATIVE_PATH = "LightSpot"
private const val DISPLAY_NAME = "shared_config.json"
private const val MIME_TYPE = "application/json"

/**
 * 通过 MediaStore 在 Downloads/LightSpot/ 存储共享配置 JSON。
 * release 与 debug 使用相同路径，实现双包共享个人配置。
 */
object SharedConfigStorage {

    fun getContentUri(context: Context): Uri {
        val authority = "${BuildConfig.APPLICATION_ID}.config"
        return Uri.parse("content://$authority/config")
    }

    suspend fun loadConfig(context: Context): ExportedConfig? = withContext(Dispatchers.IO) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val uri = findOrCreateMediaStoreFile(context)
                context.contentResolver.openInputStream(uri)?.use { input ->
                    val json = input.bufferedReader().readText()
                    ConfigExportImport.fromJson(json)
                }
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun saveConfig(context: Context, config: ExportedConfig): Boolean = withContext(Dispatchers.IO) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val uri = findOrCreateMediaStoreFile(context)
                val json = ConfigExportImport.toJson(config)
                context.contentResolver.openOutputStream(uri)?.use { output ->
                    output.write(json.toByteArray(Charsets.UTF_8))
                }
                true
            } else {
                false
            }
        } catch (_: Exception) {
            false
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    internal fun findOrCreateMediaStoreFile(context: Context): Uri {
        val projection = arrayOf(MediaStore.MediaColumns._ID)
        val selection = "${MediaStore.MediaColumns.RELATIVE_PATH}=? AND ${MediaStore.MediaColumns.DISPLAY_NAME}=?"
        val selectionArgs = arrayOf("$RELATIVE_PATH/", DISPLAY_NAME)
        val sortOrder = "${MediaStore.MediaColumns.DATE_ADDED} DESC"

        context.contentResolver.query(
            MediaStore.Downloads.EXTERNAL_CONTENT_URI,
            projection,
            selection,
            selectionArgs,
            sortOrder
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val id = cursor.getLong(0)
                return Uri.withAppendedPath(MediaStore.Downloads.EXTERNAL_CONTENT_URI, id.toString())
            }
        }

        val contentValues = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, DISPLAY_NAME)
            put(MediaStore.MediaColumns.MIME_TYPE, MIME_TYPE)
            put(MediaStore.MediaColumns.RELATIVE_PATH, "$RELATIVE_PATH/")
        }
        return context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, contentValues)
            ?: throw IllegalStateException("Failed to create shared config file")
    }
}
