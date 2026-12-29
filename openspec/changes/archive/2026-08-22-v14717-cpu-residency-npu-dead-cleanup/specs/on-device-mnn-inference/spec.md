## ADDED Requirements

### Requirement: Model residency is CPU-only

「后台预加载并常驻」SHALL 仅在 Main（及对齐的 Embedding）**有效后端为 CPU** 时预载并跳过空闲卸载。强制 OpenCL，或自动档在设备支持 OpenCL 时将落到 OpenCL 的路径，MUST NOT 预载，MUST NOT 因驻留跳过空闲卸载。预载若执行 MUST 以强制 CPU 加载 Main（不得 OpenCL/NPU fallback）。开关默认 MUST 为关闭；从旧版升级时 MUST 将已存 `true` 迁移写盘为 `false`。

#### Scenario: OpenCL capability blocks preload and skip-unload

- **WHEN** 用户开启驻留且多文摘要强制 OpenCL（或 AUTO 且 OpenCL 可用）
- **THEN** 系统 MUST NOT 调用驻留预载加载 OpenCL 或 CPU Main
- **AND** 摘要任务结束后 idleUnloadScheduler MUST 在延迟后卸载（不得因驻留跳过）

#### Scenario: CPU residency preloads CPU only

- **WHEN** 用户开启驻留、无资源压力，且有效档为强制 CPU（或 AUTO 且 OpenCL 不可用）
- **THEN** 预载 MUST 以 CPU 加载 Main
- **AND** 成功后空闲卸载 MUST 可被跳过直至压力或开关关闭

#### Scenario: Upgrade migrates residency flag off

- **WHEN** 用户从存有 `model_residency_enabled=true` 的版本升级到本版本
- **THEN** 系统 MUST 持久化为 `false`

### Requirement: Settings copy describes CPU-only residency

设置页驻留开关文案 MUST 说明仅 CPU 后端预载/常驻，OpenCL 不受此项常驻。

#### Scenario: User reads residency subtitle

- **WHEN** 用户打开端侧模型设置中的驻留开关
- **THEN** 说明文案 MUST 含 CPU 限定语义，MUST NOT 暗示 OpenCL 常驻

### Requirement: Resume feed refresh follows effective CPU residency

`HomeViewModel.autoRefreshOnResume`（及同类）跳过/延长 Feed 刷新 MUST 仅当驻留开关开启 **且** CPU 驻留实际生效（`shouldSkipSummaryIdleUnload` 为真因 CPU）时成立。仅开关为 true 但 OpenCL 路径不驻留时 MUST NOT 因此跳过刷新。

#### Scenario: OpenCL with switch on still refreshes feed

- **WHEN** 驻留开关为 true 但当前不会因 CPU 跳过空闲卸载
- **THEN** 回前台 Feed 增量刷新 MUST NOT 仅因开关为 true 被跳过

### Requirement: NPU dead paths removed from residency and load

`loadModelAutoFallback` MUST NOT 尝试 NPU。`ensureEmbeddingLoadedNpuOnly` 及等价恒失败 NPU-only 入口 MUST 删除。后台安静窗 MUST 保留冷启动约 20s 与推理后约 45s，但 MUST NOT 以「NPU」命名误导。JNI/Kotlin MUST 移除可删的 NPU 加载符号与分支；若 deep-delete 导致链接失败或无法安全删除，实现 MUST STOP 并 Ask，MUST NOT 静默降级为仅拒绝。

#### Scenario: Auto fallback never probes NPU

- **WHEN** AUTO 加载 Main
- **THEN** 尝试顺序 MUST 为 OpenCL→CPU（若 OpenCL 不可用则 CPU）
- **AND** MUST NOT 调用 QNN/NeuroPilot 加载路径

#### Scenario: mmap npu cleanup on upgrade

- **WHEN** 升级到本版本
- **THEN** 系统 MUST 清理 SUMMARY mmap 下 `npu` 后端桶中可安全删除的产物，且 MUST NOT 删除 `opencl`/`cpu` 桶中 OpenCL 分块缓存或 CPU `.static`

## MODIFIED Requirements

### Requirement: Residency telemetry alignment

`OnDeviceModelResidencyController` skip-unload 状态与 `preloadSummaryForResidency` 跳过原因 SHALL 经 `LightSpot/Power` 遥测输出。跳过原因 MUST 区分：队列忙、预向量化忙、安静窗、非 CPU 后端、OpenCL 禁预载、间隔抑制等。CPU-only 驻留语义下，OpenCL 路径不驻留 **不是** 违规「削弱」；视觉/动效降级仍禁止。

#### Scenario: Skip-unload event

- **WHEN** `shouldSkipSummaryIdleUnload` 状态变化
- **THEN** MUST 打出含 `residency=` 的 `Log.i`（Power tag）

#### Scenario: Preload skip reason

- **WHEN** 预载因非 CPU / OpenCL 禁预载 / 安静窗等原因跳过
- **THEN** MUST 打出 `preloadSkip=<reason>` 类日志

### Requirement: 端侧 LLM 驻留期切前后台不重刷

当 **CPU 驻留实际生效**（开关开且 skipIdleUnload 因 CPU）时，切前后台 SHALL 不因卡死逻辑误卸模型；`OnDeviceTaskQueue.onAppResumed` 的长时间无进度 reset SHALL 在此条件下跳过或延后。Feed 刷新跳过规则见「Resume feed refresh follows effective CPU residency」。idleUnloadScheduler SHALL NOT 在 ON_STOP 误用驻留跳过卸载（OpenCL 路径）。

#### Scenario: CPU residency resume does not false-stuck-reset

- **WHEN** CPU 驻留生效且用户切回前台、120s 内无推理进度
- **THEN** 系统 MUST NOT 触发 `resetEngineAfterStuck`

#### Scenario: OpenCL residency switch does not skip idle unload

- **WHEN** 开关开着但有效后端为 OpenCL
- **THEN** 任务结束后 MUST 仍调度空闲卸载

### Requirement: No residency unload for power

系统 MUST NOT 为省电而降低 OpenCL/CPU **单次推理**质量或功率档。OpenCL 在驻留关闭或未生效时的空闲卸载是 **预期行为**，不是本条禁止的「为省电卸驻留模型」。mem-076 驻留子句由本 change 产品决策覆盖为 CPU-only；Haze/形变/tint-only 禁区仍生效。

#### Scenario: Idle unload after OpenCL task

- **WHEN** OpenCL 摘要完成且驻留未对 CPU 生效
- **THEN** 系统 MUST 在空闲延迟后卸载模型

#### Scenario: No visual degrade for thermal

- **WHEN** 实现本驻留变更
- **THEN** MUST NOT 关闭 Haze、拆按压形变或按压期 tint-only

## REMOVED Requirements

### Requirement: Debug NPU OP_ENCODER toggle retained

**Reason**: NPU 运行时与调优路径已拆除；保留 Debug 开关造成死配置。  
**Migration**: 删除 DataStore 键与 UI/VM 字段；升级忽略旧值。

### Requirement: Release advanced NPU OP_ENCODER first-load tuning

**Reason**: 无 NPU 加载。  
**Migration**: 删除相关门控与设置项。
