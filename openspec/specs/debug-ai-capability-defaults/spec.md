# debug-ai-capability-defaults

## Purpose

未写过偏好时，全部 AI 能力按产品默认 `DISABLED` 解析；用户改过的选择冷启动保留。Debug 与 Release 都走各能力的产品 `defaultChoice`，不覆盖已有偏好。

## Requirements

### Requirement: Debug unset choices resolve to disabled

Debug 构建在能力尚未写入偏好时，系统 MUST 把该能力解析为 `DISABLED`。该默认 MUST 走读路径与启动快照，MUST NOT 再依赖一次性升级迁移整表写盘。用户随后在 AI 能力管理中的更改 MUST 被保留。Release 构建 MUST 继续使用各能力的产品 `defaultChoice`。当前产品默认是 `DISABLED`。已写入的偏好 MUST NOT 被改写。

#### Scenario: Debug first launch with no stored choice

- **WHEN** Debug 包冷启动且某 `AiCapability` 尚未写入模型选择
- **THEN** 读路径与同步门禁 MUST 将该能力视为 `DISABLED`
- **AND** 首页自动推理 MUST NOT 因「快照未刷新」放行该能力

#### Scenario: Later debug launches keep user choices

- **WHEN** 用户随后打开了某项能力并已写入偏好
- **THEN** 下次冷启动 MUST 仍为用户选择的值
- **AND** MUST NOT 再次刷成全部关闭

#### Scenario: Release unset choices follow product default

- **WHEN** Release 构建冷启动且某项能力尚未写入模型选择
- **THEN** 该能力 MUST 解析为产品默认 `DISABLED`
- **AND** 已写入的偏好 MUST 保持用户选择
