package com.xmankevin.lightspot.data.podcast

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import java.io.ByteArrayOutputStream
import java.io.File

class PodcastMediaItemFactory(private val context: Context) {
    fun playbackUriForLocalFile(file: File): Uri {
        val authority = "${context.packageName}.fileprovider"
        return runCatching {
            FileProvider.getUriForFile(context, authority, file)
        }.getOrElse { Uri.fromFile(file) }
    }

    fun buildMediaItem(
        podcastId: String,
        audioFile: File,
        title: String?,
        artworkUri: Uri?,
    ): MediaItem {
        val metadata = buildMediaMetadata(title, artworkUri)
        return MediaItem.Builder()
            .setUri(playbackUriForLocalFile(audioFile))
            .setMediaId(podcastId)
            .apply { if (metadata != null) setMediaMetadata(metadata) }
            .build()
    }

    fun buildMediaMetadata(title: String?, artworkUri: Uri?): MediaMetadata? {
        if (title == null && artworkUri == null) return null
        val artworkData = decodeAndroidResourceArtworkData(artworkUri)
        return MediaMetadata.Builder().apply {
            title?.let { setTitle(it) }
            if (artworkData != null) {
                setArtworkData(artworkData, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
            } else {
                artworkUri?.let { setArtworkUri(it) }
            }
        }.build()
    }

    private fun decodeAndroidResourceArtworkData(uri: Uri?): ByteArray? {
        if (uri?.scheme != "android.resource") return null
        val resId = uri.lastPathSegment?.toIntOrNull() ?: return null
        val drawable = runCatching { ContextCompat.getDrawable(context, resId) }.getOrNull() ?: return null
        val width = drawable.intrinsicWidth.takeIf { it > 0 } ?: 512
        val height = drawable.intrinsicHeight.takeIf { it > 0 } ?: 512
        val bitmap = runCatching { Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888) }.getOrNull() ?: return null
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return ByteArrayOutputStream().use { out ->
            if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) return null
            out.toByteArray()
        }
    }
}
