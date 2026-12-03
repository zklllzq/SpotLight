package com.xmankevin.lightspot.data.image

import coil3.disk.DiskCache
import java.util.concurrent.ConcurrentHashMap

/**
 * 缓存库原图是 Base64，整份解码很重。图片进屏时预热、长图判断、原图检测会同时发现磁盘未命中；
 * 同一磁盘键同时只放一处去解码并写盘，其余等它写完后直接读盘。
 */
internal object ArticleImageDiskFillGate {
    private val locks = ConcurrentHashMap<String, Any>()

    /** [readDisk] 命中直接返回；否则持键锁再查一次，仍未命中才 [fill]。阻塞调用，须在 IO 线程。 */
    fun <T : Any> readOrFill(key: String, readDisk: () -> T?, fill: () -> T?): T? {
        readDisk()?.let { return it }
        val lock = locks.computeIfAbsent(key) { Any() }
        try {
            synchronized(lock) {
                readDisk()?.let { return it }
                return fill()
            }
        } finally {
            locks.remove(key, lock)
        }
    }

    fun write(disk: DiskCache, key: String, bytes: ByteArray): Boolean {
        val editor = disk.openEditor(key) ?: return false
        return runCatching {
            disk.fileSystem.write(editor.data) { write(bytes) }
            editor.commit()
            true
        }.getOrElse {
            runCatching { editor.abort() }
            false
        }
    }
}
