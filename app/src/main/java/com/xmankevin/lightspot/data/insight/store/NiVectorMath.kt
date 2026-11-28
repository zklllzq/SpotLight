package com.xmankevin.lightspot.data.insight.store
import kotlin.math.sqrt

fun normalizeFloatVector(a: FloatArray): FloatArray {
    var sum = 0.0
    for (x in a) sum += x * x
    val norm = sqrt(sum)
    if (norm <= 0) return a
    return FloatArray(a.size) { (a[it] / norm).toFloat() }
}

fun dotProductFloatVectors(a: FloatArray, b: FloatArray): Float {
    if (a.size != b.size) return 0f
    var s = 0.0
    for (i in a.indices) s += a[i] * b[i]
    return s.toFloat()
}

fun cosineSimilarityFloatVectors(a: FloatArray, b: FloatArray): Float {
    if (a.size != b.size || a.isEmpty()) return 0f
    val na = normalizeFloatVector(a)
    val nb = normalizeFloatVector(b)
    return dotProductFloatVectors(na, nb).coerceIn(-1f, 1f)
}

fun maxCosineWithPrototypeVectors(vec: FloatArray, prototypes: List<FloatArray>): Float {
    if (prototypes.isEmpty()) return 0f
    val n = normalizeFloatVector(vec)
    var max = -1f
    for (p in prototypes) {
        if (p.isEmpty()) continue
        val c = dotProductFloatVectors(n, normalizeFloatVector(p))
        if (c > max) max = c
    }
    return max
}
