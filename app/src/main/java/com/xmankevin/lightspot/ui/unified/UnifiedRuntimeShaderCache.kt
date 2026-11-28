package com.xmankevin.lightspot.ui.unified

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi

/**
 * 同一段 AGSL 全进程只构造一次 [RuntimeShader]（构造即解析 + 编译，进页时每张卡 / 每个圆点各建一份会叠出明显耗时）。
 *
 * 共用前提（见 RuntimeShaderCacheGuardTest）：
 * - 只在主线程绘制回调里设参并立即绘制；Paint 每次绘制按当前 uniform 生成原生快照，录进显示列表的是各自参数；
 * - 每个使用点每次绘制前把该 AGSL 声明的全部 uniform 重新设置，不依赖上一次留下的值。
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal object UnifiedRuntimeShaderCache {
    private val bySource = HashMap<String, RuntimeShader>()

    fun get(source: String): RuntimeShader = bySource.getOrPut(source) { RuntimeShader(source) }
}
