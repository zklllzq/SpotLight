package com.xmankevin.lightspot.data.image

import android.graphics.Bitmap
import android.graphics.Gainmap
import android.graphics.ImageDecoder
import android.os.Build
import android.util.Log
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Apple HEIC 的 `urn:com:apple:photo:2020:aux:hdrgainmap` 辅图。
 * ColorOS / 部分 AOSP ImageDecoder 解整文件时不挂 [Bitmap.hasGainmap]，
 * UltraHDRRenderer 也就走不了。这里按 iloc 抽出辅图、包成单 item HEIC 再解，
 * 用 XMP `HDRGainMapHeadroom` 填 [Gainmap] 后回挂到主图。
 */
internal object HeifAuxGainmap {
    private const val Tag = "LightSpot/HdrStill"
    private val AppleAuxUrn = "urn:com:apple:photo:2020:aux:hdrgainmap"
    private val HeadroomRegex = Regex("""HDRGainMapHeadroom>([0-9.]+)""")

    fun containsAppleHdrGainmap(bytes: ByteArray): Boolean {
        if (bytes.size < 32) return false
        val hay = String(bytes.copyOf(minOf(bytes.size, 64 * 1024)), Charsets.ISO_8859_1)
        return hay.contains("hdrgainmap") || hay.contains("HDRGainMap")
    }

    fun parseAppleHeadroom(bytes: ByteArray): Float? {
        val hay = String(bytes.copyOf(minOf(bytes.size, 128 * 1024)), Charsets.ISO_8859_1)
        val m = HeadroomRegex.find(hay) ?: return null
        return m.groupValues[1].toFloatOrNull()?.takeIf { it > 1f }
    }

    /** 主图展示尺寸（已应用 irot）。iPhone 15 为 5712×4284 + 270° → 4284×5712。 */
    fun parsePrimaryDisplaySize(bytes: ByteArray): Pair<Int, Int>? {
        val boxes = parseTopBoxes(bytes)
        val meta = boxes.firstOrNull { it.type == "meta" } ?: return null
        val metaKids = parseChildBoxes(bytes, meta.payloadStart + 4, meta.end)
        val pitm = metaKids.firstOrNull { it.type == "pitm" } ?: return null
        val ver = bytes[pitm.payloadStart].toInt() and 0xff
        var p = pitm.payloadStart + 4
        val primaryId = if (ver == 0) u16(bytes, p) else u32(bytes, p)
        val iprp = metaKids.firstOrNull { it.type == "iprp" } ?: return null
        val ipco = parseChildBoxes(bytes, iprp.payloadStart, iprp.end)
            .firstOrNull { it.type == "ipco" } ?: return null
        val ipma = parseChildBoxes(bytes, iprp.payloadStart, iprp.end)
            .firstOrNull { it.type == "ipma" } ?: return null
        val propBoxes = listIpco(bytes, ipco)
        val assoc = parseIpma(bytes, ipma)[primaryId].orEmpty()
        val ispe = assoc.firstNotNullOfOrNull { idx ->
            propBoxes.getOrNull(idx - 1)?.takeIf { it.type == "ispe" }
        } ?: return null
        val irot = assoc.firstNotNullOfOrNull { idx ->
            propBoxes.getOrNull(idx - 1)?.takeIf { it.type == "irot" }
        }
        if (ispe.payloadStart + 12 > ispe.end) return null
        val width = u32(bytes, ispe.payloadStart + 4)
        val height = u32(bytes, ispe.payloadStart + 8)
        if (width <= 0 || height <= 0) return null
        val angle = irot?.let { bytes[it.payloadStart].toInt() and 0x03 } ?: 0
        return if (angle == 1 || angle == 3) height to width else width to height
    }

    fun parseAuxItem(bytes: ByteArray): AuxItem? {
        val boxes = parseTopBoxes(bytes)
        val meta = boxes.firstOrNull { it.type == "meta" } ?: return null
        val metaKids = parseChildBoxes(bytes, meta.payloadStart + 4, meta.end)
        val iinf = metaKids.firstOrNull { it.type == "iinf" } ?: return null
        val iref = metaKids.firstOrNull { it.type == "iref" }
        val iprp = metaKids.firstOrNull { it.type == "iprp" }
        val iloc = metaKids.firstOrNull { it.type == "iloc" } ?: return null
        val items = parseIinf(bytes, iinf)
        val auxFrom = parseAuxlFromItemId(bytes, iref) ?: return null
        if (items.none { it.id == auxFrom && it.type == "hvc1" }) return null
        val ipco = iprp?.let { parseChildBoxes(bytes, it.payloadStart, it.end) }
            ?.firstOrNull { it.type == "ipco" }
        val ipma = iprp?.let { parseChildBoxes(bytes, it.payloadStart, it.end) }
            ?.firstOrNull { it.type == "ipma" }
        val propBoxes = ipco?.let { listIpco(bytes, it) }.orEmpty()
        val assoc = ipma?.let { parseIpma(bytes, it) }?.get(auxFrom).orEmpty()
        val hvcC = assoc.firstNotNullOfOrNull { idx ->
            propBoxes.getOrNull(idx - 1)?.takeIf { it.type == "hvcC" }
        } ?: return null
        val ispe = assoc.firstNotNullOfOrNull { idx ->
            propBoxes.getOrNull(idx - 1)?.takeIf { it.type == "ispe" }
        }
        val irot = assoc.firstNotNullOfOrNull { idx ->
            propBoxes.getOrNull(idx - 1)?.takeIf { it.type == "irot" }
        }
        val loc = parseIloc(bytes, iloc)[auxFrom] ?: return null
        if (loc.offset < 0 || loc.length <= 0) return null
        val end = loc.offset + loc.length
        if (end > bytes.size) return null
        return AuxItem(
            itemId = auxFrom,
            payload = bytes.copyOfRange(loc.offset, end),
            hvcC = bytes.copyOfRange(hvcC.start, hvcC.end),
            ispe = ispe?.let { bytes.copyOfRange(it.start, it.end) },
            irot = irot?.let { bytes.copyOfRange(it.start, it.end) },
            headroom = parseAppleHeadroom(bytes),
        )
    }

    fun attachToBase(base: Bitmap, heicBytes: ByteArray): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return false
        if (base.hasGainmap()) return true
        val aux = parseAuxItem(heicBytes)
        if (aux == null) {
            Log.w(Tag, "Apple HEIC aux hdrgainmap parse missed")
            return false
        }
        val wrapped = buildSingleItemHeic(aux)
        val gainBmp = decodeHeicBytes(wrapped)
        if (gainBmp == null) {
            Log.w(Tag, "Apple HEIC aux ImageDecoder failed item=${aux.itemId} payload=${aux.payload.size}")
            return false
        }
        val headroom = aux.headroom ?: 4f
        val gainmap = Gainmap(gainBmp).apply {
            setRatioMin(1f, 1f, 1f)
            setRatioMax(headroom, headroom, headroom)
            setGamma(1f, 1f, 1f)
            setEpsilonSdr(0f, 0f, 0f)
            setEpsilonHdr(0f, 0f, 0f)
            setDisplayRatioForFullHdr(headroom)
            setMinDisplayRatioForHdrTransition(1f)
        }
        base.gainmap = gainmap
        Log.i(
            Tag,
            "Apple aux gainmap attached item=${aux.itemId} " +
                "${gainBmp.width}x${gainBmp.height} headroom=$headroom hasGainmap=${base.hasGainmap()}",
        )
        return base.hasGainmap()
    }

    data class AuxItem(
        val itemId: Int,
        val payload: ByteArray,
        val hvcC: ByteArray,
        val ispe: ByteArray?,
        val irot: ByteArray?,
        val headroom: Float?,
    )

    internal data class Box(
        val start: Int,
        val type: String,
        val header: Int,
        val end: Int,
    ) {
        val payloadStart: Int get() = start + header
    }

    private fun parseTopBoxes(bytes: ByteArray): List<Box> =
        parseChildBoxes(bytes, 0, bytes.size)

    internal fun parseChildBoxes(bytes: ByteArray, from: Int, to: Int): List<Box> {
        val out = ArrayList<Box>()
        var off = from
        while (off + 8 <= to) {
            val size32 = u32(bytes, off)
            val type = latin1(bytes, off + 4, 4)
            var header = 8
            var size = size32.toLong()
            if (size32 == 1) {
                if (off + 16 > to) break
                size = u64(bytes, off + 8)
                header = 16
            } else if (size32 == 0) {
                size = (to - off).toLong()
            }
            if (size < header) break
            val end = (off + size).toInt().coerceAtMost(to)
            out.add(Box(off, type, header, end))
            off = end
        }
        return out
    }

    private fun parseIinf(bytes: ByteArray, box: Box): List<PairItem> {
        val ver = bytes[box.payloadStart].toInt() and 0xff
        var p = box.payloadStart + 4
        val count = if (ver == 0) u16(bytes, p).also { p += 2 } else u32(bytes, p).also { p += 4 }
        val items = ArrayList<PairItem>(count)
        var off = p
        repeat(count) {
            if (off + 8 > box.end) return items
            val kids = parseChildBoxes(bytes, off, box.end)
            val infe = kids.firstOrNull() ?: return items
            val iver = bytes[infe.payloadStart].toInt() and 0xff
            var ip = infe.payloadStart + 4
            if (iver >= 2 && ip + 8 <= infe.end) {
                val id = if (iver == 3) u32(bytes, ip).also { ip += 4 } else u16(bytes, ip).also { ip += 2 }
                ip += 2
                val type = latin1(bytes, ip, 4)
                items.add(PairItem(id, type))
            }
            off = infe.end
        }
        return items
    }

    private data class PairItem(val id: Int, val type: String)

    private fun parseAuxlFromItemId(bytes: ByteArray, iref: Box?): Int? {
        if (iref == null) return null
        val ver = bytes[iref.payloadStart].toInt() and 0xff
        var off = iref.payloadStart + 4
        while (off + 8 <= iref.end) {
            val kids = parseChildBoxes(bytes, off, iref.end)
            val ref = kids.firstOrNull() ?: return null
            if (ref.type == "auxl") {
                var p = ref.payloadStart
                val fromId = if (ver == 0) u16(bytes, p).also { p += 2 } else u32(bytes, p).also { p += 4 }
                return fromId
            }
            off = ref.end
        }
        return null
    }

    private fun listIpco(bytes: ByteArray, ipco: Box): List<Box> =
        parseChildBoxes(bytes, ipco.payloadStart, ipco.end)

    private fun parseIpma(bytes: ByteArray, box: Box): Map<Int, List<Int>> {
        val ver = bytes[box.payloadStart].toInt() and 0xff
        val flags = u24(bytes, box.payloadStart + 1)
        var p = box.payloadStart + 4
        val count = u32(bytes, p); p += 4
        val out = HashMap<Int, List<Int>>()
        val largeIndex = flags and 1 != 0
        repeat(count) {
            if (p + 3 > box.end) return out
            val itemId = if (ver == 0) u16(bytes, p).also { p += 2 } else u32(bytes, p).also { p += 4 }
            val assoc = bytes[p].toInt() and 0xff; p += 1
            val props = ArrayList<Int>(assoc)
            repeat(assoc) {
                if (largeIndex) {
                    val raw = u16(bytes, p); p += 2
                    props.add(raw and 0x7fff)
                } else {
                    val raw = bytes[p].toInt() and 0xff; p += 1
                    props.add(raw and 0x7f)
                }
            }
            out[itemId] = props
        }
        return out
    }

    private data class IlocExtent(val offset: Int, val length: Int)

    private fun parseIloc(bytes: ByteArray, box: Box): Map<Int, IlocExtent> {
        val ver = bytes[box.payloadStart].toInt() and 0xff
        var p = box.payloadStart + 4
        val sizes = bytes[p].toInt() and 0xff; p += 1
        val offsetSize = sizes shr 4
        val lengthSize = sizes and 0x0f
        val sizes2 = bytes[p].toInt() and 0xff; p += 1
        val baseOffsetSize = sizes2 shr 4
        val indexSize = if (ver == 1 || ver == 2) sizes2 and 0x0f else 0
        val count = if (ver < 2) u16(bytes, p).also { p += 2 } else u32(bytes, p).also { p += 4 }
        val out = HashMap<Int, IlocExtent>()
        fun readN(n: Int): Int {
            if (n == 0) return 0
            var v = 0
            repeat(n) {
                v = (v shl 8) or (bytes[p].toInt() and 0xff)
                p += 1
            }
            return v
        }
        repeat(count) {
            val itemId = if (ver < 2) u16(bytes, p).also { p += 2 } else u32(bytes, p).also { p += 4 }
            if (ver == 1 || ver == 2) p += 2
            p += 2
            val base = readN(baseOffsetSize)
            val extCount = u16(bytes, p); p += 2
            var off = 0
            var len = 0
            repeat(extCount) {
                if (indexSize > 0) readN(indexSize)
                off = base + readN(offsetSize)
                len = readN(lengthSize)
            }
            out[itemId] = IlocExtent(off, len)
        }
        return out
    }

    private fun buildSingleItemHeic(aux: AuxItem): ByteArray {
        val props = listOfNotNull(aux.hvcC, aux.ispe, aux.irot)
        val ipcoPayload = props.fold(ByteArray(0)) { acc, box -> concat(acc, box) }
        val ipco = box("ipco", ipcoPayload)
        val assoc = ByteArray(2 + 1 + props.size)
        assoc[0] = 0
        assoc[1] = 1
        assoc[2] = props.size.toByte()
        for (i in props.indices) assoc[3 + i] = ((1 shl 7) or (i + 1)).toByte()
        val ipma = fullBox("ipma", 0, 0, concat(u32(1), assoc))
        val iprp = box("iprp", concat(ipco, ipma))
        val infeBody = concat(
            byteArrayOf(0, 0),
            u16(1),
            u16(0),
            "hvc1".toByteArray(Charsets.US_ASCII),
            byteArrayOf(0),
        )
        val infe = fullBox("infe", 2, 0, infeBody)
        val iinf = fullBox("iinf", 0, 0, concat(u16(1), infe))
        val pitm = fullBox("pitm", 0, 0, u16(1))
        val hdlr = hex(
            "00000021" + "68646c72" + "00000000" + "00000000" + "70696374" +
                "00000000" + "00000000" + "00000000" + "00",
        )
        val metaWithoutIloc = concat(hdlr, pitm, iinf, iprp)
        val itemFixed = concat(u16(1), u16(0), u16(0), u16(1))
        val ftyp = concat(
            hex("00000020"),
            "ftyp".toByteArray(),
            "heic".toByteArray(),
            u32(0),
            "mif1".toByteArray(),
            "heic".toByteArray(),
            "miaf".toByteArray(),
        )
        val ilocSize = 8 + 4 + 2 + 2 + itemFixed.size + 8
        val metaPayloadNoSize = 4 + metaWithoutIloc.size + ilocSize
        val metaBoxSize = 8 + metaPayloadNoSize
        val mdatOffset = ftyp.size + metaBoxSize + 8
        val ilocItem = concat(itemFixed, u32(mdatOffset), u32(aux.payload.size))
        val iloc = fullBox(
            "iloc",
            1,
            0,
            concat(byteArrayOf(0x44.toByte(), 0), u16(1), ilocItem),
        )
        val meta = fullBox("meta", 0, 0, concat(metaWithoutIloc, iloc))
        val mdat = box("mdat", aux.payload)
        return concat(ftyp, meta, mdat)
    }

    private fun decodeHeicBytes(bytes: ByteArray): Bitmap? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return null
        val file = File.createTempFile("hdrgain_", ".heic")
        return try {
            file.writeBytes(bytes)
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { _, _, _ -> }
        } catch (t: Throwable) {
            Log.w(Tag, "single-item HEIC decode failed", t)
            null
        } finally {
            file.delete()
        }
    }

    private fun box(type: String, payload: ByteArray): ByteArray =
        concat(u32(8 + payload.size), type.toByteArray(Charsets.US_ASCII), payload)

    private fun fullBox(type: String, version: Int, flags: Int, payload: ByteArray): ByteArray {
        val vf = ByteArray(4)
        vf[0] = version.toByte()
        vf[1] = ((flags shr 16) and 0xff).toByte()
        vf[2] = ((flags shr 8) and 0xff).toByte()
        vf[3] = (flags and 0xff).toByte()
        return box(type, concat(vf, payload))
    }

    private fun u16(v: Int): ByteArray = byteArrayOf(((v shr 8) and 0xff).toByte(), (v and 0xff).toByte())

    private fun u32(v: Int): ByteArray = ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(v).array()

    private fun u16(bytes: ByteArray, off: Int): Int =
        ((bytes[off].toInt() and 0xff) shl 8) or (bytes[off + 1].toInt() and 0xff)

    private fun u24(bytes: ByteArray, off: Int): Int =
        ((bytes[off].toInt() and 0xff) shl 16) or
            ((bytes[off + 1].toInt() and 0xff) shl 8) or
            (bytes[off + 2].toInt() and 0xff)

    private fun u32(bytes: ByteArray, off: Int): Int =
        ((bytes[off].toInt() and 0xff) shl 24) or
            ((bytes[off + 1].toInt() and 0xff) shl 16) or
            ((bytes[off + 2].toInt() and 0xff) shl 8) or
            (bytes[off + 3].toInt() and 0xff)

    private fun u64(bytes: ByteArray, off: Int): Long {
        var v = 0L
        repeat(8) { v = (v shl 8) or (bytes[off + it].toLong() and 0xff) }
        return v
    }

    private fun latin1(bytes: ByteArray, off: Int, len: Int): String =
        String(bytes, off, len, Charsets.ISO_8859_1)

    private fun hex(s: String): ByteArray {
        val clean = s.replace(" ", "")
        return ByteArray(clean.length / 2) { i ->
            clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }

    /**
     * 拼接字节。禁止 `operator ByteArray.plus`（历史 `copyOf() + other` 会无限递归栈溢出）。
     */
    private fun concat(vararg parts: ByteArray): ByteArray {
        val total = parts.sumOf { it.size }
        val out = ByteArray(total)
        var off = 0
        for (p in parts) {
            System.arraycopy(p, 0, out, off, p.size)
            off += p.size
        }
        return out
    }
}
