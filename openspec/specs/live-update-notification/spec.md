# live-update-notification Specification

## Purpose
Live Update（Android 16 promoted notification / OEM 流体云实时活动）的权限判定、开关状态来源、用户引导与通知文案/icon 装配契约，确保「用户看到的开关状态」与「系统真实能力」一致。

## Requirements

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

### Requirement: 没有挂靠任务时不得显示推理进行中

前台通知和它被系统提升出的流体云 MUST NOT 在没有对应推理任务时显示「推理任务进行中」。服务刚启动、车道还没内容、或任务已经结束时，MUST NOT 用这句占位把通知留住。只有预向量化在跑、没有前台推理任务时，可以显示通知或流体云，但文案 MUST 写明是预向量化，MUST NOT 写成推理任务进行中。

#### Scenario: 没有任何任务

- **WHEN** 没有前台推理任务，也没有预向量化在跑
- **THEN** 不出现「推理任务进行中」的通知或流体云

#### Scenario: 只有预向量化

- **WHEN** 只有预向量化在跑
- **THEN** 若显示通知或流体云，文案写明是预向量化
- **AND** 文案不是「推理任务进行中」

### Requirement: 没有进行中的工作就不得留下预向量化或推理进行中通知

当没有可见的推理任务、并且预向量化也没有在进行时，系统 MUST NOT 显示预向量化的进行中通知，也 MUST NOT 显示「推理任务进行中」。只有预向量化仍在进行时，通知文案 MUST 写明是预向量化，不得写成推理任务进行中。

#### Scenario: 两边都停了就没有进行中通知

- **WHEN** 推理车道上没有可见任务
- **AND** 预向量化没有在进行
- **THEN** 通知栏 MUST NOT 留下预向量化进行中或「推理任务进行中」

#### Scenario: 只有预向量化时文案写预向量化

- **WHEN** 只有预向量化正在进行
- **THEN** 进行中通知 MUST 写明预向量化
- **AND** MUST NOT 使用「推理任务进行中」
