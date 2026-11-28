package com.xmankevin.lightspot.ui.business

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import com.xmankevin.lightspot.data.media.LivePhotoDetectResult
import com.xmankevin.lightspot.data.media.LivePhotoMotionPhotoWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 统一图片保存：全屏看图、分享等场景写入系统相册，禁止各页面内联 MediaStore 逻辑。
 */
object UnifiedImageGallerySaver {
    private const val Tag = "LightSpot/LiveSave"

    suspend fun saveBitmapToGallery(
        context: Context,
        bitmap: Bitmap,
        displayName: String? = null,
        mimeType: String = "image/jpeg",
        quality: Int = 92,
    ): Boolean = withContext(Dispatchers.IO) {
        if (bitmap.isRecycled) return@withContext false
        val name = displayName ?: "lightspot_${System.currentTimeMillis()}.jpg"
        val values = baseImageValues(name, mimeType, relativePath = Environment.DIRECTORY_PICTURES)
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: return@withContext false
        val saved = runCatching {
            resolver.openOutputStream(uri)?.use { out ->
                val format = when {
                    mimeType.contains("png", ignoreCase = true) -> Bitmap.CompressFormat.PNG
                    mimeType.contains("webp", ignoreCase = true) -> @Suppress("DEPRECATION") Bitmap.CompressFormat.WEBP
                    else -> Bitmap.CompressFormat.JPEG
                }
                bitmap.compress(format, quality.coerceIn(1, 100), out)
            } == true
        }.getOrDefault(false)
        finishPending(resolver, uri, values, saved)
        saved
    }

    /**
     * 保存实况到 DCIM/Camera，按本机品牌重封装（OPPO 含 Oplus_8388608）。
     * 禁止只压一张无视频的静图 Bitmap。
     */
    suspend fun saveLivePhotoToGallery(
        context: Context,
        stillBytes: ByteArray,
        videoBytes: ByteArray?,
        detection: LivePhotoDetectResult,
        displayName: String? = null,
    ): Boolean = withContext(Dispatchers.IO) {
        val payload = LivePhotoMotionPhotoWriter.buildExportBytes(
            stillBytes = stillBytes,
            videoBytes = videoBytes,
            detection = detection,
        )
        if (payload == null) {
            Log.w(Tag, "saveLive FAIL buildExportBytes null still=${stillBytes.size} video=${videoBytes?.size}")
            return@withContext false
        }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val name = displayName ?: "IMG_${stamp}_MP.jpg"
        // ColorOS / 多数 OEM 只索引 DCIM/Camera 下的实况
        val ok = saveBytesToGallery(
            context = context,
            bytes = payload,
            displayName = name,
            mimeType = "image/jpeg",
            relativePath = "${Environment.DIRECTORY_DCIM}/Camera",
        )
        Log.w(Tag, "saveLive result=$ok name=$name bytes=${payload.size}")
        ok
    }

    suspend fun saveBytesToGallery(
        context: Context,
        bytes: ByteArray,
        displayName: String,
        mimeType: String,
        relativePath: String = Environment.DIRECTORY_PICTURES,
    ): Boolean = withContext(Dispatchers.IO) {
        if (bytes.isEmpty()) return@withContext false
        val values = baseImageValues(displayName, mimeType, relativePath)
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: return@withContext false
        val saved = runCatching {
            resolver.openOutputStream(uri)?.use { out ->
                out.write(bytes)
                out.flush()
            } != null
        }.getOrDefault(false)
        finishPending(resolver, uri, values, saved)
        saved
    }

    private fun baseImageValues(
        displayName: String,
        mimeType: String,
        relativePath: String,
    ): ContentValues = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
        put(MediaStore.Images.Media.MIME_TYPE, mimeType)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            put(MediaStore.Images.Media.RELATIVE_PATH, relativePath.trimEnd('/') + "/")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
    }

    private fun finishPending(
        resolver: android.content.ContentResolver,
        uri: android.net.Uri,
        values: ContentValues,
        saved: Boolean,
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        }
        if (!saved) {
            runCatching { resolver.delete(uri, null, null) }
        }
    }
}
