## Purpose

Live Update（Android 16 promoted notification / OEM 流体云实时活动）的权限判定、开关状态来源、用户引导与通知文案/icon 装配契约，确保「用户看到的开关状态」与「系统真实能力」一致。

## ADDED Requirements

### Requirement: 通知权限与实时活动权限双轨判定

系统 SHALL 将「通知权限」（POST_NOTIFICATIONS）与「实时活动能力」（POST_PROMOTED_NOTIFICATIONS / OEM 流体云开关）作为两个独立状态分别判定与展示；实时活动状态 SHALL 以系统真实可提升能力（canPostPromotedNotifications 或 OEM 等价能力）为准，不得仅以运行时权限弹窗结果为准。

#### Scenario: 用户仅允许通知权限

- **WHEN** 用户在系统弹窗允许通知，但实时活动能力未被系统/OEM 授予
- **THEN** 权限页「通知」行显示已授权，「实时活动」行显示未授权，且提供引导入口

#### Scenario: 实时活动能力已可用

- **WHEN** 系统 canPostPromotedNotifications 为 true 或 OEM 流体云开关已开
- **THEN** 「实时活动」行显示已授权

### Requirement: 权限状态刷新时机

系统 SHALL 在权限弹窗回调与页面 ON_RESUME 两个时机都刷新通知与实时活动状态，不得依赖单一时机。

#### Scenario: 弹窗返回后立即刷新

- **WHEN** 用户在系统权限弹窗完成操作返回应用
- **THEN** 权限页状态在回调中立即重读，不等下一次 ON_RESUME

### Requirement: 实时活动引导跳转

实时活动未授权时，系统 SHALL 优先尝试直达 OEM 实时活动/流体云设置页；无法直达时 SHALL 回落为说明文案加系统通知设置跳转。

#### Scenario: OEM 直达可用

- **WHEN** 设备为支持流体云的 OEM 且直达 intent 可解析
- **THEN** 点击引导跳转至 OEM 实时活动设置页

#### Scenario: OEM 直达不可用

- **WHEN** 直达 intent 不可解析或非该 OEM 设备
- **THEN** 展示说明文案并跳转应用通知设置页

### Requirement: LiveUpdate 文案与 icon 装配契约

全部 AI 能力的 Live Update 卡片 SHALL 满足：标题固定为能力名；副标题只展示当前阶段、进度与推理 backend；标题与副标题 SHALL NOT 重复同一文案；icon SHALL 以主任务的实际推理 backend 为准（含最近加载兜底），仅纯 Embedding 任务才允许使用 Embedding backend 图标。

#### Scenario: 标题副标题不重复

- **WHEN** 任一 AI 能力（含预向量化）的 Live Update 展示
- **THEN** 标题为能力名，副标题为阶段+进度，两者不同词

#### Scenario: icon 跟随主任务 backend

- **WHEN** 主 LLM 任务走 NPU 而 Embedding 走 OpenCL
- **THEN** icon 对应 NPU；纯预向量化任务才允许 OpenCL 图标
