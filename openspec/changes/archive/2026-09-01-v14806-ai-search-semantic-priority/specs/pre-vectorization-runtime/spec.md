## MODIFIED Requirements

### Requirement: Foreground continue mode is low impact but not fake running

When foreground continue pre-vectorization is enabled, the system MUST avoid interfering with foreground AI tasks and interaction while still proving whether work is progressing or waiting. Pre-vectorization blocking evaluation MUST have a single source of truth (`PreVecWorkBlockers`); the scheduler MUST NOT apply independent pending-count or queue-depth deferral checks in parallel with the blocker evaluation. When the foreground continue switch is ON, pre-vectorization MUST pause when an on-device foreground task is actually running, **including** user-initiated AI search embedding. Pre-vectorization MUST NOT encode as a third concurrent job beside an on-device generation and an AI search embedding. Contention tier checks MUST still go only through `NativeInferenceContentionPolicy` (via PreVecWorkBlockers).

#### Scenario: AI search embedding pauses pre-vectorization

- **WHEN** 用户主动 AI 搜索正在跑向量且前台继续开关为开
- **THEN** 预计算 MUST 显示等待或让路
- **AND** MUST NOT 继续 encode

#### Scenario: Generation plus search still pauses pre-vectorization

- **WHEN** 端侧正在生成且 AI 搜索向量同时 running
- **THEN** 预计算 MUST 仍暂停
- **AND** MUST NOT 成为第三件同时 encode 的工作

### Requirement: Screen-off keep-alive must survive OEM freeze

息屏或退后台预计算 MUST 仍能武装保活并续跑。系统亮灭屏/解锁广播 MUST 以导出方式接收。1px 保活浮层 MUST 保留，且浮层在而 Activity 未 Resume 时 MUST NOT 判为用户可交互。FULL 档 MUST 只跟运行模式走，MUST NOT 因屏幕仍亮而降成让路档。Activity 进入 onStop MUST 立刻武装保活。息屏续锁 MUST 先拿新锁再放旧锁。ColorOS 自启动/关联启动深链失败 MUST NOT 回落成应用详情冒充那两页。

#### Scenario: Screen events are exported

- **WHEN** 应用动态注册亮灭屏或解锁广播
- **THEN** 注册 MUST 允许接收系统广播
- **AND** MUST NOT 用未导出接收器丢掉事件

#### Scenario: Keep-alive overlay is not torn down for encode

- **WHEN** 1px 保活浮层已挂上且 Activity 未回到前台
- **THEN** 预计算 MUST 继续按后台/息屏规则 encode
- **AND** MUST NOT 因进程生命周期回到 STARTED 而 stopEncode 或拆掉浮层
