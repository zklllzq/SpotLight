package com.xmankevin.lightspot.data.insight.profile

fun filterRetainedReadingFacts(
    facts: List<AiProfileReadingFactRecord>,
    favoriteLinks: Set<String>,
    now: Long = System.currentTimeMillis(),
    retentionMs: Long = READING_FACT_INSIGHT_RETENTION_MS,
): List<AiProfileReadingFactRecord> =
    facts.filter { fact ->
        fact.link in favoriteLinks || now - fact.lastReadAtMillis <= retentionMs
    }
