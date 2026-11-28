package com.xmankevin.lightspot.data.llm.engine

import android.content.Context
import com.xmankevin.lightspot.data.llm.InferenceProgressReporter
import com.xmankevin.lightspot.data.llm.OnDeviceLlmEngine
import com.xmankevin.lightspot.data.llm.OnDeviceLlmManager
import com.xmankevin.lightspot.data.prefs.OnDeviceLlmDataStore
import kotlinx.coroutines.CoroutineScope
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/**
 * `*Runner` 访问端侧引擎运行时的唯一入口（经 `AiRunnerGraph.require().engineAccess`）。
 * 字段与 [com.xmankevin.lightspot.data.llm.LlmTaskRouter] 持有的实例**同一引用**（计数器 / 状态位共享），
 * 目的只是让 Runner 不再直读 Router 的 internal 字段；禁止在此追加能力流水线。
 */
class LlmEngineAccess(
    val context: Context,
    val dataStore: OnDeviceLlmDataStore,
    val engine: OnDeviceLlmEngine,
    val manager: OnDeviceLlmManager,
    val progressReporter: InferenceProgressReporter?,
    /** 云端任务 worker 作用域；fire-and-forget 写库用。 */
    val cloudTaskScope: CoroutineScope?,
    /** 端侧摘要 Map-Reduce JNI 占用计数（Router 同一实例）。 */
    val activeAiSummaryTaskCount: AtomicInteger,
    /** 上次 SUMMARY 槽加载是否为 Main Lite 物理路径。 */
    val lastLoadedSummaryUsedMainLite: AtomicBoolean,
    /** 当前已加载引擎的 mmap/tmp_path（含 backend 子目录）；卸载后为 null。 */
    val lastLoadedMmapDir: AtomicReference<String?>,
)
