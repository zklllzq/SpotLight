package com.xmankevin.lightspot.util.concurrent

import java.io.File

/**
 * 文件时间与大小各读一次后的定格值。
 *
 * 排序比较器里现读 [File.lastModified]：别的线程同时写入、或命中时刷新时间，同一文件前后两次读数不同，
 * TimSort 判定比较规则自相矛盾，直接抛 `IllegalArgumentException: Comparison method violates its general contract!`。
 * 缓存目录按时间清理一律先拍这份快照再排序。
 */
data class FileStatSnapshot(val file: File, val lastModifiedMs: Long, val bytes: Long)

fun Iterable<File>.statSnapshots(): List<FileStatSnapshot> =
    map { FileStatSnapshot(it, it.lastModified(), it.length()) }

/** 最旧在前。 */
fun Iterable<File>.sortedByLastModifiedSnapshot(): List<File> =
    statSnapshots().sortedBy { it.lastModifiedMs }.map { it.file }

/** 最新在前。 */
fun Iterable<File>.sortedByLastModifiedSnapshotDescending(): List<File> =
    statSnapshots().sortedByDescending { it.lastModifiedMs }.map { it.file }
