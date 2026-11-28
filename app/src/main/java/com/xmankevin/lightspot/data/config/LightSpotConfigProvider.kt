package com.xmankevin.lightspot.data.config

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor

/**
 * 封装对 MediaStore 共享配置文件的访问。
 * release 与 debug 使用不同 authority，但读写同一 MediaStore 路径（Downloads/LightSpot/shared_config.json）。
 */
class LightSpotConfigProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor? = null

    override fun getType(uri: Uri): String? = "application/json"

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?
    ): Int = 0

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val context = context ?: return null
        return try {
            val mediaUri = SharedConfigStorage.findOrCreateMediaStoreFile(context)
            context.contentResolver.openFileDescriptor(mediaUri, mode)
        } catch (_: Exception) {
            null
        }
    }
}
