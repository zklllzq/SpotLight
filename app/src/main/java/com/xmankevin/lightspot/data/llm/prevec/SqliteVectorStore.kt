package com.xmankevin.lightspot.data.llm.prevec
import android.content.Context
import android.os.Build
import android.util.Log
import com.xmankevin.lightspot.BuildConfig
import com.xmankevin.lightspot.data.llm.aisearch.PackedVectorIndex
import com.xmankevin.lightspot.data.llm.aisearch.PackedVectorSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

/**
 * 基于 SQLite 的向量存储：预向量化/增强预向量化数据与文章绑定，持久化于应用数据目录（非缓存）。
 * 表结构：vec_meta(dim / rows_rev / packed_*)、vec_rows(id, vector BLOB)、vec_packed（int8 连续块索引分块落库）；
 * 相似度用余弦（归一化后点积，检索面为 int8 近似）。
 * 快照随写入合并延迟落盘：vec_rows 每次增删在同事务递增 rows_rev，快照记 packed_rev；冷启动二者不等即从 vec_rows 重建。
 * 若存在 libsqlite_vec.so，在 API 28+ 下会尝试 loadExtension，成功后 [vecExtensionLoaded] 为 true，可选用 vec0 虚拟表做 KNN。
 *
 * @param dbFile 数据库文件路径；默认 `filesDir/vector_store.db`。不感兴趣副本可使用独立路径以免随资讯缓存清理被删。
 */
class SqliteVectorStore(
    private val context: Context,
    dbFile: File = File(context.filesDir, "vector_store.db"),
) : VectorStore {

    private val dbFile: File = dbFile.apply { parentFile?.mkdirs() }
    @Volatile
    private var db: android.database.sqlite.SQLiteDatabase? = null
    @Volatile
    private var dimension: Int = 0
    /** 若已成功加载 sqlite-vec 扩展则为 true，可选用 vec0 建表与 KNN SQL */
    @Volatile
    var vecExtensionLoaded: Boolean = false
        private set

    private val packedIndex = PackedVectorIndex()
    @Volatile
    private var packedReady: Boolean = false

    /** 内存索引领先于已落盘快照（合并写，见 [schedulePackedPersist]）。 */
    @Volatile
    private var packedDirty: Boolean = false
    @Volatile
    private var packedPersistScheduled: Boolean = false
    private val contentRevision = MutableStateFlow(0L)
    private val packedPersistExecutor: ScheduledExecutorService by lazy {
        Executors.newSingleThreadScheduledExecutor { r ->
            Thread(r, "VectorPackedPersist").apply { isDaemon = true }
        }
    }

    private fun ensureOpen() {
        if (db?.isOpen == true) return
        synchronized(this) {
            if (db?.isOpen == true) return@synchronized
            db = android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(dbFile, null).apply {
                // 减轻向量写入与 UI/其它读路径争抢（insert/search 仍在 Dispatchers.IO）
                try {
                    execSQL("PRAGMA journal_mode=WAL")
                    execSQL("PRAGMA synchronous=NORMAL")
                    // 限制 WAL 文件无界增长与 mmap 内存占用：每累积约 1000 页（默认 4KB/页 ≈ 4MB）
                    // 自动 checkpoint 回写主库，避免向量数据越多 WAL 越大、进程基线内存随之膨胀。
                    execSQL("PRAGMA wal_autocheckpoint=1000")
                } catch (_: Exception) { /* 部分 OEM SQLite 行为差异，忽略 */ }
                execSQL("""
                    CREATE TABLE IF NOT EXISTS vec_meta (k TEXT PRIMARY KEY, v INTEGER)
                """.trimIndent())
                execSQL("""
                    CREATE TABLE IF NOT EXISTS vec_rows (id TEXT PRIMARY KEY, vector BLOB NOT NULL, updated_at INTEGER)
                """.trimIndent())
                execSQL("CREATE INDEX IF NOT EXISTS idx_vec_rows_updated ON vec_rows(updated_at)")
                execSQL("""
                    CREATE TABLE IF NOT EXISTS vec_packed (
                        k TEXT PRIMARY KEY,
                        blob BLOB NOT NULL
                    )
                """.trimIndent())
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    val libPath = context.applicationInfo.nativeLibraryDir + "/libsqlite_vec.so"
                    try {
                        val loadExt = android.database.sqlite.SQLiteDatabase::class.java
                            .getMethod("loadExtension", String::class.java)
                        loadExt.invoke(this, libPath)
                        vecExtensionLoaded = true
                    } catch (_: Throwable) { /* 系统 SQLite 多数未开放 loadExtension，继续用 BLOB KNN */ }
                }
                dimension = try {
                    rawQuery("SELECT v FROM vec_meta WHERE k = 'dim'", null).use { c ->
                        if (c.moveToFirst()) c.getInt(0) else 0
                    }
                } catch (_: Exception) { 0 }
            }
            db?.let { migrateToNormalizedVectorsIfNeeded(it) }
        }
    }

    /**
     * 从库一次按行数灌入连续块。只许升级弹窗或首帧后 hydrate 调用；
     * [ensureOpen] / [isAvailable] / 第一帧不得走这里。
     */
    private fun rebuildPackedIndex(d: android.database.sqlite.SQLiteDatabase) {
        val rows = ArrayList<Pair<String, FloatArray>>()
        d.rawQuery("SELECT id, vector FROM vec_rows", null).use { cursor ->
            while (cursor.moveToNext()) {
                val id = cursor.getString(0) ?: continue
                val blob = cursor.getBlob(1) ?: continue
                val vec = blobToFloatArray(blob) ?: continue
                rows.add(id to vec)
            }
        }
        packedIndex.replaceAllFromVectors(rows)
        packedReady = true
        persistPacked(d)
    }

    /** 整份快照一次事务写入；调用方已在事务内则并入。 */
    private fun persistPacked(d: android.database.sqlite.SQLiteDatabase) {
        val snap = packedIndex.toSnapshot()
        val ownTransaction = !d.inTransaction()
        if (ownTransaction) d.beginTransaction()
        try {
            val rowsRev = metaInt(d, META_ROWS_REV) ?: 0
            d.execSQL("DELETE FROM vec_packed")
            writeChunked(d, BLOB_IDS, snap.encodeIds())
            writeChunked(d, BLOB_CODES, snap.codes)
            writeChunked(d, BLOB_SCALES, snap.encodeScales())
            setMeta(d, "packed_format", PackedVectorSnapshot.FORMAT)
            setMeta(d, "packed_dim", snap.dimension)
            setMeta(d, "packed_count", snap.ids.size)
            setMeta(d, META_PACKED_REV, rowsRev)
            if (ownTransaction) d.setTransactionSuccessful()
        } finally {
            if (ownTransaction) d.endTransaction()
        }
        packedDirty = false
    }

    private fun loadPacked(d: android.database.sqlite.SQLiteDatabase): Boolean {
        val format = metaInt(d, "packed_format") ?: return false
        if (format != PackedVectorSnapshot.FORMAT) return false
        if (metaInt(d, META_PACKED_REV) != (metaInt(d, META_ROWS_REV) ?: 0)) return false
        val dim = metaInt(d, "packed_dim") ?: return false
        val count = metaInt(d, "packed_count") ?: return false
        val rowCount = d.rawQuery("SELECT COUNT(*) FROM vec_rows", null).use { c ->
            if (c.moveToFirst()) c.getInt(0) else 0
        }
        if (count != rowCount) return false
        val idsBlob = readChunked(d, BLOB_IDS) ?: return false
        val codes = readChunked(d, BLOB_CODES) ?: return false
        val scalesBlob = readChunked(d, BLOB_SCALES) ?: return false
        val snap = PackedVectorSnapshot.decode(dim, idsBlob, codes, scalesBlob) ?: return false
        packedIndex.restore(snap)
        packedReady = true
        packedDirty = false
        if (dimension == 0 && snap.dimension > 0) dimension = snap.dimension
        return true
    }

    /** 单行 BLOB 受 CursorWindow（约 2MB）限制：按 [PACKED_CHUNK_BYTES] 分块写成 `name:序号` 多行。 */
    private fun writeChunked(d: android.database.sqlite.SQLiteDatabase, name: String, bytes: ByteArray) {
        var offset = 0
        var index = 0
        do {
            val end = minOf(bytes.size, offset + PACKED_CHUNK_BYTES)
            d.execSQL(
                "INSERT OR REPLACE INTO vec_packed (k, blob) VALUES (?, ?)",
                arrayOf("$name:$index", bytes.copyOfRange(offset, end)),
            )
            offset = end
            index++
        } while (offset < bytes.size)
        setMeta(d, "packed_${name}_chunks", index)
    }

    private fun readChunked(d: android.database.sqlite.SQLiteDatabase, name: String): ByteArray? {
        val chunks = metaInt(d, "packed_${name}_chunks") ?: return null
        val parts = ArrayList<ByteArray>(chunks)
        for (index in 0 until chunks) parts.add(packedBlob(d, "$name:$index") ?: return null)
        val out = ByteArray(parts.sumOf { it.size })
        var offset = 0
        for (part in parts) {
            System.arraycopy(part, 0, out, offset, part.size)
            offset += part.size
        }
        return out
    }

    private fun setMeta(d: android.database.sqlite.SQLiteDatabase, key: String, value: Int) {
        d.execSQL("INSERT OR REPLACE INTO vec_meta (k, v) VALUES (?, ?)", arrayOf<Any>(key, value))
    }

    /** vec_rows 每次增删在同一事务内调用；与快照的 packed_rev 对照判断快照是否落后。 */
    private fun bumpRowsRevision(d: android.database.sqlite.SQLiteDatabase) {
        d.execSQL(
            "INSERT INTO vec_meta (k, v) VALUES ('$META_ROWS_REV', 1) " +
                "ON CONFLICT(k) DO UPDATE SET v = v + 1",
        )
    }

    /** 连续写入合并为一次快照落盘；进程在窗口内被杀则下次冷启动按 rev 不等重建。 */
    private fun schedulePackedPersist() {
        packedDirty = true
        if (packedPersistScheduled) return
        packedPersistScheduled = true
        packedPersistExecutor.schedule({ flushPackedIfDirty() }, PACKED_PERSIST_DELAY_MS, TimeUnit.MILLISECONDS)
    }

    private fun flushPackedIfDirty() {
        synchronized(this) {
            packedPersistScheduled = false
            if (!packedDirty || !packedReady) return
            ensureOpen()
            val d = db ?: return
            runCatching { persistPacked(d) }.onFailure { e -> Log.w("LightSpot/SemanticSearch", "persist packed snapshot failed", e) }
        }
    }

    private fun metaInt(d: android.database.sqlite.SQLiteDatabase, key: String): Int? =
        try {
            d.rawQuery("SELECT v FROM vec_meta WHERE k = ?", arrayOf(key)).use { c ->
                if (c.moveToFirst()) c.getInt(0) else null
            }
        } catch (_: Exception) {
            null
        }

    private fun packedBlob(d: android.database.sqlite.SQLiteDatabase, key: String): ByteArray? =
        try {
            d.rawQuery("SELECT blob FROM vec_packed WHERE k = ?", arrayOf(key)).use { c ->
                if (c.moveToFirst()) c.getBlob(0) else null
            }
        } catch (_: Exception) {
            null
        }

    private fun rebuildPackedIndexLocked() {
        synchronized(this) {
            ensureOpen()
            val d = db ?: return
            rebuildPackedIndex(d)
        }
    }

    private fun hydratePackedIndexLocked() {
        synchronized(this) {
            if (packedReady) return
            ensureOpen()
            val d = db ?: return
            if (!loadPacked(d)) rebuildPackedIndex(d)
        }
    }

    override suspend fun rebuildPackedIndexForUpgrade() = withContext(Dispatchers.IO) {
        rebuildPackedIndexLocked()
    }

    override fun packedNeedsRebuildForUpgrade(): Boolean {
        if (!dbFile.exists()) return false
        return try {
            android.database.sqlite.SQLiteDatabase.openDatabase(
                dbFile.absolutePath,
                null,
                android.database.sqlite.SQLiteDatabase.OPEN_READONLY,
            ).use { d -> packedNeedsRebuildFrom(d) }
        } catch (_: Exception) {
            true
        }
    }

    private fun packedNeedsRebuildFrom(d: android.database.sqlite.SQLiteDatabase): Boolean {
        val rowCount = try {
            d.rawQuery("SELECT COUNT(*) FROM vec_rows", null).use { c ->
                if (c.moveToFirst()) c.getInt(0) else 0
            }
        } catch (_: Exception) {
            return false
        }
        val format = metaInt(d, "packed_format")
        val dim = metaInt(d, "packed_dim") ?: 0
        val count = metaInt(d, "packed_count") ?: -1
        if (rowCount == 0) return count > 0
        val expectedDim = when {
            dimension > 0 -> dimension
            dim > 0 -> dim
            else -> 0
        }
        val codesBytes = try {
            d.rawQuery(
                "SELECT SUM(LENGTH(blob)) FROM vec_packed WHERE k LIKE '$BLOB_CODES:%'",
                null,
            ).use { c -> if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else null }
        } catch (_: Exception) {
            null
        }
        val packedRev = metaInt(d, META_PACKED_REV)
        val rowsRev = metaInt(d, META_ROWS_REV) ?: 0
        val hash = if (codesBytes != null && dim > 0 && packedRev != null) "$dim:$count:$codesBytes:$packedRev" else null
        val expectedHash = if (expectedDim > 0) "$expectedDim:$rowCount:${rowCount.toLong() * expectedDim}:$rowsRev" else null
        return com.xmankevin.lightspot.core.migration.PackedIndexValidity.probe(
            packedFormat = format?.toString(),
            expectedFormat = PackedVectorSnapshot.FORMAT.toString(),
            storedDim = dim,
            expectedDim = expectedDim,
            storedRows = count,
            expectedRows = rowCount,
            snapshotHash = hash,
            expectedSnapshotHash = expectedHash,
        ).requiresRebuild
    }

    override suspend fun hydratePackedIndexAfterFirstFrame() = withContext(Dispatchers.IO) {
        if (packedReady) return@withContext
        hydratePackedIndexLocked()
    }

    /**
     * 一次性迁移：旧版本以原始（未归一化）向量存储；统一改存 L2 归一化向量，使 [search] 可跳过逐行归一化、
     * 直接用点积得到余弦分数（提速且不改变检索质量）。完成后写入 vec_meta('normalized'=1)，幂等可重入。
     */
    private fun migrateToNormalizedVectorsIfNeeded(d: android.database.sqlite.SQLiteDatabase) {
        val already = try {
            d.rawQuery("SELECT v FROM vec_meta WHERE k = 'normalized'", null).use { c ->
                if (c.moveToFirst()) c.getInt(0) else 0
            }
        } catch (_: Exception) { 0 }
        if (already == 1) return
        try {
            val allIds = ArrayList<String>()
            d.rawQuery("SELECT id FROM vec_rows", null).use { c ->
                while (c.moveToNext()) c.getString(0)?.let { allIds.add(it) }
            }
            allIds.chunked(searchBatchSize).forEach { batch ->
                val placeholders = batch.joinToString(separator = ",") { "?" }
                val rows = LinkedHashMap<String, ByteArray>(batch.size)
                d.rawQuery("SELECT id, vector FROM vec_rows WHERE id IN ($placeholders)", batch.toTypedArray()).use { c ->
                    while (c.moveToNext()) {
                        val id = c.getString(0) ?: continue
                        val blob = c.getBlob(1) ?: continue
                        rows[id] = blob
                    }
                }
                d.beginTransaction()
                try {
                    for ((id, blob) in rows) {
                        val vec = blobToFloatArray(blob) ?: continue
                        d.execSQL("UPDATE vec_rows SET vector = ? WHERE id = ?", arrayOf(floatArrayToBlob(normalize(vec)), id))
                    }
                    d.setTransactionSuccessful()
                } finally {
                    d.endTransaction()
                }
            }
            d.execSQL("INSERT OR REPLACE INTO vec_meta (k, v) VALUES ('normalized', 1)")
            if (BuildConfig.DEBUG) Log.d("LightSpot/SemanticSearch", "SqliteVectorStore: migrated ${allIds.size} rows to L2-normalized vectors")
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) Log.d("LightSpot/SemanticSearch", "SqliteVectorStore: normalize migration failed: ${e.message}")
        }
    }

    override fun isAvailable(): Boolean {
        ensureOpen()
        return db?.isOpen == true
    }

    override suspend fun insert(id: String, vector: FloatArray) = withContext(Dispatchers.IO) {
        if (vector.isEmpty()) return@withContext
        synchronized(this@SqliteVectorStore) {
            ensureOpen()
            val d = db ?: return@synchronized
            // 统一以 L2 归一化向量入库：search 可跳过逐行归一化，余弦相似度等价不变。
            val blob = floatArrayToBlob(normalize(vector))
            if (dimension == 0) {
                dimension = vector.size
                d.execSQL("INSERT OR REPLACE INTO vec_meta (k, v) VALUES ('dim', $dimension)")
                if (BuildConfig.DEBUG) Log.d("LightSpot/SemanticSearch", "SqliteVectorStore.insert: first insert dimension=$dimension")
            } else if (dimension != vector.size) {
                if (BuildConfig.DEBUG) Log.d("LightSpot/SemanticSearch", "SqliteVectorStore.insert: skip dimension mismatch (stored=$dimension vector.size=${vector.size})")
                return@synchronized
            }
            d.beginTransaction()
            try {
                d.execSQL(
                    "INSERT OR REPLACE INTO vec_rows (id, vector, updated_at) VALUES (?, ?, ?)",
                    arrayOf(id, blob, System.currentTimeMillis()),
                )
                bumpRowsRevision(d)
                d.setTransactionSuccessful()
            } finally {
                d.endTransaction()
            }
            if (packedReady) {
                packedIndex.insert(id, normalize(vector))
                schedulePackedPersist()
            }
            contentRevision.update { it + 1L }
        }
    }

    /** 每批读取行数，避免 CursorWindow 单次加载超 2MB 导致 NO_MEMORY。384 维 × 4 字节 + id ≈ 1.6KB/行，400 行 ≈ 640KB。 */
    private val searchBatchSize = 400

    override suspend fun search(queryVector: FloatArray, k: Int): List<Pair<String, Float>> = withContext(Dispatchers.IO) {
        if (queryVector.isEmpty() || k <= 0 || !isAvailable()) return@withContext emptyList()
        if (BuildConfig.DEBUG) Log.d("LightSpot/SemanticSearch", "SqliteVectorStore.search: dimension=$dimension queryVector.size=${queryVector.size}")
        if (dimension != queryVector.size) {
            if (BuildConfig.DEBUG) Log.d("LightSpot/SemanticSearch", "SqliteVectorStore.search: return empty (dimension mismatch)")
            return@withContext emptyList()
        }
        if (!packedReady) {
            hydratePackedIndexAfterFirstFrame()
        }
        if (!packedReady) return@withContext emptyList()
        // 索引原位增删（不再整块换引用），检索与写入须同锁；原生扫描为毫秒级。
        val taken = synchronized(this@SqliteVectorStore) { packedIndex.search(queryVector, k) }
        if (BuildConfig.DEBUG) Log.d("LightSpot/SemanticSearch", "SqliteVectorStore.search: packed=${packedIndex.size()} return ${taken.size} results")
        return@withContext taken
    }

    override suspend fun getDimension(): Int = withContext(Dispatchers.IO) {
        ensureOpen()
        dimension
    }

    override suspend fun getVectorsByIds(ids: Set<String>): Map<String, FloatArray> = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) return@withContext emptyMap()
        ensureOpen()
        val d = db ?: return@withContext emptyMap()
        val result = mutableMapOf<String, FloatArray>()
        ids.chunked(500).forEach { batch ->
            val placeholders = batch.joinToString(separator = ",") { "?" }
            val c = d.rawQuery("SELECT id, vector FROM vec_rows WHERE id IN ($placeholders)", batch.toTypedArray())
            try {
                while (c.moveToNext()) {
                    val id = c.getString(0) ?: continue
                    val blob = c.getBlob(1) ?: continue
                    blobToFloatArray(blob)?.let { result[id] = it }
                }
            } finally {
                c.close()
            }
        }
        result
    }

    override suspend fun removeIds(ids: Set<String>) = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) return@withContext
        synchronized(this@SqliteVectorStore) {
            ensureOpen()
            val d = db ?: return@synchronized
            d.beginTransaction()
            try {
                ids.chunked(500).forEach { batch ->
                    val placeholders = batch.joinToString(separator = ",") { "?" }
                    d.execSQL("DELETE FROM vec_rows WHERE id IN ($placeholders)", batch.toTypedArray())
                }
                bumpRowsRevision(d)
                d.setTransactionSuccessful()
            } finally {
                d.endTransaction()
            }
            if (packedReady) {
                packedIndex.removeIds(ids)
                schedulePackedPersist()
            }
            contentRevision.update { it + 1L }
        }
    }

    override suspend fun containsIds(ids: Set<String>): Set<String> = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) return@withContext emptySet()
        ensureOpen()
        val d = db ?: return@withContext emptySet()
        // 使用 IN 子句批量查询已存在的 id；调用方保证 ids 规模有限（如首屏或缓存前 N 条）
        val placeholders = ids.joinToString(separator = ",") { "?" }
        val args = ids.toTypedArray()
        val existing = mutableSetOf<String>()
        val c = d.rawQuery("SELECT id FROM vec_rows WHERE id IN ($placeholders)", args)
        try {
            while (c.moveToNext()) {
                c.getString(0)?.let { existing.add(it) }
            }
        } finally {
            c.close()
        }
        existing
    }

    override suspend fun updatedAtByIds(ids: Set<String>): Map<String, Long> = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) return@withContext emptyMap()
        ensureOpen()
        val d = db ?: return@withContext emptyMap()
        val placeholders = ids.joinToString(separator = ",") { "?" }
        val args = ids.toTypedArray()
        val times = HashMap<String, Long>(ids.size)
        val c = d.rawQuery("SELECT id, updated_at FROM vec_rows WHERE id IN ($placeholders)", args)
        try {
            while (c.moveToNext()) {
                val id = c.getString(0) ?: continue
                val at = if (c.isNull(1)) 0L else c.getLong(1)
                if (at > 0L) times[id] = at
            }
        } finally {
            c.close()
        }
        times
    }

    override suspend fun getAllIds(): Set<String> = withContext(Dispatchers.IO) {
        if (!isAvailable()) return@withContext emptySet()
        val d = db ?: return@withContext emptySet()
        val result = mutableSetOf<String>()
        val c = d.rawQuery("SELECT id FROM vec_rows", null)
        try {
            while (c.moveToNext()) {
                c.getString(0)?.let { result.add(it) }
            }
        } finally {
            c.close()
        }
        result
    }

    override suspend fun clear() = withContext(Dispatchers.IO) {
        synchronized(this@SqliteVectorStore) {
            ensureOpen()
            val d = db ?: return@synchronized
            d.beginTransaction()
            try {
                d.execSQL("DELETE FROM vec_rows")
                d.execSQL("DELETE FROM vec_meta WHERE k = 'dim'")
                bumpRowsRevision(d)
                dimension = 0
                packedIndex.clear()
                packedReady = true
                persistPacked(d)
                d.setTransactionSuccessful()
            } finally {
                d.endTransaction()
            }
            contentRevision.update { it + 1L }
        }
    }

    override fun contentRevisionFlow(): Flow<Long> = contentRevision

    private fun floatArrayToBlob(arr: FloatArray): ByteArray {
        val buf = ByteBuffer.allocate(4 * arr.size).order(ByteOrder.LITTLE_ENDIAN)
        arr.forEach { buf.putFloat(it) }
        return buf.array()
    }

    private fun blobToFloatArray(blob: ByteArray): FloatArray? {
        if (blob.size % 4 != 0) return null
        val buf = ByteBuffer.wrap(blob).order(ByteOrder.LITTLE_ENDIAN)
        return FloatArray(blob.size / 4) { buf.float }
    }

    private fun normalize(a: FloatArray): FloatArray {
        var sum = 0.0
        for (x in a) sum += x * x
        val norm = kotlin.math.sqrt(sum)
        if (norm <= 0) return a
        return FloatArray(a.size) { (a[it] / norm).toFloat() }
    }

    private fun dot(a: FloatArray, b: FloatArray): Float {
        if (a.size != b.size) return 0f
        var s = 0.0
        for (i in a.indices) s += a[i] * b[i]
        return s.toFloat()
    }

    private companion object {
        const val META_ROWS_REV = "rows_rev"
        const val META_PACKED_REV = "packed_rev"
        const val BLOB_IDS = "ids"
        const val BLOB_CODES = "codes"
        const val BLOB_SCALES = "scales"
        const val PACKED_CHUNK_BYTES = 1 shl 20
        const val PACKED_PERSIST_DELAY_MS = 3_000L
    }

    /** 关闭并释放；调用后 isAvailable() 为 false，再次 insert/search 会重新打开 */
    fun close() {
        synchronized(this) {
            db?.close()
            db = null
        }
    }
}
