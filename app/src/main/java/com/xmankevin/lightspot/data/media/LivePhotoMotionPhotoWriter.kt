package com.xmankevin.lightspot.data.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.os.Build
import android.util.Log
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * 把静图 + 视频写成**当前手机相册能识别**的 Motion Photo（JPEG 尾嵌视频 + 元数据）。
 *
 * ColorOS / OPPO：必须含 EXIF UserComment=`Oplus_8388608`、OpCamera XMP、MPF APP2，
 * 且文件落在 DCIM/Camera（见 [UnifiedImageGallerySaver]）。禁止小米/谷歌原件直存到 OPPO。
 * Apple HEIC+MOV：解码静图为 JPEG，MOV 尾嵌（ftypqt 亦可被多数相册当视频轨扫到）。
 */
object LivePhotoMotionPhotoWriter {
    private const val Tag = "LightSpot/LiveSave"

    data class OemProfile(
        val writeGoogleMotionPhoto: Boolean = true,
        val writeOplusLive: Boolean = false,
        val writeXiaomiMotion: Boolean = false,
    )

    fun oemProfileForDevice(
        manufacturer: String = Build.MANUFACTURER.orEmpty(),
        brand: String = Build.BRAND.orEmpty(),
    ): OemProfile {
        val m = manufacturer.lowercase()
        val b = brand.lowercase()
        val oplus = listOf("oppo", "oneplus", "realme", "oplus").any { it in m || it in b }
        val xiaomi = listOf("xiaomi", "redmi", "poco").any { it in m || it in b }
        return OemProfile(
            writeGoogleMotionPhoto = true,
            writeOplusLive = oplus,
            writeXiaomiMotion = xiaomi,
        )
    }

    /**
     * 始终按本机 OEM 重封装。禁止「原件直存」到异厂相册（小米 MicroVideo 在 OPPO 上只显示静图）。
     */
    fun buildExportBytes(
        stillBytes: ByteArray,
        videoBytes: ByteArray?,
        detection: LivePhotoDetectResult,
        oem: OemProfile = oemProfileForDevice(),
    ): ByteArray? {
        val embedded = detection.embeddedMp4Offset
            ?: LivePhotoDetector.findEmbeddedMp4Offset(stillBytes)
        val video = when {
            videoBytes != null && videoBytes.size > 32 -> videoBytes
            embedded != null && embedded in 1 until stillBytes.size ->
                stillBytes.copyOfRange(embedded, stillBytes.size)
            else -> {
                logW("export FAIL no video embedded=$embedded paired=${videoBytes?.size}")
                return null
            }
        }
        val detectionForCut = if (embedded != null) {
            detection.copy(embeddedMp4Offset = embedded)
        } else {
            detection
        }
        val jpegStill = ensurePrimaryJpegWithoutTrailer(stillBytes, detectionForCut) ?: run {
            logW("export FAIL jpegStill heif=${detection.isHeifStill} bytes=${stillBytes.size}")
            return null
        }
        val out = if (oem.writeOplusLive) {
            assembleOppoMotionPhoto(jpegStill, video)
        } else {
            assembleJpegMotionPhoto(jpegStill, video, oem)
        }
        logW(
            "export OK oemOplus=${oem.writeOplusLive} jpeg=${jpegStill.size} video=${video.size} out=${out.size}",
        )
        return out
    }

    internal fun ensurePrimaryJpegWithoutTrailer(
        stillBytes: ByteArray,
        detection: LivePhotoDetectResult,
    ): ByteArray? {
        val jpeg = stillBytes.size >= 2 &&
            stillBytes[0] == 0xFF.toByte() &&
            stillBytes[1] == 0xD8.toByte()
        if (jpeg) {
            val end = detection.embeddedMp4Offset
                ?: LivePhotoDetector.jpegStillEndExclusive(stillBytes)
                ?: stillBytes.size
            val cut = end.coerceIn(2, stillBytes.size)
            val primary = stillBytes.copyOfRange(0, cut)
            return stripApp1App2Metadata(primary)
        }
        val bmp = decodeStillBitmap(stillBytes) ?: return null
        return try {
            ByteArrayOutputStream(bmp.byteCount.coerceAtLeast(64 * 1024)).use { out ->
                val ok = bmp.compress(Bitmap.CompressFormat.JPEG, 92, out)
                if (!ok) null else out.toByteArray()
            }
        } finally {
            if (!bmp.isRecycled) bmp.recycle()
        }
    }

    private fun decodeStillBitmap(stillBytes: ByteArray): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching {
                val src = ImageDecoder.createSource(ByteBuffer.wrap(stillBytes))
                return ImageDecoder.decodeBitmap(src) { decoder, _, _ ->
                    decoder.isMutableRequired = false
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                }
            }.onFailure { t ->
                logW("ImageDecoder HEIC/still failed: ${t.message}")
            }
        }
        return runCatching {
            BitmapFactory.decodeByteArray(stillBytes, 0, stillBytes.size)
        }.getOrNull()
    }

    /** JVM 单测未 mock android.util.Log；真机正常打日志。 */
    private fun logW(msg: String) {
        runCatching { Log.w(Tag, msg) }
    }

    /** ColorOS 识别路径：EXIF Oplus_8388608 + OpCamera XMP + MPF + 尾嵌视频 */
    internal fun assembleOppoMotionPhoto(primaryJpeg: ByteArray, videoMp4: ByteArray): ByteArray {
        val clean = stripApp1App2Metadata(primaryJpeg)
        val exif = buildOplusExifApp1()
        val xmp = buildApp1Xmp(buildOppoXmpPacket(videoMp4.size))
        val withMeta = insertAfterSoiAppSegments(clean, exif, xmp)
        val dummyMpf = buildMpfApp2(0)
        val finalSize = withMeta.size + dummyMpf.size
        val mpf = buildMpfApp2(finalSize)
        check(mpf.size == dummyMpf.size) { "MPF size drift" }
        val finalJpeg = insertAfterSoiAppSegments(withMeta, mpf)
        val out = ByteArray(finalJpeg.size + videoMp4.size)
        System.arraycopy(finalJpeg, 0, out, 0, finalJpeg.size)
        System.arraycopy(videoMp4, 0, out, finalJpeg.size, videoMp4.size)
        return out
    }

    internal fun assembleJpegMotionPhoto(
        primaryJpeg: ByteArray,
        videoMp4: ByteArray,
        oem: OemProfile,
    ): ByteArray {
        val clean = stripApp1App2Metadata(primaryJpeg)
        val xmp = buildApp1Xmp(buildGenericXmpPacket(videoMp4.size, oem))
        val withXmp = insertAfterSoiAppSegments(clean, xmp)
        val out = ByteArray(withXmp.size + videoMp4.size)
        System.arraycopy(withXmp, 0, out, 0, withXmp.size)
        System.arraycopy(videoMp4, 0, out, withXmp.size, videoMp4.size)
        return out
    }

    internal fun stripApp1App2Metadata(jpeg: ByteArray): ByteArray {
        require(jpeg.size >= 2 && jpeg[0] == 0xFF.toByte() && jpeg[1] == 0xD8.toByte())
        val out = ArrayList<Byte>(jpeg.size)
        out.add(0xFF.toByte())
        out.add(0xD8.toByte())
        var i = 2
        val n = jpeg.size
        while (i < n - 1) {
            while (i < n && jpeg[i] == 0xFF.toByte() && i + 1 < n && jpeg[i + 1] == 0xFF.toByte()) i++
            if (i >= n - 1 || jpeg[i] != 0xFF.toByte()) break
            val marker = jpeg[i + 1].toInt() and 0xFF
            if (marker == 0xDA || marker == 0xD9) {
                for (k in i until n) out.add(jpeg[k])
                return out.toByteArray()
            }
            if (marker == 0x01 || marker in 0xD0..0xD7) {
                out.add(0xFF.toByte())
                out.add(marker.toByte())
                i += 2
                continue
            }
            if (i + 4 > n) break
            val segLen = ((jpeg[i + 2].toInt() and 0xFF) shl 8) or (jpeg[i + 3].toInt() and 0xFF)
            if (segLen < 2 || i + 2 + segLen > n) break
            if (marker != 0xE1 && marker != 0xE2) {
                for (k in i until i + 2 + segLen) out.add(jpeg[k])
            }
            i += 2 + segLen
        }
        return jpeg
    }

    private fun findAppInsertionPoint(jpeg: ByteArray): Int {
        var i = 2
        var lastAppEnd = 2
        val n = jpeg.size
        while (i < n - 1) {
            while (i < n && jpeg[i] == 0xFF.toByte() && i + 1 < n && jpeg[i + 1] == 0xFF.toByte()) i++
            if (i >= n - 1 || jpeg[i] != 0xFF.toByte()) return lastAppEnd
            val marker = jpeg[i + 1].toInt() and 0xFF
            if (marker == 0xDA || marker == 0xD9) return lastAppEnd
            if (marker in 0xC0..0xCF && marker != 0xC4 && marker != 0xC8 && marker != 0xCC) return lastAppEnd
            if (marker == 0xDB || marker == 0xC4) return lastAppEnd
            if (marker == 0x01 || marker in 0xD0..0xD7) {
                i += 2
                continue
            }
            if (i + 4 > n) return lastAppEnd
            val segLen = ((jpeg[i + 2].toInt() and 0xFF) shl 8) or (jpeg[i + 3].toInt() and 0xFF)
            if (segLen < 2 || i + 2 + segLen > n) return lastAppEnd
            i += 2 + segLen
            lastAppEnd = i
        }
        return lastAppEnd
    }

    private fun insertAfterSoiAppSegments(jpeg: ByteArray, vararg segments: ByteArray): ByteArray {
        val ins = findAppInsertionPoint(jpeg)
        var extra = 0
        for (s in segments) extra += s.size
        val out = ByteArray(jpeg.size + extra)
        System.arraycopy(jpeg, 0, out, 0, ins)
        var o = ins
        for (s in segments) {
            System.arraycopy(s, 0, out, o, s.size)
            o += s.size
        }
        System.arraycopy(jpeg, ins, out, o, jpeg.size - ins)
        return out
    }

    /** 最小 EXIF：UserComment = ASCII + Oplus_8388608（ColorOS 实况暗号） */
    internal fun buildOplusExifApp1(): ByteArray {
        val asciiPrefix = "ASCII\u0000\u0000\u0000".toByteArray(Charsets.US_ASCII)
        val comment = "Oplus_8388608".toByteArray(Charsets.US_ASCII)
        val userCommentValue = asciiPrefix + comment

        val ifd0Offset = 8
        val exifIfdOffset = ifd0Offset + 2 + 12 + 4 // 26
        val userCommentDataOffset = exifIfdOffset + 2 + 12 + 4

        fun u32le(n: Int): ByteArray = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(n).array()

        data class IfdEntry(val tag: Int, val type: Int, val count: Int, val valueOrOffset: ByteArray)

        fun ifdEntries(entries: List<IfdEntry>): ByteArray {
            val out = ArrayList<Byte>(2 + entries.size * 12 + 4)
            out.add((entries.size and 0xFF).toByte())
            out.add(((entries.size shr 8) and 0xFF).toByte())
            for (e in entries) {
                out.add((e.tag and 0xFF).toByte())
                out.add(((e.tag shr 8) and 0xFF).toByte())
                out.add((e.type and 0xFF).toByte())
                out.add(((e.type shr 8) and 0xFF).toByte())
                val c = e.count
                out.add((c and 0xFF).toByte())
                out.add(((c shr 8) and 0xFF).toByte())
                out.add(((c shr 16) and 0xFF).toByte())
                out.add(((c shr 24) and 0xFF).toByte())
                val v = e.valueOrOffset
                for (k in 0 until 4) out.add(if (k < v.size) v[k] else 0)
            }
            repeat(4) { out.add(0) }
            return out.toByteArray()
        }

        val tiffHeader = byteArrayOf(0x49, 0x49, 0x2A, 0x00, 0x08, 0x00, 0x00, 0x00)
        val ifd0 = ifdEntries(listOf(IfdEntry(0x8769, 4, 1, u32le(exifIfdOffset))))
        val exifIfd = ifdEntries(
            listOf(IfdEntry(0x9286, 7, userCommentValue.size, u32le(userCommentDataOffset))),
        )
        val tiffBlock = tiffHeader + ifd0 + exifIfd + userCommentValue
        val exifHeader = "Exif\u0000\u0000".toByteArray(Charsets.US_ASCII)
        val segBody = exifHeader + tiffBlock
        val segLen = segBody.size + 2
        return byteArrayOf(
            0xFF.toByte(), 0xE1.toByte(),
            ((segLen shr 8) and 0xFF).toByte(),
            (segLen and 0xFF).toByte(),
        ) + segBody
    }

    private fun buildApp1Xmp(xmpUtf8: ByteArray): ByteArray {
        val header = "http://ns.adobe.com/xap/1.0/\u0000".toByteArray(Charsets.US_ASCII)
        val payload = header + xmpUtf8
        require(payload.size <= 65533) { "XMP too large" }
        val segLen = payload.size + 2
        return byteArrayOf(
            0xFF.toByte(), 0xE1.toByte(),
            ((segLen shr 8) and 0xFF).toByte(),
            (segLen and 0xFF).toByte(),
        ) + payload
    }

    internal fun buildOppoXmpPacket(videoLength: Int): ByteArray {
        val sb = StringBuilder(1600)
        sb.append("<?xpacket begin=\"\uFEFF\" id=\"W5M0MpCehiHzreSzNTczkc9d\"?>\n")
        sb.append("<x:xmpmeta xmlns:x=\"adobe:ns:meta/\">\n")
        sb.append("<rdf:RDF xmlns:rdf=\"http://www.w3.org/1999/02/22-rdf-syntax-ns#\">\n")
        sb.append("<rdf:Description rdf:about=\"\"\n")
        sb.append(" xmlns:GCamera=\"http://ns.google.com/photos/1.0/camera/\"\n")
        sb.append(" xmlns:Camera=\"http://ns.google.com/photos/1.0/camera/\"\n")
        sb.append(" xmlns:OpCamera=\"http://ns.oplus.com/photos/1.0/camera/\"\n")
        sb.append(" xmlns:Container=\"http://ns.google.com/photos/1.0/container/\"\n")
        sb.append(" xmlns:Item=\"http://ns.google.com/photos/1.0/container/item/\"\n")
        sb.append(" GCamera:MotionPhoto=\"1\"\n")
        sb.append(" GCamera:MotionPhotoVersion=\"1\"\n")
        sb.append(" GCamera:MotionPhotoPresentationTimestampUs=\"0\"\n")
        sb.append(" Camera:MotionPhoto=\"1\"\n")
        sb.append(" Camera:MotionPhotoVersion=\"1\"\n")
        sb.append(" OpCamera:MotionPhotoOwner=\"oplus\"\n")
        sb.append(" OpCamera:OLivePhotoVersion=\"2\"\n")
        sb.append(" OpCamera:MotionPhotoFeatureFlag=\"1\"\n")
        sb.append(" OpCamera:VideoLength=\"").append(videoLength).append("\"\n")
        sb.append(" OpCamera:MotionPhotoPrimaryPresentationTimestampUs=\"0\">\n")
        sb.append("<Container:Directory>\n<rdf:Seq>\n")
        sb.append("<rdf:li rdf:parseType=\"Resource\">\n")
        sb.append("<Container:Item Item:Mime=\"image/jpeg\" Item:Semantic=\"Primary\" Item:Length=\"0\" Item:Padding=\"0\"/>\n")
        sb.append("</rdf:li>\n")
        sb.append("<rdf:li rdf:parseType=\"Resource\">\n")
        sb.append("<Container:Item Item:Mime=\"video/mp4\" Item:Semantic=\"MotionPhoto\" Item:Length=\"")
        sb.append(videoLength).append("\" Item:Padding=\"0\"/>\n")
        sb.append("</rdf:li>\n</rdf:Seq>\n</Container:Directory>\n")
        sb.append("</rdf:Description>\n</rdf:RDF>\n</x:xmpmeta>\n")
        sb.append("<?xpacket end=\"w\"?>")
        return sb.toString().toByteArray(Charsets.UTF_8)
    }

    internal fun buildGenericXmpPacket(videoLength: Int, oem: OemProfile): ByteArray {
        val sb = StringBuilder(1200)
        sb.append("<?xpacket begin=\"\uFEFF\" id=\"W5M0MpCehiHzreSzNTczkc9d\"?>")
        sb.append("<x:xmpmeta xmlns:x=\"adobe:ns:meta/\">")
        sb.append("<rdf:RDF xmlns:rdf=\"http://www.w3.org/1999/02/22-rdf-syntax-ns#\">")
        sb.append("<rdf:Description rdf:about=\"\"")
        sb.append(" xmlns:GCamera=\"http://ns.google.com/photos/1.0/camera/\"")
        sb.append(" xmlns:Camera=\"http://ns.google.com/photos/1.0/camera/\"")
        sb.append(" xmlns:Container=\"http://ns.google.com/photos/1.0/container/\"")
        sb.append(" xmlns:Item=\"http://ns.google.com/photos/1.0/container/item/\"")
        if (oem.writeXiaomiMotion) {
            sb.append(" xmlns:MiCamera=\"http://ns.xiaomi.com/photos/1.0/camera/\"")
        }
        if (oem.writeGoogleMotionPhoto) {
            sb.append(" GCamera:MotionPhoto=\"1\"")
            sb.append(" GCamera:MotionPhotoVersion=\"1\"")
            sb.append(" GCamera:MotionPhotoPresentationTimestampUs=\"0\"")
            sb.append(" GCamera:MicroVideo=\"1\"")
            sb.append(" GCamera:MicroVideoVersion=\"1\"")
            sb.append(" GCamera:MicroVideoOffset=\"").append(videoLength).append('"')
            sb.append(" Camera:MotionPhoto=\"1\"")
            sb.append(" Camera:MicroVideoOffset=\"").append(videoLength).append('"')
        }
        if (oem.writeXiaomiMotion) {
            sb.append(" MiCamera:MotionPhoto=\"1\"")
        }
        sb.append('>')
        sb.append("<Container:Directory><rdf:Seq>")
        sb.append("<rdf:li rdf:parseType=\"Resource\"><Container:Item")
        sb.append(" Item:Mime=\"image/jpeg\" Item:Semantic=\"Primary\" Item:Length=\"0\" Item:Padding=\"0\"/></rdf:li>")
        sb.append("<rdf:li rdf:parseType=\"Resource\"><Container:Item")
        sb.append(" Item:Mime=\"video/mp4\" Item:Semantic=\"MotionPhoto\" Item:Length=\"")
        sb.append(videoLength).append("\" Item:Padding=\"0\"/></rdf:li>")
        sb.append("</rdf:Seq></Container:Directory>")
        sb.append("</rdf:Description></rdf:RDF></x:xmpmeta>")
        sb.append("<?xpacket end=\"w\"?>")
        return sb.toString().toByteArray(Charsets.UTF_8)
    }

    /** MPF APP2：NumberOfImages=1，便于部分相册索引 */
    internal fun buildMpfApp2(imageSize: Int): ByteArray {
        val tiff = byteArrayOf(0x4D, 0x4D, 0x00, 0x2A, 0x00, 0x00, 0x00, 0x08)
        val mpEntryOffset = 8 + 2 + 3 * 12 + 4
        val entries = ByteArray(2 + 3 * 12 + 4 + 16)
        var o = 0
        entries[o++] = 0
        entries[o++] = 3
        // MPFVersion
        entries[o++] = 0xB0.toByte(); entries[o++] = 0x00
        entries[o++] = 0x00; entries[o++] = 0x07
        entries[o++] = 0; entries[o++] = 0; entries[o++] = 0; entries[o++] = 4
        entries[o++] = 0x30; entries[o++] = 0x31; entries[o++] = 0x30; entries[o++] = 0x30
        // NumberOfImages = 1
        entries[o++] = 0xB0.toByte(); entries[o++] = 0x01
        entries[o++] = 0x00; entries[o++] = 0x04
        entries[o++] = 0; entries[o++] = 0; entries[o++] = 0; entries[o++] = 1
        entries[o++] = 0; entries[o++] = 0; entries[o++] = 0; entries[o++] = 1
        // MPEntry
        entries[o++] = 0xB0.toByte(); entries[o++] = 0x02
        entries[o++] = 0x00; entries[o++] = 0x07
        entries[o++] = 0; entries[o++] = 0; entries[o++] = 0; entries[o++] = 16
        entries[o++] = ((mpEntryOffset shr 24) and 0xFF).toByte()
        entries[o++] = ((mpEntryOffset shr 16) and 0xFF).toByte()
        entries[o++] = ((mpEntryOffset shr 8) and 0xFF).toByte()
        entries[o++] = (mpEntryOffset and 0xFF).toByte()
        // next IFD
        entries[o++] = 0; entries[o++] = 0; entries[o++] = 0; entries[o++] = 0
        // MP entry data
        val dv = ByteBuffer.wrap(entries, o, 16).order(ByteOrder.BIG_ENDIAN)
        dv.putInt(0x00030000)
        dv.putInt(imageSize)
        dv.putInt(0)
        dv.putInt(0)

        val mpfHeader = "MPF\u0000".toByteArray(Charsets.US_ASCII)
        val body = mpfHeader + tiff + entries
        val segLen = body.size + 2
        return byteArrayOf(
            0xFF.toByte(), 0xE2.toByte(),
            ((segLen shr 8) and 0xFF).toByte(),
            (segLen and 0xFF).toByte(),
        ) + body
    }
}
