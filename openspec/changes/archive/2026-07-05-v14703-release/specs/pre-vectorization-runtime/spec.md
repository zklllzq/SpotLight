## ADDED Requirements

### Requirement: 后台任务锁屏息屏真运行

预向量化、增强预向量化、不感兴趣整理三类后台任务 SHALL 在应用后台/锁屏息屏时真正执行推理（非假运行）。`PreVecRunModeGate` SHALL 在屏幕 OFF + 应用后台时切 `RUNNING_FULL`，启动 FGS + WakeLock。`PreVectorizationStallDiagnostics` 检测到 stall 时 SHALL 主动 `releaseAndReacquireWakeLock` 或重启主循环。不感兴趣整理（纯 CPU 合并）SHALL 剥离 `backgroundTasksPaused` 门控。NPU 争用判定 SHALL 单一来源 `PreVecWorkBlockers.isBlockedByMainLlmModelLoad()`（mem-034），CPU/OpenCL embedding 后端不受主 LLM 加载阻塞。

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

### Requirement: NPU 后端息屏已知限制

NPU 后端预向量化在息屏时 SHALL 受 `OnDeviceNpuBackgroundGate` 限制（仍 defer），记入已知限制（UI 提示 + 文档）。「真正执行」对 CPU/OpenCL 后端成立。

#### Scenario: NPU 后端息屏受限提示

- **WHEN** 用户使用 NPU 后端且锁屏息屏
- **THEN** 系统按 `OnDeviceNpuBackgroundGate` defer NPU 工作，UI/文档明确「NPU 后端息屏受限，CPU/OpenCL 后端可真运行」
