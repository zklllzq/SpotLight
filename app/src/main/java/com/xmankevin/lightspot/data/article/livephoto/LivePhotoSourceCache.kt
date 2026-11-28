package com.xmankevin.lightspot.data.article.livephoto

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.exifinterface.media.ExifInterface
import android.util.Log
import java.io.ByteArrayInputStream
import com.xmankevin.lightspot.data.image.HdrImageDetector
import com.xmankevin.lightspot.data.image.HeifAuxGainmap
import com.xmankevin.lightspot.data.image.HdrStillBitmapDecoder
import com.xmankevin.lightspot.data.media.LivePhotoDetectResult
import com.xmankevin.lightspot.data.media.LivePhotoDetector
import java.util.concurrent.ConcurrentHashMap

/**
 * 按 sourceId（asset / url）缓存实况原件 + 封面。
 * Lazy 划走卸载的是 Composable，不是这份缓存；划回必须立刻命中，禁止重新读盘/解码。
 *
 * 字节与检测必须先入库。封面解码失败不得把整份样本打成未加载。
 */
internal object LivePhotoSourceCache {
    private const val Tag = "LightSpot/LivePhoto"

    data class Snapshot(
        val stillBytes: ByteArray,
        val videoBytes: ByteArray?,
        val detection: LivePhotoDetectResult,
        val cover: Bitmap?,
        val hdrVideo: Boolean,
        val coverHasGainmap: Boolean,
        val stillAspectRatio: Float? = null,
    ) {
        val coverAspectRatio: Float?
            get() {
                val bmp = cover ?: return null
                if (bmp.height <= 0) return null
                val r = bmp.width.toFloat() / bmp.height.toFloat()
                return r.takeIf { it.isFinite() && it > 0f }
            }

        val displayAspectRatio: Float?
            get() = coverAspectRatio ?: stillAspectRatio
    }

    private val snaps = ConcurrentHashMap<String, Snapshot>()
    private val locks = ConcurrentHashMap<String, Any>()

    fun peek(sourceId: String): Snapshot? = snaps[sourceId]

    fun put(sourceId: String, snapshot: Snapshot) {
        snaps[sourceId] = snapshot
    }

    fun putVideo(sourceId: String, videoBytes: ByteArray) {
        val cur = snaps[sourceId] ?: return
        val hdrVideo = cur.hdrVideo || LivePhotoDetector.looksLikeHdrVideo(videoBytes, 0)
        snaps[sourceId] = cur.copy(videoBytes = videoBytes, hdrVideo = hdrVideo)
    }

    /**
     * @param decodeCover false：只读原件+检测（进页预取 / 列表首帧）。封面由宿主异步解。
     */
    fun loadStill(
        context: Context,
        sourceId: String,
        stillAsset: String,
        videoAsset: String?,
        decodeWidthPx: Int,
        loadVideoNow: Boolean,
        decodeCover: Boolean = false,
    ): Snapshot {
        val gate = locks.getOrPut(sourceId) { Any() }
        synchronized(gate) {
            peek(sourceId)?.let { existing ->
                val needVideo = loadVideoNow && existing.videoBytes == null && videoAsset != null
                val needCover = decodeCover && existing.cover == null
                if (!needVideo && !needCover) return existing
            }
            val assets = context.assets
            val still = try {
                peek(sourceId)?.stillBytes
                    ?: assets.open(stillAsset).use { it.readBytes() }
            } catch (t: Throwable) {
                Log.e(Tag, "open still failed source=$sourceId asset=$stillAsset", t)
                throw t
            }
            val detected = peek(sourceId)?.detection
                ?: LivePhotoDetector.detect(still, stillAsset)
            var video = peek(sourceId)?.videoBytes
            if (loadVideoNow && video == null && videoAsset != null) {
                video = try {
                    assets.open(videoAsset).use { it.readBytes() }
                } catch (t: Throwable) {
                    Log.e(Tag, "open video failed source=$sourceId asset=$videoAsset", t)
                    null
                }
            }
            val hdrVideo = when {
                video != null -> LivePhotoDetector.looksLikeHdrVideo(video, 0)
                detected.embeddedMp4Offset != null ->
                    LivePhotoDetector.looksLikeHdrVideo(still, detected.embeddedMp4Offset)
                else -> peek(sourceId)?.hdrVideo ?: false
            }
            val stillAspect = peek(sourceId)?.stillAspectRatio ?: stillDisplayAspectRatio(still)
            var snap = Snapshot(
                stillBytes = still,
                videoBytes = video,
                detection = detected,
                cover = peek(sourceId)?.cover,
                hdrVideo = hdrVideo,
                coverHasGainmap = peek(sourceId)?.coverHasGainmap ?: false,
                stillAspectRatio = stillAspect,
            )
            put(sourceId, snap)
            Log.i(
                Tag,
                "bytes ready source=$sourceId still=${still.size} live=${detected.isLive} " +
                    "mp4=${detected.embeddedMp4Offset} vendor=${detected.vendor}",
            )
            if (decodeCover && snap.cover == null) {
                val cap = liveCoverDecodeCapPx(decodeWidthPx)
                val cover = try {
                    decodeLiveCover(still, detected.embeddedMp4Offset, cap, sourceId)
                } catch (t: Throwable) {
                    Log.e(Tag, "cover decode failed source=$sourceId cap=$cap still=${still.size}", t)
                    null
                }
                if (cover != null) {
                    val gm = HdrImageDetector.hasGainmap(cover)
                    snap = snap.copy(
                        cover = cover,
                        coverHasGainmap = gm,
                    )
                    put(sourceId, snap)
                    // 仅 gainmap 封面写入 LRU；SDR 回退禁止污染（否则 Live HDR 永远看不见）
                    if (gm) {
                        LivePhotoCoverCache.put(LivePhotoCoverCache.key(sourceId, cap), cover)
                    } else {
                        // 宿主升级会用同一 bytes/offset/cap/sourceId 再解一次，结果必然相同：直接记住
                        LivePhotoCoverCache.markGainmapExhausted(LivePhotoCoverCache.key(sourceId, cap))
                    }
                    Log.i(
                        Tag,
                        "cover ready source=$sourceId ${cover.width}x${cover.height} " +
                            "gainmap=$gm",
                    )
                }
            } else if (decodeCover && snap.cover != null && !snap.coverHasGainmap) {
                // 旧 SDR 封面：强制重解 gainmap；已判定无 gainmap 的 key 不再重解
                val cap = liveCoverDecodeCapPx(decodeWidthPx)
                val coverKey = LivePhotoCoverCache.key(sourceId, cap)
                if (LivePhotoCoverCache.isGainmapExhausted(coverKey)) return snap
                LivePhotoCoverCache.remove(coverKey)
                val cover = try {
                    decodeLiveCover(still, detected.embeddedMp4Offset, cap, sourceId)
                } catch (_: Throwable) {
                    null
                }
                if (cover != null && HdrImageDetector.hasGainmap(cover)) {
                    snap = snap.copy(cover = cover, coverHasGainmap = true)
                    put(sourceId, snap)
                    LivePhotoCoverCache.put(coverKey, cover)
                    Log.i(Tag, "cover redecoded with gainmap source=$sourceId")
                } else if (cover != null) {
                    LivePhotoCoverCache.markGainmapExhausted(coverKey)
                }
            }
            return snap
        }
    }

    private fun stillDisplayAspectRatio(bytes: ByteArray): Float? {
        if (HdrStillBitmapDecoder.looksLikeHeif(bytes)) {
            val size = HeifAuxGainmap.parsePrimaryDisplaySize(bytes) ?: return null
            if (size.second <= 0) return null
            return (size.first.toFloat() / size.second.toFloat()).takeIf { it.isFinite() && it > 0f }
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val (w, h) = jpegDisplaySize(bytes, bounds.outWidth, bounds.outHeight)
        if (h <= 0) return null
        return (w.toFloat() / h.toFloat()).takeIf { it.isFinite() && it > 0f }
    }

    private fun jpegDisplaySize(bytes: ByteArray, width: Int, height: Int): Pair<Int, Int> {
        val orientation = runCatching {
            ExifInterface(ByteArrayInputStream(bytes)).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL,
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        return when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90,
            ExifInterface.ORIENTATION_TRANSPOSE,
            ExifInterface.ORIENTATION_ROTATE_270,
            ExifInterface.ORIENTATION_TRANSVERSE -> height to width
            else -> width to height
        }
    }
}
