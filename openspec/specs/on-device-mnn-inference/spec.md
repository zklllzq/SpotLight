# on-device-mnn-inference

## Purpose

On-device LLM and Embedding inference via MNN-LLM: version pin, backend tier selection without NPU or Main Lite, auto fallback OpenCL→CPU, and Embedding GPU strict semantics.

## Requirements

### Requirement: MNN version 3.6.0 build integration

The project MUST build and link MNN **3.6.0** for arm64-v8a via `scripts/setup-mnn-llm.sh`, including LightSpot llm encoder-cache patch re-application after checkout.

#### Scenario: Rebuild produces libMNN.so

- **WHEN** `bash scripts/setup-mnn-llm.sh --rebuild` completes successfully
- **THEN** `third_party/mnn/libs/arm64-v8a/libMNN.so` MUST exist and `./gradlew :app:assembleDebug` MUST succeed

#### Scenario: Patch failure blocks build

- **WHEN** auto-patch of llm encoder APIs fails
- **THEN** the setup script MUST exit non-zero and MUST NOT proceed with a silent stub native stack

### Requirement: Four-tier forced backend per AI capability

Each AI capability MUST support forced backend tiers with labels: **自动 / GPU（OpenCL）/ CPU**. NPU MUST NOT be a selectable or stored runtime tier after migration. GPU（Vulkan） MUST NOT be exposed in settings or routing. Legacy stored NPU values MUST migrate to CPU.

#### Scenario: Legacy five-tier migration

- **WHEN** a user upgrades from a build storing forced_level=2 (Vulkan), 3 (OpenCL), or 4 (CPU) under the old five-tier schema
- **THEN** Vulkan MUST map to GPU（OpenCL）(value 2), OpenCL MUST map to value 2, and CPU MUST map to value 3

#### Scenario: Forced OpenCL load

- **WHEN** user selects GPU（OpenCL）(value 2) for a capability and loads Main model
- **THEN** the router MUST set OpenCL for that load attempt and MUST NOT enable Vulkan
- **AND** the router MUST NOT attempt NPU

#### Scenario: Stored NPU demoted

- **WHEN** stored forced_level is the former NPU tier
- **THEN** the system MUST persist CPU and MUST NOT load NPU

### Requirement: Main auto fallback order

In **自动** (value 0) mode, Main model loading MUST attempt backends in order: **OpenCL → CPU**. The system MUST NOT attempt NPU.

#### Scenario: Auto mode without OpenCL

- **WHEN** auto mode loads Main model and OpenCL is unavailable
- **THEN** CPU MUST be used
- **AND** NPU MUST NOT be attempted

### Requirement: Main forced GPU failure fallback

When user explicitly selects GPU（OpenCL） for Main and that GPU load fails **without** native crash, the app MUST fall back to CPU and MUST surface a Toast.

#### Scenario: Forced OpenCL unavailable without crash

- **WHEN** GPU（OpenCL） is selected and OpenCL load fails gracefully (not SIGSEGV)
- **THEN** CPU fallback MUST occur and user MUST be notified

### Requirement: Embedding four-tier backend

Embedding settings MUST expose **自动 / GPU（OpenCL）/ CPU** only when OpenCL is supported; otherwise the embedding backend row MUST be hidden and mode MUST persist CPU. `EmbeddingBackendPolicy` MUST support OpenCL and CPU only (no Vulkan, no NPU). Imported `vulkan` or `npu` mode MUST normalize away (strip/migrate to CPU or OpenCL per import rules).

#### Scenario: Explicit Embedding GPU strict failure

- **WHEN** user selects GPU（OpenCL） for Embedding and that backend fails to load
- **THEN** the operation MUST fail fast with user-visible error and MUST NOT silently fall back to CPU

#### Scenario: Embedding auto order

- **WHEN** Embedding auto mode runs
- **THEN** backend attempts MUST follow OpenCL → CPU
- **AND** MUST NOT include NPU

### Requirement: Runtime version reporting

After upgrade, `MnnNative.getMnnCacheVersion()` MUST reflect MNN **3.6.0** for NPU garbage counter and cache invalidation logic.

#### Scenario: Post-upgrade cache version

- **WHEN** app runs on build 1.4.6.18 with rebuilt native libs
- **THEN** reported MNN cache version MUST differ from 3.5.0 baseline

### Requirement: Personal configuration exports pre-vectorization foreground switch

Personal configuration export/import MUST include the 「前台继续预向量化」 setting as `llm_settings.prevec_foreground_allowed`.

#### Scenario: Export includes prevec foreground flag

- **WHEN** the user exports personal configuration
- **THEN** `llm_settings` JSON MUST contain `prevec_foreground_allowed` reflecting the current DataStore value

### Requirement: Model residency aware retry without unload

When model residency is enabled and retry is not due to OOM, slot switch, or explicit force unload, the router MUST reset the LLM session via `resetLlmSession` and MUST NOT call `unloadModel` on retry paths.

#### Scenario: Residency ON after generate failure

- **WHEN** model residency is ON and an on-device generate fails for any AI capability
- **THEN** the retry path MUST skip `unloadModel` and MUST attempt session reset before retry
- **AND** inference stage MUST record `unload_skipped` when unload is skipped

#### Scenario: OOM or slot switch still unloads

- **WHEN** retry is triggered due to resource pressure (`ResourcePressureState.anyPressure`), **non-routine** weight path change (excluding Main↔Main Lite and LLM↔Embedding routine multi-task), or explicit `forceUnload`
- **THEN** `unloadModel` MUST still be invoked on the affected engine

#### Scenario: Routine Main Lite and Embedding multi-task

- **WHEN** the user runs consecutive on-device tasks that switch between Main and Embedding (e.g. summary then semantic search)
- **THEN** retry paths MUST NOT unload models solely due to that routine switch
- **AND** LLM and Embedding engines MAY remain loaded concurrently where the platform allows

### Requirement: Differentiated on-device failure messages

On-device failure messages MUST distinguish empty output, timeout, generation busy, and load failure across all AI capabilities.

#### Scenario: Empty generate output

- **WHEN** native generate returns empty string without load failure
- **THEN** the user-visible error MUST NOT solely state that the model is undeployed

#### Scenario: Generation busy

- **WHEN** `ensureEngineLoaded` aborts because generation is still active
- **THEN** the user MUST receive a busy/retry-later message distinct from load failure

### Requirement: GPU backend generate without prefix cache

When Main model runs on GPU (OpenCL), generate MUST NOT use prefix cache dual-generate paths that are incompatible with OpenCL KVMeta limitations.

#### Scenario: GPU auto fallback summary

- **WHEN** auto mode falls back to OpenCL for MULTI_SUMMARY chunked generate
- **THEN** prefix cache key MUST be ignored or disabled for that GPU session

### Requirement: GPU backend load without process crash

Forced or auto GPU (OpenCL) model load MUST NOT terminate the process with SIGSEGV during warmup or resize.

#### Scenario: Forced OpenCL cold load

- **WHEN** user selects GPU（OpenCL） and loads Main model
- **THEN** the app MUST NOT crash with native SIGSEGV during warmup and MUST complete load or fail gracefully with CPU fallback Toast

### Requirement: Embedding stack stability parity

Embedding on-device load, retry, and gate behavior MUST follow the same residency-aware retry policy as Main LLM for semantic search and background pre-vectorization.

#### Scenario: Embedding gate contention

- **WHEN** Embedding encode runs while Main model is loaded under residency
- **THEN** gate wait/retry MUST NOT silently return permanent failure without user-visible recovery path

### Requirement: MNN 3.6 runtime performance tuning

After stability fixes, the project MUST apply MNN 3.6 runtime tuning for decode/prefill latency and power on arm64-v8a without regressing stability requirements above.

#### Scenario: Post-fix inference observability

- **WHEN** on-device generate completes after 1.4.6.18 stability fixes
- **THEN** perf logging (tokens/s or stage timing) MUST remain available for manual comparison vs pre-fix builds

### Requirement: Attention mode 9 debug toggle removed

The debug attention mode 9 toggle SHALL be removed from on-device LLM settings UI and config exports on 1.4.6.19+.

**Reason**: Superseded by automatic `inferAttentionMode` per backend/model; experimental mode conflicts with NPU/GPU stability on MNN 3.6.

**Migration**: Config import MUST ignore `debug_attention_mode_9`; export MUST omit the key.

#### Scenario: Settings UI omits mode 9

- **WHEN** user opens on-device LLM settings on 1.4.6.19+
- **THEN** Q/K 8bit attention mode 9 toggle MUST NOT appear

### Requirement: NPU inference telemetry separates backend and scheduling costs

On-device LLM telemetry MUST separate backend generation metrics from application scheduling costs for NPU performance diagnosis.

#### Scenario: On-device generation completes
- **WHEN** an on-device LLM generation completes
- **THEN** telemetry MUST include backend, prompt length, generated token count, prefill time, decode time, sample time when available
- **AND** telemetry MUST expose relevant application costs such as load, warmup, wait-for-idle, reset, retry, fallback, and inter-task gap when they occur

#### Scenario: Backend fallback occurs
- **WHEN** generation falls back from NPU to OpenCL or CPU
- **THEN** telemetry MUST record the final backend and the fallback reason
- **AND** NPU speed metrics MUST NOT be attributed to the fallback backend

### Requirement: NPU performance baseline is explicit

NPU prefill/decode performance validation MUST use an explicit baseline matrix instead of an unspecified chip-platform expectation.

#### Scenario: Baseline run is recorded
- **WHEN** NPU performance is evaluated
- **THEN** the record MUST include device model, backend mode, model slot, prompt profile, generated token count, cold or warm load state, OP_ENCODER state, and thermal/resource pressure notes when available

#### Scenario: Baseline is missing
- **WHEN** no valid baseline record exists for the target device and model profile
- **THEN** the change MUST NOT claim that NPU speed reached the platform target
- **AND** it MAY only claim observability or application-level bottleneck reduction

### Requirement: Continuous on-device task stability is measured

Consecutive on-device LLM tasks MUST be evaluated with distribution metrics rather than a single run.

#### Scenario: Consecutive task benchmark
- **WHEN** multiple on-device tasks run sequentially under the same slot and backend
- **THEN** validation MUST record p50 and p95 or equivalent distribution for prefill tokens/s, decode tokens/s, and wall-clock task duration
- **AND** the first cold run MUST be identified separately from warm consecutive runs

#### Scenario: Stability regression detected
- **WHEN** consecutive task speed variance exceeds the accepted threshold defined by the test plan
- **THEN** the implementation MUST expose whether the variance is associated with scheduling cost, backend fallback, thermal/resource pressure, or native metrics

### Requirement: Optimization must not regress stability protections

NPU performance optimizations MUST NOT remove existing stability protections unless tests prove the replacement preserves quality and compatibility.

#### Scenario: Reset or gap strategy changes
- **WHEN** implementation changes session reset, wait-for-idle, inter-task gap, model residency, or OP_ENCODER tuning behavior
- **THEN** tests MUST cover structured output quality, empty output recovery, timeout handling, and fallback behavior

#### Scenario: Tuning is unavailable or disabled
- **WHEN** NPU OP_ENCODER tuning is disabled, unavailable, or unsafe for the current window
- **THEN** generation MUST still follow the existing safe fallback behavior
- **AND** telemetry MUST record that tuning was skipped

### Requirement: 端侧 LLM 驻留期切前后台不重刷

当 **CPU 驻留实际生效**（开关开且 skipIdleUnload 因 CPU）时，切前后台 SHALL 不因卡死逻辑误卸模型；`OnDeviceTaskQueue.onAppResumed` 的长时间无进度 reset SHALL 在此条件下跳过或延后。Feed 刷新跳过规则见「Resume feed refresh follows effective CPU residency」。idleUnloadScheduler SHALL NOT 在 ON_STOP 误用驻留跳过卸载（OpenCL 路径）。

#### Scenario: CPU residency resume does not false-stuck-reset

- **WHEN** CPU 驻留生效且用户切回前台、120s 内无推理进度
- **THEN** 系统 MUST NOT 触发 `resetEngineAfterStuck`

#### Scenario: OpenCL residency switch does not skip idle unload

- **WHEN** 开关开着但有效后端为 OpenCL
- **THEN** 任务结束后 MUST 仍调度空闲卸载

### Requirement: Residency telemetry alignment

`OnDeviceModelResidencyController` skip-unload 状态与 `preloadSummaryForResidency` 跳过原因 SHALL 经 `LightSpot/Power` 遥测输出。跳过原因 MUST 区分：队列忙、预向量化忙、安静窗、非 CPU 后端、OpenCL 禁预载、间隔抑制等。CPU-only 驻留语义下，OpenCL 路径不驻留 **不是** 违规「削弱」；视觉/动效降级仍禁止。

#### Scenario: Skip-unload event

- **WHEN** `shouldSkipSummaryIdleUnload` 状态变化
- **THEN** MUST 打出含 `residency=` 的 `Log.i`（Power tag）

#### Scenario: Preload skip reason

- **WHEN** 预载因非 CPU / OpenCL 禁预载 / 安静窗等原因跳过
- **THEN** MUST 打出 `preloadSkip=<reason>` 类日志

### Requirement: Preload idle-spin guard

The system SHALL only suppress preload scheduling that is both (a) without pending user tasks AND (b) outside the first-task warmup window. Preload that serves residency first-task latency SHALL NOT be suppressed.

#### Scenario: Redundant preload suppressed

- **WHEN** preload is scheduled with no pending tasks and outside first-task warmup and a recent preload already ran
- **THEN** the redundant scheduling is suppressed and a `Log.i` line `preloadSkip=redundant` is emitted

#### Scenario: First-task warmup preload preserved

- **WHEN** preload is within the first-task warmup window or there are pending user tasks
- **THEN** preload is NOT suppressed; residency first-task latency is not degraded

### Requirement: No residency unload for power

系统 MUST NOT 为省电而降低 OpenCL/CPU **单次推理**质量或功率档。OpenCL 在驻留关闭或未生效时的空闲卸载是 **预期行为**，不是本条禁止的「为省电卸驻留模型」。mem-076 驻留子句由本 change 产品决策覆盖为 CPU-only；Haze/形变/tint-only 禁区仍生效。

#### Scenario: Idle unload after OpenCL task

- **WHEN** OpenCL 摘要完成且驻留未对 CPU 生效
- **THEN** 系统 MUST 在空闲延迟后卸载模型

#### Scenario: No visual degrade for thermal

- **WHEN** 实现本驻留变更
- **THEN** MUST NOT 关闭 Haze、拆按压形变或按压期 tint-only

### Requirement: NPU runtime fully removed

系统 MUST NOT 打包或加载 LLM/embedding 的 NPU 运行环境（QNN/NeuroPilot so、NPU 推理后端）。CMake MUST NOT `copy_qnn_libs` / `copy_neuropilot_libs`。覆盖安装后设备上 MUST 无新随包 QNN/NeuroPilot 应用 so。CPU 与 OpenCL 路径 MUST 保持可运行且语义不变。设置页既有 NPU 文案与 vocab MAY 按产品 `keep-all` 留下，但 MUST NOT 再作为可选或可存储的运行时档位，MUST NOT 再启用 NPU 加载。

#### Scenario: APK has no NPU native libs

- **WHEN** 构建 1.4.8.04 debug/release APK
- **THEN** jniLibs MUST NOT 含 QNN/NeuroPilot 运行库
- **AND** 设置页 MAY 保留既有 NPU 文案/vocab（keep-all）
- **AND** MUST NOT 提供可选择的 NPU 加载档

#### Scenario: Upgrade leaves no NPU so on device

- **WHEN** 用户从含 NPU so 的旧包覆盖安装 1.4.8.04
- **THEN** 应用私有 native 目录 MUST 不再存在对应 QNN/NeuroPilot so

### Requirement: Main Lite slot removed

系统 MUST 只保留 Main 槽。MUST 删除已部署 `main_lite/` 目录与 Main Lite 部署/运行实现。AI 能力管理 MUST NOT 再展示端侧模型 Main/Main Lite 选项卡片；端侧默认使用 Main。历史 `MAIN_LITE` variant MUST 升级写盘为 MAIN。仅有 Lite、无 Main 时，端侧能力 MUST 不可用，并 MUST 提示用户导入 Main。Main 槽加载与调用语义 MUST 不变。

#### Scenario: Settings has only Main

- **WHEN** 用户打开端侧模型与 AI 能力管理
- **THEN** MUST NOT 出现 Main Lite 卡片或端侧模型双选项
- **AND** 端侧推理 MUST 只解析 Main 权重路径

#### Scenario: Lite-only device after upgrade

- **WHEN** 升级前仅部署 Main Lite 且无 Main
- **THEN** 系统 MUST 删除 Lite 目录
- **AND** 端侧能力 MUST 不可用并提示导入 Main

### Requirement: CPU-only hides backend rows

当设备 `openClSupported == false` 时，AI 能力管理中的端侧后端选项行与预向量化后端选项行 MUST 整行隐藏，并 MUST 将 ForcedBackendTier 与 EmbeddingBackendMode 写盘为 CPU。OpenCL 探测完成前这两行 MUST 隐藏；探测到支持 OpenCL 后再显示。Vulkan MUST NOT 暴露。

#### Scenario: No OpenCL hides rows and persists CPU

- **WHEN** `openClSupported` 为 false
- **THEN** 端侧后端与预向量化后端行 MUST 不可见
- **AND** 运行 MUST 只走 CPU

#### Scenario: Probe pending hides rows

- **WHEN** OpenCL 尚未探测完成
- **THEN** 上述两行 MUST 保持隐藏
- **AND** MUST NOT 先闪出 NPU/OpenCL 选项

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

### Requirement: No QNN ceremony log files

The app MUST NOT write `qnn_env.log` or `qnn_probe.log` on Debug or Release. `QnnEnv.prepare` MUST NOT run as an empty ceremony that records "runtime not packed". `qnn_probe` MUST NOT be invoked for load or health.

#### Scenario: Cold start writes no qnn env file

- **WHEN** the app starts and native libraries load
- **THEN** `filesDir/mnn_data/qnn_env.log` MUST NOT be created or appended

### Requirement: Upgrade deletes leftover qnn logs

On first run after upgrading to this version, the app MUST delete leftover `qnn_env.log` and `qnn_probe.log` from known private paths on both Debug and Release. Failure to delete MUST NOT crash startup.

#### Scenario: Old qnn env file removed

- **WHEN** a leftover `qnn_env.log` exists under `filesDir/mnn_data` after upgrade
- **THEN** that file MUST be deleted on first run of this version

### Requirement: NPU load glue removed before ship

Before release, the project MUST inventory Kotlin, JNI, CMake, Autotest, and runtime file-write paths that still attempt NPU load, health, or probe. After the inventory, those load/health/probe call sites MUST be removed so Main load order is OpenCL then CPU only. `ForcedBackendTier.NPU` coerce and config-import demotion to CPU MUST remain. Autotest forced levels MUST be only 0 auto / 1 OpenCL / 2 CPU and MUST NOT map to `ForcedBackendTier.NPU`. The prebuilt `libMNN.so` QNN compile flag MUST NOT be changed in this change. If CPU or OpenCL load behavior would regress, or the inventory is incomplete, the version MUST NOT ship.

#### Scenario: Autotest no longer selects NPU

- **WHEN** Autotest configures `--forced` levels 0, 1, or 2
- **THEN** the stored tier MUST be auto / OpenCL / CPU respectively
- **AND** MUST NOT be `ForcedBackendTier.NPU`
- **AND** MUST NOT map multiple legacy numbers onto the same backend

#### Scenario: APK CMake does not pack QNN or NeuroPilot

- **WHEN** the app native CMake configures the install package
- **THEN** it MUST NOT copy QNN or NeuroPilot runtime `.so` into the APK
- **AND** Gradle MUST NOT pass NPU SDK pack paths
- **AND** `scripts/setup-mnn-llm.sh` `MNN_QNN` compile flag MUST remain unchanged

#### Scenario: Router does not set QNN or MTK NPU flags

- **WHEN** Main or Embedding loads on CPU or OpenCL
- **THEN** the process MUST NOT call `setUseQnnNpu(true)` or `setUseMtkNpu(true)`

#### Scenario: Incomplete cleanup blocks ship

- **WHEN** NPU load or probe symbols remain reachable on the production load path
- **THEN** ship-gate verification MUST fail

### Requirement: Warmup session wipe zeros counters

After native warmup (`size=1`) and on `resetLlmSessionNative`, the process MUST wipe the LLM session while keeping weights and MUST zero `prompt_len` / `prefill_us` / `decode_us` / `sample_us`. A later user generate MUST start from a clean session. Empty JSON shells MUST NOT be treated as a terminal "retry is useless" condition.

#### Scenario: Warmup then first generate is clean

- **WHEN** OpenCL or CPU Main finishes warmup and then runs the first user generate
- **THEN** pre-init counters MUST show `prompt_len=0` and `prefill_us=0`
- **AND** the first generate MUST NOT inherit warmup history

### Requirement: Interactive AI search embedding load is not gated

用户主动发起的 AI 搜索在加载向量模型时，系统 MUST NOT 因冷启动或推理后安静窗、界面保护窗、或「前台已有端侧工作」（含本搜索自己）而拒绝加载。已加载则 MUST 直接成功。后台预热与预计算加载 MUST 仍遵守原安静窗与保护窗。

#### Scenario: User search during quiet window

- **WHEN** 用户点 AI 搜索且当时处于冷启动或推理后安静窗
- **THEN** 系统 MUST 仍尝试加载向量模型
- **AND** MUST NOT 仅因安静窗返回未加载

#### Scenario: Search does not block itself

- **WHEN** AI 搜索已把后台任务标为暂停或自己算作前台端侧工作
- **THEN** 本次搜索的向量加载 MUST NOT 因此失败

#### Scenario: Pre-vectorization still gated

- **WHEN** 预计算或驻留预热要加载向量模型且保护窗或安静窗生效
- **THEN** 系统 MUST 仍推迟或让路
- **AND** MUST NOT 套用主动搜索豁免

### Requirement: Structured parse failure forces unload on retry

When on-device structured generation fails because the model output has no JSON object, has JSON syntax errors, or has exhausted empty-shell recovery, the next retry for that slot MUST force unload according to `ResidencyRetryUnloadPolicy` even if residency skip-idle-unload is on. This MUST NOT change the existing empty-shell single cheap regenerate rule that keeps the model loaded for one regenerate.

#### Scenario: no_json_object retry unloads

- **WHEN** on-device structured parse fails with no JSON object or JSON syntax error
- **AND** the user or runner retries the same capability
- **THEN** retry preparation MUST force unload before reload
- **AND** MUST NOT rely on session reset alone under residency

### Requirement: Undeployed model slot copy points to MNN Zip import

When Main or Embedding is undeployed, the settings slot card MUST show the undeployed explanation that the user must import an MNN-architecture model Zip package, and the import action label MUST be the Zip import wording. Failure toasts for invalid packages MUST keep using existing validation messages.

#### Scenario: Undeployed slot wording

- **WHEN** the user opens the Main or Embedding slot card while undeployed
- **THEN** the secondary copy MUST tell the user to import an MNN-architecture model Zip package
- **AND** the import control label MUST name importing a model Zip package

### Requirement: 端侧校验按真实加载结果提示，成功时不附加未完成检测句

端侧设置里点 Embedding 或 Main 的「校验」MUST 按该槽位能否真正加载并推理来判定。后台让路 MUST NOT 把 Embedding 校验报成模型加载失败。可用内存不够改走 CPU 时，仍能推理的 Main MUST NOT 被报成加载失败。Main 校验通过但动态形状检测未完成时，成功提示 MUST NOT 再附加「动态形状检测未完成」。

#### Scenario: Embedding 后台让路不误报失败

- **WHEN** 用户在端侧设置点 Embedding 的「校验」，且后台正在让路
- **THEN** 校验 MUST NOT 仅因让路被报成模型加载失败

#### Scenario: Main 走 CPU 仍能推理不报失败

- **WHEN** 用户点 Main 的「校验」，可用内存不够因而走 CPU，但模型仍能推理
- **THEN** 校验 MUST NOT 把该模型报成加载失败

#### Scenario: 动态形状未完成时成功提示不加那一句

- **WHEN** Main 校验通过，但动态形状检测未完成
- **THEN** 成功提示 MUST NOT 附加「动态形状检测未完成」
