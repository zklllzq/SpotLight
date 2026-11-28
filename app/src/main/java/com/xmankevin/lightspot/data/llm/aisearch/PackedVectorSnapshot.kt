package com.xmankevin.lightspot.data.llm.aisearch

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * 连续块索引的落库形态：与 [PackedVectorIndex] 同构（int8 编码 + 每行反量化系数），写在同一份 vector_store.db。
 * 查找冷启动读这份，不必再扫 vec_rows BLOB。vec_rows 仍是逐条 fp32 向量真相源。
 */
class PackedVectorSnapshot(
    val dimension: Int,
    val ids: List<String>,
    val codes: ByteArray,
    val scales: FloatArray,
) {
    fun isConsistent(): Boolean {
        if (ids.isEmpty()) return codes.isEmpty() && scales.isEmpty()
        return dimension > 0 && codes.size == ids.size * dimension && scales.size == ids.size
    }

    fun encodeIds(): ByteArray {
        val utf8 = ids.map { it.toByteArray(Charsets.UTF_8) }
        val size = 4 + utf8.sumOf { 4 + it.size }
        val buf = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN)
        buf.putInt(ids.size)
        for (bytes in utf8) {
            buf.putInt(bytes.size)
            buf.put(bytes)
        }
        return buf.array()
    }

    fun encodeScales(): ByteArray {
        val buf = ByteBuffer.allocate(4 * scales.size).order(ByteOrder.LITTLE_ENDIAN)
        for (x in scales) buf.putFloat(x)
        return buf.array()
    }

    companion object {
        /** 1 = fp32 连续块；2 = int8 + 行系数。格式不符一律从 vec_rows 重建。 */
        const val FORMAT = 2

        fun decode(dimension: Int, idsBlob: ByteArray, codes: ByteArray, scalesBlob: ByteArray): PackedVectorSnapshot? {
            val ids = decodeIds(idsBlob) ?: return null
            if (scalesBlob.size % 4 != 0) return null
            val buf = ByteBuffer.wrap(scalesBlob).order(ByteOrder.LITTLE_ENDIAN)
            val scales = FloatArray(scalesBlob.size / 4) { buf.float }
            return PackedVectorSnapshot(dimension, ids, codes, scales).takeIf { it.isConsistent() }
        }

        fun decodeIds(blob: ByteArray): List<String>? {
            return runCatching {
                val buf = ByteBuffer.wrap(blob).order(ByteOrder.LITTLE_ENDIAN)
                val count = buf.int
                if (count < 0) return null
                val out = ArrayList<String>(count)
                repeat(count) {
                    val len = buf.int
                    if (len < 0 || len > buf.remaining()) return null
                    val bytes = ByteArray(len)
                    buf.get(bytes)
                    out.add(String(bytes, Charsets.UTF_8))
                }
                if (buf.hasRemaining()) return null
                out
            }.getOrNull()
        }
    }
}
