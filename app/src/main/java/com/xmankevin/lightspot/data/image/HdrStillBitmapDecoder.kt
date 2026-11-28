package com.xmankevin.lightspot.data.image

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.os.Build
import android.util.Log
import java.io.File
import java.nio.ByteBuffer

/**
 * 从原始字节解码静图，尽量保留 Ultra HDR / HEIC gainmap。
 *
 * 资讯正文 HDR 角标/渲染必须走此路径（或同等 allowHardware=false 的软件位图），
 * 禁止 RGB_565 / 空 bitmap URL 猜测。
 *
 * **禁止** [ImageDecoder.setTargetSize]：API 34/35 缩小解码会丢掉 JPEG/R 与 Apple HEIC
 * 的 gainmap，验证页 iPhone HDR 实况会变成 SDR。
 *
 * **禁止**一上来 [ImageDecoder.ALLOCATOR_SOFTWARE]：部分机型上 Apple HEIC 的 gainmap
 * 只在默认/HARDWARE 解码路径保留。先默认解码，再 copy 成软件位图并回挂 gainmap，
 * 供 [com.xmankevin.lightspot.ui.unified.hdr.UltraHDRRenderer] 上传 GL 纹理。
 *
 * Apple HEIC：不少 OEM 上 [ImageDecoder.createSource] ByteBuffer 解不出 gainmap，
 * 必须再走 [ImageDecoder.createSource] File。JPEG Ultra HDR 仍走 ByteBuffer。
 */
object HdrStillBitmapDecoder {
    private const val Tag = "LightSpot/HdrStill"

    fun decodePreservingGainmap(bytes: ByteArray, maxWidthPx: Int): Bitmap? {
        if (bytes.isEmpty()) return null
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return null
        val heif = looksLikeHeif(bytes)

        // JPEG Ultra HDR：与 HdrVerification 一致，优先 BitmapFactory（ColorOS 上
        // ImageDecoder 常剥 gainmap）。HEIF 仍走 ImageDecoder + Apple aux。
        if (!heif && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val bf = runCatching {
                android.graphics.BitmapFactory.decodeByteArray(
                    bytes,
                    0,
                    bytes.size,
                    android.graphics.BitmapFactory.Options().apply {
                        inPreferredConfig = Bitmap.Config.ARGB_8888
                    },
                )
            }.getOrNull()
            if (bf != null && bitmapHasGainmap(bf)) {
                Log.i(Tag, "JPEG BitmapFactory gainmap primary ${bf.width}x${bf.height}")
                var still = bf
                if (maxWidthPx > 0 && still.width > maxWidthPx) {
                    still = scaleKeepingGainmap(still, maxWidthPx)
                }
                still = runCatching { softwareCopyKeepingGainmap(still) }.getOrElse { still }
                Log.i(Tag, "final hasGainmap=${bitmapHasGainmap(still)} size=${still.width}x${still.height}")
                return still
            }
        }

        var decoded = decodeFromByteBuffer(bytes)
        val bufferGainmap = bitmapHasGainmap(decoded)
        Log.i(
            Tag,
            "buffer decode heif=$heif size=${decoded?.width}x${decoded?.height} hasGainmap=$bufferGainmap",
        )
        if (heif && decoded == null) {
            val fromFile = decodeFromTempFile(bytes)
            Log.i(
                Tag,
                "file decode size=${fromFile?.width}x${fromFile?.height} hasGainmap=${bitmapHasGainmap(fromFile)}",
            )
            decoded = fromFile
        }
        var still = decoded ?: return null
        // 先缩到显示宽再软件拷贝。5712 全幅 ARGB copy 会 OOM，整份 loadStill 失败就变成「样本未加载」。
        if (maxWidthPx > 0 && still.width > maxWidthPx) {
            still = scaleKeepingGainmap(still, maxWidthPx)
        }
        still = runCatching { softwareCopyKeepingGainmap(still) }.getOrElse { still }
        // Compose Image / UltraHDR GL 都要软件位图；HARDWARE 在 ColorOS 上会画成空白。
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            still.config == Bitmap.Config.HARDWARE
        ) {
            val soft = runCatching {
                still.copy(Bitmap.Config.ARGB_8888, false)
            }.getOrNull()
            if (soft != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                    still.hasGainmap() &&
                    !soft.hasGainmap()
                ) {
                    soft.gainmap = still.gainmap
                }
                still = soft
            } else if (heif) {
                decodeFromTempFileSoftware(bytes, maxWidthPx)?.let { still = it }
            }
        }
        if (!bitmapHasGainmap(still) &&
            heif &&
            HeifAuxGainmap.containsAppleHdrGainmap(bytes)
        ) {
            runCatching { HeifAuxGainmap.attachToBase(still, bytes) }
                .onFailure { t -> Log.e(Tag, "Apple aux attach failed", t) }
            Log.i(Tag, "after Apple aux attach hasGainmap=${bitmapHasGainmap(still)}")
        }
        Log.i(Tag, "final hasGainmap=${bitmapHasGainmap(still)} size=${still.width}x${still.height}")
        return still
    }

    internal fun looksLikeHeif(bytes: ByteArray): Boolean {
        if (bytes.size < 12) return false
        if (bytes[4] != 'f'.code.toByte() ||
            bytes[5] != 't'.code.toByte() ||
            bytes[6] != 'y'.code.toByte() ||
            bytes[7] != 'p'.code.toByte()
        ) {
            return false
        }
        // AVIF 也是 ftyp，但不是 HEIC。当成 HEIF 会在主线程再跑一遍 ImageDecoder，多图必卡死。
        return !ArticleAvifHeaderPolicy.isAvif(bytes)
    }

    private fun bitmapHasGainmap(bitmap: Bitmap?): Boolean {
        if (bitmap == null) return false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return false
        return bitmap.hasGainmap()
    }

    private fun decodeFromByteBuffer(bytes: ByteArray): Bitmap? = runCatching {
        val buffer = ByteBuffer.allocateDirect(bytes.size).apply {
            put(bytes)
            rewind()
        }
        val source = ImageDecoder.createSource(buffer)
        ImageDecoder.decodeBitmap(source) { _, _, _ ->
            // 故意不 setTargetSize、不改 allocator。
        }
    }.getOrNull()

    private fun decodeFromTempFile(bytes: ByteArray): Bitmap? {
        val file = File.createTempFile("hdrstill_", ".heic")
        return try {
            file.writeBytes(bytes)
            val source = ImageDecoder.createSource(file)
            ImageDecoder.decodeBitmap(source) { _, _, _ ->
                // 故意不 setTargetSize、不改 allocator。
            }
        } catch (t: Throwable) {
            Log.w(Tag, "HEIF file ImageDecoder failed", t)
            null
        } finally {
            file.delete()
        }
    }

    /** 最后手段：HEIC HARDWARE 拷不出软件位图时，强制 SOFTWARE 再缩，避免封面空白。 */
    private fun decodeFromTempFileSoftware(bytes: ByteArray, maxWidthPx: Int): Bitmap? {
        val file = File.createTempFile("hdrstill_sw_", ".heic")
        return try {
            file.writeBytes(bytes)
            val source = ImageDecoder.createSource(file)
            var decoded = ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
            if (maxWidthPx > 0 && decoded.width > maxWidthPx) {
                decoded = scaleKeepingGainmap(decoded, maxWidthPx)
            }
            softwareCopyKeepingGainmap(decoded)
        } catch (t: Throwable) {
            Log.w(Tag, "HEIF software ImageDecoder failed", t)
            null
        } finally {
            file.delete()
        }
    }

    internal fun softwareCopyKeepingGainmap(decoded: Bitmap): Bitmap {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return decoded
        if (decoded.config != Bitmap.Config.HARDWARE) return decoded
        val copy = decoded.copy(Bitmap.Config.ARGB_8888, false) ?: return decoded
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
            decoded.hasGainmap() &&
            !copy.hasGainmap()
        ) {
            copy.gainmap = decoded.gainmap
        }
        return copy
    }

    internal fun scaleKeepingGainmap(decoded: Bitmap, maxWidthPx: Int): Bitmap {
        if (maxWidthPx <= 0 || decoded.width <= maxWidthPx) return decoded
        val ratio = maxWidthPx.toFloat() / decoded.width.toFloat()
        val targetH = (decoded.height * ratio).toInt().coerceAtLeast(1)
        val scaled = runCatching {
            Bitmap.createScaledBitmap(decoded, maxWidthPx, targetH, true)
        }.getOrNull() ?: return decoded
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
            decoded.hasGainmap()
        ) {
            val srcGm = decoded.gainmap
            if (srcGm != null) {
                scaled.gainmap = scaleGainmapContents(srcGm, ratio) ?: srcGm
            }
        }
        return scaled
    }

    /**
     * 缩放 base 时必须同步缩放 gainmapContents，否则 GL 两纹理尺寸不一致 → Live/静图 HDR 发灰发弱。
     */
    @androidx.annotation.RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    internal fun scaleGainmapContents(src: android.graphics.Gainmap, scale: Float): android.graphics.Gainmap? {
        if (scale <= 0f || !scale.isFinite()) return null
        val contents = src.gainmapContents
        if (contents.isRecycled) return null
        val tw = (contents.width * scale).toInt().coerceAtLeast(1)
        val th = (contents.height * scale).toInt().coerceAtLeast(1)
        if (tw == contents.width && th == contents.height) return src
        val scaledContents = runCatching {
            Bitmap.createScaledBitmap(contents, tw, th, true)
        }.getOrNull() ?: return null
        return runCatching {
            android.graphics.Gainmap(scaledContents).also { dst ->
                val rMin = src.ratioMin
                dst.setRatioMin(rMin[0], rMin[1], rMin[2])
                val rMax = src.ratioMax
                dst.setRatioMax(rMax[0], rMax[1], rMax[2])
                val gamma = src.gamma
                dst.setGamma(gamma[0], gamma[1], gamma[2])
                val epsSdr = src.epsilonSdr
                dst.setEpsilonSdr(epsSdr[0], epsSdr[1], epsSdr[2])
                val epsHdr = src.epsilonHdr
                dst.setEpsilonHdr(epsHdr[0], epsHdr[1], epsHdr[2])
                dst.setDisplayRatioForFullHdr(src.displayRatioForFullHdr)
                dst.setMinDisplayRatioForHdrTransition(src.minDisplayRatioForHdrTransition)
            }
        }.getOrNull()
    }
}
