package com.xmankevin.lightspot.data.llm.engine
/**
 * OpenCL 分块冷编译档位。
 *
 * [SERIAL]：导入 / Debug「OpenCL 分块冷编译」按钮，串行 1→512。
 * [GPU_RUNTIME]：与 JNI OpenCL `chunk_limits` `[1,64,128,256,512]` 对齐；generate 前只补这些档。
 */
object OpenClChunkWarmupSizes {
    val SERIAL: IntArray = intArrayOf(1, 2, 4, 8, 16, 32, 64, 128, 256, 512)

    val GPU_RUNTIME: IntArray = intArrayOf(1, 64, 128, 256, 512)
}
