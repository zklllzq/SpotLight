# pre-vectorization-runtime

## Purpose

Background pre-vectorization runtime: separate runnable intent from encode progress, foreground concession vs full keep-alive modes, stall recovery, and blocker observability.

## Requirements

### Requirement: Pre-vectorization runtime state separates intent from progress

Pre-vectorization MUST distinguish runnable intent from actual encode progress and blocked states.

#### Scenario: Runnable but blocked
- **WHEN** pre-vectorization mode permits work but encode cannot proceed due to a gate, mutex, native busy state, model load, foreground AI work, or UI protection
- **THEN** the user-visible/runtime state MUST identify the blocking category
- **AND** the state MUST NOT claim active encode progress

#### Scenario: Actual encode progress
- **WHEN** a pre-vectorization batch is actively encoding items
- **THEN** the runtime state MUST expose progress based on executed work
- **AND** heartbeat or last-progress timestamps MUST advance

### Requirement: Foreground continue mode is low impact but not fake running

When foreground continue pre-vectorization is enabled, the system MUST avoid interfering with foreground AI tasks and interaction while still proving whether work is progressing or waiting. Pre-vectorization blocking evaluation MUST have a single source of truth (`PreVecWorkBlockers`); the scheduler MUST NOT apply independent pending-count or queue-depth deferral checks in parallel with the blocker evaluation. When the foreground continue switch is ON, pre-vectorization MUST pause when an on-device foreground task is actually running, **including** user-initiated AI search embedding. Pre-vectorization MUST NOT encode as a third concurrent job beside an on-device generation and an AI search embedding. Contention tier checks MUST still go only through `NativeInferenceContentionPolicy` (via PreVecWorkBlockers). Pre-vectorization MUST NOT pause merely because an on-device task is queued while a cloud task is running, and MUST NOT pause merely because the on-device executor dequeued a task that has not yet acquired its lease.

#### Scenario: Foreground work blocks concession mode

- **WHEN** an on-device foreground task is running (holding the on-device lane lease) and foreground continue is enabled
- **THEN** pre-vectorization MUST show a waiting or yielding state
- **AND** it MUST NOT remain in a generic running state with no progress reason

#### Scenario: On-device running with cloud running pauses pre-vectorization

- **WHEN** an on-device foreground task is running and a cloud foreground task is also running
- **THEN** pre-vectorization MUST pause because the on-device task is running
- **AND** the cloud running state MUST NOT change the pause decision

#### Scenario: On-device running with cloud queued pauses pre-vectorization

- **WHEN** an on-device foreground task is running and a cloud foreground task is queued (not yet running)
- **THEN** pre-vectorization MUST pause because the on-device task is running
- **AND** the queued cloud task MUST NOT affect the pause decision

#### Scenario: Cloud running with on-device queued does not pause pre-vectorization

- **WHEN** a cloud foreground task is running and an on-device foreground task is queued but not running (no on-device lane lease held)
- **THEN** pre-vectorization MUST NOT pause due to the on-device task
- **AND** pre-vectorization MAY proceed in concession mode if no other blocker applies

#### Scenario: No blockers in concession mode

- **WHEN** foreground continue is enabled and there are no running on-device foreground tasks, no UI protection, no mutex, and no native blockers
- **THEN** pre-vectorization MUST attempt bounded encode progress
- **AND** a watchdog or progress marker MUST be able to verify the attempt

#### Scenario: AI search embedding pauses pre-vectorization

- **WHEN** 用户主动 AI 搜索正在跑向量且前台继续开关为开
- **THEN** 预计算 MUST 显示等待或让路
- **AND** MUST NOT 继续 encode

#### Scenario: Generation plus search still pauses pre-vectorization

- **WHEN** 端侧正在生成且 AI 搜索向量同时 running
- **THEN** 预计算 MUST 仍暂停
- **AND** MUST NOT 成为第三件同时 encode 的工作

### Requirement: Background and screen-off keep-alive is observable

When pre-vectorization enters full background or screen-off mode, the system MUST make keep-alive acquisition, failure, and recovery observable.

#### Scenario: Full mode starts with pending work
- **WHEN** pre-vectorization enters full mode with pending work
- **THEN** the system MUST attempt the required foreground-service or wake-lock keep-alive path as early as possible
- **AND** the runtime state MUST record whether keep-alive is active, unavailable, or restricted

#### Scenario: System restriction prevents progress
- **WHEN** system or OEM restriction prevents background progress
- **THEN** pre-vectorization MUST enter a restricted or recovering state
- **AND** it MUST schedule a deterministic retry or resume trigger

#### Scenario: Screen events are exported
- **WHEN** 应用动态注册亮灭屏或解锁广播
- **THEN** 注册 MUST 允许接收系统广播
- **AND** MUST NOT 用未导出接收器丢掉事件

#### Scenario: Keep-alive overlay is not torn down for encode
- **WHEN** 1px 保活浮层已挂上且 Activity 未回到前台
- **THEN** 预计算 MUST 继续按后台/息屏规则 encode
- **AND** MUST NOT 因进程生命周期回到 STARTED 而 stopEncode 或拆掉浮层

### Requirement: Pre-vectorization stall recovery is bounded

Pre-vectorization MUST avoid indefinite running states when no encode progress occurs.

#### Scenario: Gate wait exceeds threshold
- **WHEN** gate or yield waiting exceeds the configured threshold
- **THEN** the system MUST log the current gate reason
- **AND** it MUST either proceed under a bounded fallback policy or transition to a non-running blocked state

#### Scenario: Native work appears active without progress
- **WHEN** native encode or load is marked active but no progress is observed beyond the stall threshold
- **THEN** the system MUST record that native activity is the reason watchdog did not cancel
- **AND** recovery MUST be attempted when the native activity clears or the app resumes

### Requirement: Pre-vectorization watchdog clears encode lock on stall cancel

When the pre-vectorization watchdog cancels a stalled native encode batch, the system MUST clear pre-vectorization encode/load active flags and MUST restart the scheduler main loop so progress cannot remain stuck at zero indefinitely.

#### Scenario: Native first progress timeout

- **WHEN** `checkPreVectorizationWatchdogStall` fires due to native first progress timeout
- **THEN** the active batch job MUST be cancelled
- **AND** encode and embedding load active flags MUST be cleared via the same path as `cancelActiveBatch()`
- **AND** `ensureRunning` MUST be invoked to recover the main loop

#### Scenario: Encode progress stall timeout

- **WHEN** the watchdog fires due to no encode progress for the configured stall threshold
- **THEN** the same encode lock clear and main loop recovery MUST occur

### Requirement: Pre-vectorization blocking has a single source of truth

The pre-vectorization scheduler MUST delegate all blocking decisions to `PreVecWorkBlockers` and MUST NOT apply independent pending-count, queue-depth, or dequeue-signal deferral checks alongside the blocker evaluation. The on-device executor's `backgroundTasksPaused` signal MUST be set only after the on-device lane lease is acquired, so that `PreVecWorkBlockers` observes a task as running only when it is truly running.

NPU contention flags (`embeddingTouchesNpu`, NPU-only pause during main LLM load) MUST be removed or reduced to no-ops that never treat NPU as available. Blocking MUST NOT scatter equivalent NPU checks. CPU and OpenCL embedding paths MUST remain valid. When the main on-device LLM is **running**, pre-vectorization MUST NOT also be **running** (queued or paused prevec MAY exist). When the main LLM is only loading and no on-device generate is running, OpenCL/CPU prevec MUST follow the existing single-source blockers without inventing NPU wait.

#### Scenario: Scheduler does not duplicate blocker logic

- **WHEN** the pre-vectorization scheduler decides whether to defer a pre-vectorization batch
- **THEN** the scheduler MUST consult `PreVecWorkBlockers` as the sole blocking authority
- **AND** MUST NOT independently check `pendingCount > 0` or queue depth to defer

#### Scenario: Dequeued-but-waiting on-device task does not trigger pause

- **WHEN** an on-device task is dequeued but has not yet acquired the on-device lane lease
- **THEN** `PreVecWorkBlockers` MUST NOT observe the task as running
- **AND** pre-vectorization MUST NOT pause solely because the on-device executor dequeued the task

#### Scenario: Running on-device generate blocks running prevec

- **WHEN** an on-device LLM generate is running
- **THEN** pre-vectorization MUST NOT be in the running/encoding state
- **AND** pre-vectorization MAY remain queued or paused

### Requirement: 后台任务锁屏息屏真运行

预向量化、增强预向量化、不感兴趣整理三类后台任务 SHALL 在应用后台/锁屏息屏时真正执行推理（非假运行）。`PreVecRunModeGate` SHALL 在屏幕 OFF + 应用后台时切 `RUNNING_FULL`，启动 FGS + WakeLock。`PreVectorizationStallDiagnostics` 检测到 stall 时 SHALL 主动 `releaseAndReacquireWakeLock` 或重启主循环。不感兴趣整理（纯 CPU 合并）SHALL 剥离 `backgroundTasksPaused` 门控。NPU 争用判定 SHALL 不再把 NPU 当作可用后端；CPU/OpenCL embedding 后端不受主 LLM 加载阻塞（除非端侧 generate 已在运行）。

#### Scenario: 锁屏息屏预向量化真运行

- **WHEN** 用户锁屏息屏且应用在后台，预向量化有 pending
- **THEN** 系统切 `RUNNING_FULL` + FGS + WakeLock，encode 进度推进，pending 下降（logcat 见 `worker_executing_task` + encode 进度）

#### Scenario: 不感兴趣整理不受 pause 门控

- **WHEN** 用户在前台且 `backgroundTasksPaused=true`，不感兴趣整理有 pending 且向量齐
- **THEN** 纯 CPU 合并分支继续执行，不被 `backgroundTasksPaused` 阻塞

### Requirement: 电池白名单申请 UI

系统 SHALL 检测应用是否在电池白名单内，未授权时提示用户跳转系统设置授权，提升息屏真运行覆盖率。

#### Scenario: 未授权提示电池白名单

- **WHEN** 用户启用后台任务且应用未在电池白名单
- **THEN** 系统提示用户跳转系统电池设置授权

### Requirement: UI performance protection window for overlay and scroll fling

`UiPerformanceCoordinator.uiPerformanceProtected` SHALL be set to `true` during UnifiedDialog/UnifiedPanel open transitions, UnifiedMenu show, and horizontal chip scroll fling. The protection window SHALL be bounded: overlay visible + fling active + 280ms tail after dismiss/fling-end. PreVec SHALL yield (shrink batch size and increase encode gap) during the window but the main on-device LLM inference SHALL NOT be paused. After the window closes, PreVec SHALL resume full batch within one scheduler tick.

#### Scenario: Dialog open sets protection window

- **WHEN** a UnifiedDialog open transition begins
- **THEN** `uiPerformanceProtected` SHALL be set to true
- **AND** PreVec SHALL shrink batch/increase gap
- **AND** main LLM inference SHALL continue

#### Scenario: Protection window closes after dialog dismiss

- **WHEN** a UnifiedDialog dismiss transition completes plus 280ms tail elapses
- **THEN** `uiPerformanceProtected` SHALL be set to false
- **AND** PreVec SHALL resume full batch

#### Scenario: Horizontal fling sets protection window

- **WHEN** a horizontal chip row fling is active
- **THEN** `uiPerformanceProtected` SHALL be true
- **AND** SHALL end fling-end + 280ms

#### Scenario: On-device inference not paused by protection window

- **WHEN** a protection window is active and on-device LLM inference is running
- **THEN** the main LLM inference SHALL NOT be paused or preempted
- **AND** only PreVec batch/gap SHALL yield

### Requirement: PreVec mode telemetry

`PreVecRunModeGate` mode transitions (`PAUSED_INTERACTIVE` / `RUNNING_CONCESSION` / `RUNNING_FULL`) SHALL be emitted via `LightSpot/Power` telemetry. The foreground default (`PAUSED_INTERACTIVE` when `prevec_foreground_allowed` is off) SHALL NOT be changed by this change.

#### Scenario: Mode transition event

- **WHEN** `PreVecRunModeGate` transitions between modes
- **THEN** a `Log.i` line `prevecMode=<mode>` is emitted with the transition reason

#### Scenario: Foreground default unchanged

- **WHEN** app is foreground interactive and `prevec_foreground_allowed` is off (default)
- **THEN** PreVec stays `PAUSED_INTERACTIVE`; this change does not flip the default

### Requirement: No contention policy change

**本 change 明确修改**争用策略：自 v14710 遥测 change「不得改 Policy」的约束对本版本 **不再适用**。实现 MUST 按「Contention policy CPU and OpenCL tiers」正修 stub（含 `shouldWaitForGenerationIdleBeforeEmbedding` 与 `shouldPreVectorizationYieldToOnDeviceWork`），并保留 mem-034「单一来源」——禁止在 Gate/Scheduler 再写一套等价判定。

#### Scenario: Policy functions are corrected not left stubbed

- **WHEN** 本 change 合入
- **THEN** `shouldWaitForGenerationIdleBeforeEmbedding` MUST NOT 简化为仅 `MnnNative.ensureLoaded()`
- **AND** `shouldPreVectorizationYieldToOnDeviceWork` MUST NOT 恒为 `true` 而不看档位

### Requirement: Pre-vectorization Hexagon tier

旧 QNN / NeuroPilot 不得作为预向量化后端。探测通过时向量化后端可以是 Hexagon，否则仍是 OpenCL 或 CPU。前台端侧任务在排队或运行时，预向量化让路只走 `PreVecWorkBlockers`，不得另写一套「看见 NPU 就停」的判断。`embeddingTouchesNpu` 不得作让路条件。端侧同时仅一个 running 的约束不变。

#### Scenario: Settings show Hexagon only after probe

- **WHEN** 用户打开向量化后端设置
- **THEN** 只有 Hexagon 探测通过才出现 NPU（Hexagon）
- **AND** MUST NOT 出现 QNN / NeuroPilot

#### Scenario: Prevec yield uses blockers

- **WHEN** 预向量化判断是否让路于排队或运行中的前台端侧任务
- **THEN** MUST 调用 `PreVecWorkBlockers`，MUST NOT 用已拆除的 NPU 触摸判定作为让路条件

### Requirement: Contention policy includes Hexagon

`NativeInferenceContentionPolicy` MUST 按 CPU / GPU(OpenCL) / Hexagon / NONE 判定 Embedding 与主 LLM 争用档位。仅当二者档位相同且主 LLM 已加载时，Embedding 进入 JNI 前 MUST `waitForGenerationIdle`；异档 MUST NOT 等待。排队或运行中的前台端侧任务让路 MUST 只经 `PreVecWorkBlockers`。两边都是 Hexagon 时，一块 DSP 不能同时放下两套权重：前台让路已经放开、生成也已空闲后，向量化进入 JNI 前 MUST 先卸掉仍驻留的主模型；主模型要加载 Hexagon 前 MUST 先卸掉仍驻留的 Hexagon 向量化模型。这次卸载不是第二条前台让路。`embeddingTouchesNpu` 不得作让路条件。不得再出现 QNN 与 OpenCL 的异档产品路径。

#### Scenario: Same-tier CPU waits for idle

- **WHEN** Embedding 与主 LLM 均为 CPU 且主 LLM 已加载
- **THEN** Embedding JNI 前 MUST 等待 generation idle（有界超时按既有 PreVec 超时）

#### Scenario: Cross-tier OpenCL embed and CPU LLM does not wait

- **WHEN** Embedding 为 OpenCL 且主 LLM 为 CPU（或相反）
- **THEN** Embedding 路径 MUST NOT 因主 LLM 已加载而 `waitForGenerationIdle`

### Requirement: Pre-vectorization stall watchdog uses AlarmManager OnAlarmListener

Pre-vectorization stall recovery MUST schedule a bounded retry using `AlarmManager` with `OnAlarmListener` when progress stalls beyond the configured threshold. The alarm callback MUST only trigger the existing scheduler recovery path and MUST NOT bypass `PreVecWorkBlockers` or `NativeInferenceContentionPolicy`.

#### Scenario: Stall schedules alarm

- **WHEN** pre-vectorization remains in a stalled state beyond the configured watchdog threshold
- **THEN** the system MUST schedule an alarm via `PreVecAlarmWatchdog`
- **AND** the runtime state MUST record that an alarm-based retry is pending

#### Scenario: Alarm fires bounded recovery

- **WHEN** the alarm listener fires and blockers permit work
- **THEN** `PreVecScheduler` MUST attempt a bounded recovery action
- **AND** MUST NOT start unbounded concurrent encode batches

#### Scenario: Exact alarm unavailable degrades safely

- **WHEN** exact alarm permission or scheduling is unavailable on the device
- **THEN** the watchdog MUST fall back to the existing coroutine-based delay path
- **AND** MUST log the degradation reason

### Requirement: 预向量化 LiveUpdate 文案去重

预向量化（含增强预向量化）的 LiveUpdate 卡片标题与副标题 SHALL NOT 重复显示「预向量化」；标题固定为能力名，副标题只展示阶段与进度；全部 AI 能力的 LiveUpdate 文案 SHALL 逐项核查满足同一契约。

#### Scenario: 预向量化卡片标题副标题不同

- **WHEN** 预向量化运行中查看 LiveUpdate
- **THEN** 标题为能力名，副标题为当前阶段/进度，两者不重复

### Requirement: 调试自动化不是合法暂停理由

预计算是否暂停 MUST 仍只由本规格既有门控与单一阻挡来源决定。MUST NOT 再提供「自动化测试进行中」专用暂停旗标或等价钩子。调试命令切前后台 MUST NOT 只改该旗标来假装预计算该停。

#### Scenario: 没有自动化专用停预计算

- **WHEN** 调试命令正在执行导航或观察且没有真正的前台端侧任务在跑
- **THEN** 预计算 MUST NOT 仅因「命令通道忙碌」而进入自动化专用暂停
- **AND** 既有前台让路与性能保护窗规则 MUST 保持不变

### Requirement: The keep-alive overlay leaves only when nothing is waiting

When the app is in the background, the small keep-alive overlay MUST stay while pre-vectorization still has remaining work, and MUST stay while the feed cache is not ready and pre-vectorization has not started. The overlay MUST be removed when there is no inference work, no remaining pre-vectorization work, and the system is not waiting on an unready feed cache. It MUST also be removed when pre-vectorization will not run because semantic search is disabled or the embedding model is not deployed. Removing the overlay MUST NOT be used as a substitute for keep-alive while work or that wait remains. Going to the background MUST still arm keep-alive.

#### Scenario: Pre-vectorization will not run

- **WHEN** the app is in the background and semantic search is disabled or the embedding model is not deployed
- **THEN** the keep-alive overlay is not showing

#### Scenario: Truly idle background

- **WHEN** the app is in the background, no inference task needs to run, pre-vectorization has nothing left, and the feed cache is already ready
- **THEN** the keep-alive overlay is not showing

#### Scenario: Waiting for cache

- **WHEN** the app is in the background and the feed cache is not ready so pre-vectorization has not started
- **THEN** the keep-alive overlay stays

#### Scenario: Work remains

- **WHEN** pre-vectorization still has remaining items while the app is in the background
- **THEN** the keep-alive overlay stays

### Requirement: 预向量化完成后移除进行中通知

后台预向量化工作已经完成、并且没有仍在进行的预向量化时，其进行中通知 MUST 被移除。完成状态不得因为应用仍处于某种保活或全量运行外观而把该通知留在通知栏。

#### Scenario: 做完后通知消失

- **WHEN** 预向量化从进行中变为已完成
- **AND** 没有其它预向量化仍在进行
- **THEN** 预向量化的进行中通知 MUST 消失

### Requirement: 收藏或翻译之后的增强预向量化不得轻易失败要人手重试

端侧或云端的 AI 收藏、AI 收藏加主题分类、AI 翻译完成后，随后的后台增强预向量化 MUST 能在争用解除后继续跑完。MUST NOT 把尚未用本轮日志证实的推断写成已确认根因。云端路径 MUST 先查清失败形态；若与端侧不同，MUST 按云端自己的形态修。只有预向量化在跑时，进行中文案 MUST 写预向量化。争用判定 MUST 仍只走既有争用策略和让路门。MUST NOT 靠缩短收藏或标签正文来换成功率。

#### Scenario: 端侧收藏后预向量化可自动跑完

- **WHEN** 端侧 AI 收藏完成，随后启动后台增强预向量化
- **THEN** 预向量化 MUST 在争用解除后继续
- **AND** MUST NOT 在无人重试时停在失败

#### Scenario: 云端路径先分清形态再修

- **WHEN** 云端 AI 收藏或翻译完成后预向量化失败
- **THEN** 修复 MUST 按已查清的云端失败形态
- **AND** MUST NOT 在形态不同时硬套端侧修法

#### Scenario: 只有预向量化时文案正确

- **WHEN** 当前只有预向量化在跑
- **THEN** 进行中文案 MUST 写预向量化
