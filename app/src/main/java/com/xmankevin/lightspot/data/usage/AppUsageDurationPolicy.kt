package com.xmankevin.lightspot.data.usage

fun shouldCountUsage(
    foreground: Boolean,
    podcastAudible: Boolean,
    inferenceRunning: Boolean,
    preVecRunning: Boolean,
): Boolean = foreground || podcastAudible || inferenceRunning || preVecRunning
