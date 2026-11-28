package com.xmankevin.lightspot.data.llm.prevec

/**
 * 预向量化全部超时/阈值常量（集中定义，原散布于 Scheduler / InferenceTaskState / [EmbeddingNpuGate]）。
 *
 * 相互约束（修改时必须保持）：
 * - [WATCHDOG_STALL_FULL_MS] 必须大于单 chunk encode 上限（后台 CPU 单 chunk 实测可达 10–30s）；
 * - [WATCHDOG_STALL_CONCESSION_MS] = FULL ×3：CONCESSION 档 1 线程 + nice19 单 chunk 耗时数倍变长，
 *   沿用 60s 会误杀批次造成「取消-重试」循环；
 * - [GATE_WAIT_TIMEOUT_MS] < [EMBEDDING_LOAD_TIMEOUT_MS]：
 *   gate 等待短于加载超时，避免加载窗口内 gate 先行放弃；
 * - [BACKGROUND_MUTEX_WAIT_MS] < [EMBEDDING_LOAD_TIMEOUT_MS]：互斥锁等待不应长于一次加载预算。
 */
object PreVecTimeouts {
    /** 后台 gate（端侧任务/队列暂停）单轮等待上限。 */
    const val GATE_WAIT_TIMEOUT_MS = 30_000L

    /** yield 等待上限，超时「硬闯」encode（防止排队任务快照残留导致永久 yield）。 */
    const val YIELD_MAX_WAIT_MS = 45_000L

    /** Embedding 加载超时；超时即判车道失败并报原因，不再静默循环。 */
    const val EMBEDDING_LOAD_TIMEOUT_MS = 120_000L

    /** 后台 gate 连续失败超过该轮数后强制放行，避免长期卡在「准备中/加载模型」。 */
    const val GATE_FORCE_PROCEED_ROUNDS = 45

    /** 看门狗（FULL 档）：无 encode 进展超过该时长则 cancel 活跃批。 */
    const val WATCHDOG_STALL_FULL_MS = 60_000L

    /** 看门狗（CONCESSION 档）：1 线程 + nice19 慢 chunk，阈值 ×3 防误杀。 */
    const val WATCHDOG_STALL_CONCESSION_MS = 180_000L

    /** 首个 native encode chunk 无任何写入进度的上限；超过后不再让 UI 停在 Running 0/N。 */
    const val NATIVE_FIRST_PROGRESS_TIMEOUT_MS = 60_000L

    /** 预向量化批间冷却（FULL 档）。 */
    const val COOLDOWN_FULL_MS = 2_000L

    /** 预向量化批间冷却（CONCESSION 档，给前台 UI 留喘息）。 */
    const val COOLDOWN_CONCESSION_MS = 5_000L

    /** 单批条数（FULL 档）。 */
    const val BATCH_LIMIT_FULL = 10

    /** 单批条数（CONCESSION 档）。 */
    const val BATCH_LIMIT_CONCESSION = 5

    /** 单批条数（CONCESSION 且 UI 转场保护窗内）。 */
    const val BATCH_LIMIT_CONCESSION_PROTECTED = 2

    /** Embedding 互斥锁（Kotlin tryLock 轮询）等待上限。 */
    const val BACKGROUND_MUTEX_WAIT_MS = 45_000L

    /** 预向量化路径等待 LLM 生成 idle 的上限（短等，拿不到即延后本轮）。 */
    const val GENERATION_IDLE_WAIT_MS = 15_000L

    /** 后台预向量化 gate 内有界等待（对齐调度闸门，防排队任务快照永久阻塞）。 */
    const val BACKGROUND_PREVEC_GATE_WAIT_MS = 5_000L

    /** 连续 N 轮无新处理后结束当前车道。 */
    const val NULL_ROUNDS_TO_EXIT = 3

    /**
     * 看门狗阈值。CONCESSION 的 180s 是为 1 线程 + nice19 留的。
     * Hexagon 主机档与 FULL 相同，沿用 60s，避免空等三分钟。
     */
    fun watchdogStallMs(mode: PreVecRunMode, embeddingOnHexagon: Boolean = false): Long = when {
        embeddingOnHexagon -> WATCHDOG_STALL_FULL_MS
        mode == PreVecRunMode.RUNNING_CONCESSION -> WATCHDOG_STALL_CONCESSION_MS
        else -> WATCHDOG_STALL_FULL_MS
    }

    /**
     * 批间基础冷却。Hexagon 不用 CONCESSION 那 5 秒「给界面喘息」，基础间隔与全速档相同；
     * 热控仍由调用方按前台倍数放大，不按后台 CPU 的 5 倍。
     */
    fun cooldownBaseMs(mode: PreVecRunMode, embeddingOnHexagon: Boolean): Long =
        if (mode == PreVecRunMode.RUNNING_FULL || embeddingOnHexagon) {
            COOLDOWN_FULL_MS
        } else {
            COOLDOWN_CONCESSION_MS
        }
}

internal fun resolvePreVecBatchLimit(
    mode: PreVecRunMode,
    @Suppress("UNUSED_PARAMETER") screenInteractive: Boolean,
    uiPerformanceProtected: Boolean,
): Int = when {
    mode == PreVecRunMode.RUNNING_FULL -> PreVecTimeouts.BATCH_LIMIT_FULL
    uiPerformanceProtected -> PreVecTimeouts.BATCH_LIMIT_CONCESSION_PROTECTED
    else -> PreVecTimeouts.BATCH_LIMIT_CONCESSION
}
