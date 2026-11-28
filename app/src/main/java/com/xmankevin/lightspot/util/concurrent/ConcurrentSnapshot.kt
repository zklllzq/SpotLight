package com.xmankevin.lightspot.util.concurrent

import java.util.concurrent.ConcurrentHashMap

/**
 * Kotlin stdlib `Iterable.toSet()` / `Map.toMap()` / `Iterable.toList()` 在
 * `Collection.size == 1` 时走 `iterator().next()`。这与 [ConcurrentHashMap] /
 * [ConcurrentHashMap.newKeySet] 的 size 非原子：并发 remove 会抛
 * [NoSuchElementException]。Release + ColorOS 把后台协程未捕获异常当进程闪退。
 *
 * 快照必须走 Java 集合构造（iterator / addAll），禁止 Kotlin 单元素快路径。
 */
fun <T> snapshotConcurrentSet(source: MutableSet<T>): Set<T> = HashSet(source)

fun <K, V> snapshotConcurrentMap(source: ConcurrentHashMap<K, V>): Map<K, V> = HashMap(source)

fun <K> snapshotConcurrentKeys(source: ConcurrentHashMap<K, *>): Set<K> = HashSet(source.keys)

fun <V> snapshotConcurrentValues(source: ConcurrentHashMap<*, V>): List<V> = ArrayList(source.values)
