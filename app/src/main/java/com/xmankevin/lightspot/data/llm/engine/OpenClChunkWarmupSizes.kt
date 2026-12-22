package com.xmankevin.lightspot.data.llm.engine
/**
 * OpenCL 分块档位。冷编译和运行时 `chunk_limits` 用同一套。
 * 运行时若少掉 2、4、8、16、32，这些冷编译请求会被补到 64，不会按原长度执行。
 */
object OpenClChunkWarmupSizes {
    val SERIAL: IntArray = intArrayOf(1, 2, 4, 8, 16, 32, 64, 128, 256, 512)

    val GPU_RUNTIME: IntArray = SERIAL
}
