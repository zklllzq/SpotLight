## ADDED Requirements

### Requirement: 端侧 LLM 驻留期切前后台不重刷

端侧 LLM 驻留开启（`modelResidencyEnabled`）时，应用切后台再切前台 SHALL 不重刷界面、不重载模型。`OnDeviceTaskQueue.onAppResumed` 的 120s 无进度取消 + `resetEngineAfterStuck` 逻辑 SHALL 在驻留开启 + 切前台时延后或跳过（驻留期模型已加载不应 reset）。`HomeViewModel.autoRefreshOnResume` 30min 增量刷新 SHALL 在驻留开启时延长间隔或跳过。`idleUnloadScheduler` SHALL 在 ON_STOP 不误触发驻留跳过卸载。

#### Scenario: 驻留期切前台不重刷

- **WHEN** 用户在端侧 LLM 驻留开启时切后台再切前台
- **THEN** 界面不重刷重载，模型不卸载不重载，feed 不强制增量刷新

#### Scenario: 驻留期切前台不误判卡死

- **WHEN** 用户在驻留开启时切前台，且 120s 内无推理进度
- **THEN** 系统不触发 `resetEngineAfterStuck`（驻留期模型已加载，120s 无进度属正常空闲）
