package com.xmankevin.lightspot.data.usage

fun mergeImportedUsageDuration(localMs: Long, importedMs: Long?): Long {
    val local = localMs.coerceAtLeast(0L)
    val imported = importedMs ?: return local
    return local + imported.coerceAtLeast(0L)
}

fun usageDurationForExport(durationMs: Long): Long = durationMs.coerceAtLeast(0L)
