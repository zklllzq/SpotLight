package com.xmankevin.lightspot.cli

import com.xmankevin.lightspot.data.prefs.ForcedBackendTier

/**
 * 命令行档位：0 自动、1 OpenCL、2 CPU、3 Hexagon（仅支持的机型菜单里有）。
 * 映射到 [ForcedBackendTier]。其它数字拒绝，不得当成自动。
 */
object CliForcedTier {
    fun parse(level: Int): Int? = when (level) {
        0 -> ForcedBackendTier.AUTO
        1 -> ForcedBackendTier.GPU_OPENCL
        2 -> ForcedBackendTier.CPU
        3 -> ForcedBackendTier.HEXAGON
        else -> null
    }
}
