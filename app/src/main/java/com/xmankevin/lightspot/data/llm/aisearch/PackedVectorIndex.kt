package com.xmankevin.lightspot.data.llm.aisearch

import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * 连续块上的 int8 量化点积 top-k。查找面禁止再走 Kotlin Cursor 抠 BLOB。
 * 逐条 fp32 向量真相源仍是 vec_rows；本索引落在同库 vec_packed，与 insert/remove/clear 双边同步。
 *
 * 每行对称量化：code = round(x / scale)，scale = max|x| / 127；分数 = dot(code) × 行 scale × 查询 scale，
 * 为余弦的近似值。插入经 id→行号表 O(1) 定位，容量按倍增扩，避免逐条整块拷贝。
 */
class PackedVectorIndex {
    private val ids = ArrayList<String>()
    private val rowOf = HashMap<String, Int>()
    private var codes = ByteArray(0)
    private var scales = FloatArray(0)
    private var dimension: Int = 0

    fun size(): Int = ids.size
    fun dimension(): Int = dimension
    fun idAt(index: Int): String = ids[index]

    fun clear() {
        ids.clear()
        rowOf.clear()
        codes = ByteArray(0)
        scales = FloatArray(0)
        dimension = 0
    }

    /** [vector] 须已 L2 归一化；同 id 原位覆盖。 */
    fun insert(id: String, vector: FloatArray) {
        if (vector.isEmpty()) return
        if (dimension == 0) dimension = vector.size
        require(vector.size == dimension) { "dimension mismatch" }
        val row = rowOf[id] ?: ids.size.also { newRow ->
            ensureCapacity(newRow + 1)
            ids.add(id)
            rowOf[id] = newRow
        }
        scales[row] = quantizeInto(vector, codes, row * dimension)
    }

    /** 全量灌入：一次按行数分配。 */
    fun replaceAllFromVectors(rows: List<Pair<String, FloatArray>>) {
        clear()
        if (rows.isEmpty()) return
        val dim = rows[0].second.size
        require(dim > 0) { "dimension mismatch" }
        dimension = dim
        ensureCapacity(rows.size)
        for ((id, vector) in rows) {
            require(vector.size == dim) { "dimension mismatch" }
            insert(id, vector)
        }
    }

    fun toSnapshot(): PackedVectorSnapshot {
        val count = ids.size
        return PackedVectorSnapshot(
            dimension = dimension,
            ids = ArrayList(ids),
            codes = codes.copyOf(count * dimension),
            scales = scales.copyOf(count),
        )
    }

    fun restore(snapshot: PackedVectorSnapshot) {
        require(snapshot.isConsistent()) { "packed snapshot inconsistent" }
        clear()
        dimension = snapshot.dimension
        ids.addAll(snapshot.ids)
        snapshot.ids.forEachIndexed { index, id -> rowOf[id] = index }
        codes = snapshot.codes.copyOf()
        scales = snapshot.scales.copyOf()
    }

    fun removeIds(toRemove: Set<String>) {
        if (toRemove.isEmpty() || ids.isEmpty()) return
        var write = 0
        for (read in ids.indices) {
            val id = ids[read]
            if (id in toRemove) continue
            if (write != read) {
                ids[write] = id
                System.arraycopy(codes, read * dimension, codes, write * dimension, dimension)
                scales[write] = scales[read]
            }
            rowOf[id] = write
            write++
        }
        for (id in toRemove) rowOf.remove(id)
        while (ids.size > write) ids.removeAt(ids.size - 1)
        if (ids.isEmpty()) clear()
    }

    fun search(query: FloatArray, k: Int): List<Pair<String, Float>> {
        if (k <= 0 || ids.isEmpty() || query.size != dimension) return emptyList()
        val queryCodes = ByteArray(dimension)
        val queryScale = quantizeInto(normalize(query), queryCodes, 0)
        val native = nativeTopKOrNull(queryCodes, queryScale, k)
        if (native != null) return native
        return bruteTopK(queryCodes, queryScale, k)
    }

    /** 与原生路径同一量化口径的纯 Kotlin 实现（原生库缺失时兜底、单测对照）。 */
    fun bruteTopK(queryCodes: ByteArray, queryScale: Float, k: Int): List<Pair<String, Float>> {
        val scored = ArrayList<Pair<String, Float>>(ids.size)
        for (i in ids.indices) {
            var dot = 0
            val base = i * dimension
            for (d in 0 until dimension) dot += codes[base + d] * queryCodes[d]
            scored.add(ids[i] to dot * scales[i] * queryScale)
        }
        scored.sortByDescending { it.second }
        return scored.take(k)
    }

    private fun ensureCapacity(rows: Int) {
        if (scales.size >= rows) return
        val next = maxOf(rows, scales.size + (scales.size shr 1), 16)
        codes = codes.copyOf(next * dimension)
        scales = scales.copyOf(next)
    }

    private fun nativeTopKOrNull(queryCodes: ByteArray, queryScale: Float, k: Int): List<Pair<String, Float>>? {
        ensureNativeLoaded()
        if (!nativeAvailable) return null
        val packed = try {
            nativeTopKInt8(codes, scales, queryCodes, queryScale, ids.size, dimension, k)
        } catch (_: Throwable) {
            return null
        } ?: return null
        if (packed.size % 2 != 0) return null
        val out = ArrayList<Pair<String, Float>>(packed.size / 2)
        var i = 0
        while (i < packed.size) {
            val row = packed[i]
            if (row in ids.indices) out.add(ids[row] to java.lang.Float.intBitsToFloat(packed[i + 1]))
            i += 2
        }
        return out
    }

    companion object {
        @Volatile
        var nativeAvailable: Boolean = false
            private set

        @Volatile
        private var nativeLoadAttempted: Boolean = false

        fun ensureNativeLoaded() {
            if (nativeLoadAttempted) return
            synchronized(this) {
                if (nativeLoadAttempted) return
                nativeLoadAttempted = true
                try {
                    System.loadLibrary("lightspot_vecscan")
                    nativeAvailable = true
                } catch (_: Throwable) {
                    nativeAvailable = false
                }
            }
        }

        @JvmStatic
        private external fun nativeTopKInt8(
            codes: ByteArray,
            scales: FloatArray,
            query: ByteArray,
            queryScale: Float,
            count: Int,
            dim: Int,
            k: Int,
        ): IntArray?

        fun normalize(a: FloatArray): FloatArray {
            var sum = 0.0
            for (x in a) sum += x * x
            val norm = sqrt(sum)
            if (norm <= 0.0) return a.copyOf()
            return FloatArray(a.size) { (a[it] / norm).toFloat() }
        }

        /** 对称量化写入 [out]（偏移 [offset]），返回反量化系数；全零向量系数为 0。 */
        internal fun quantizeInto(vector: FloatArray, out: ByteArray, offset: Int): Float {
            var maxAbs = 0f
            for (x in vector) maxAbs = maxOf(maxAbs, abs(x))
            if (maxAbs == 0f) {
                java.util.Arrays.fill(out, offset, offset + vector.size, 0)
                return 0f
            }
            val inv = 127f / maxAbs
            for (d in vector.indices) {
                out[offset + d] = (vector[d] * inv).roundToInt().coerceIn(-127, 127).toByte()
            }
            return maxAbs / 127f
        }
    }
}
