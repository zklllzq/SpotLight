package com.xmankevin.lightspot.data.insight.profile
import com.xmankevin.lightspot.data.prefs.ReadLinksDataStore

fun filterRetainedReadingFacts(
    facts: List<AiProfileReadingFactRecord>,
    favoriteLinks: Set<String>,
    now: Long = System.currentTimeMillis(),
    retentionMs: Long = ReadLinksDataStore.READ_LINK_RETENTION_MS,
): List<AiProfileReadingFactRecord> =
    facts.filter { fact ->
        fact.link in favoriteLinks || now - fact.lastReadAtMillis <= retentionMs
    }
