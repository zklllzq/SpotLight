package com.xmankevin.lightspot.data.llm.policy

/**
 * 上次 load 调优得到的 OP_ENCODER_NUMBER 是否可复用：>0 时传给 native 跳过本次 tuning；否则传 -1 让 native 重新调优。
 */
fun resolveCachedOpEncoderForLoad(cachedOpEncoder: Int?): Int =
    cachedOpEncoder?.takeIf { it > 0 } ?: -1
