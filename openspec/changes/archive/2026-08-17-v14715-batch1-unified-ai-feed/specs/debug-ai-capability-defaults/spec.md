## ADDED Requirements

### Requirement: Debug upgrade writes all capabilities disabled once

当 Debug 构建从低于 1.4.7.15 升到 1.4.7.15 时，系统 MUST 把所有 AI 能力写入 `DISABLED`，覆盖已有 Debug 偏好。该写入 MUST 只发生一次。之后用户在 AI 能力管理中的更改 MUST 被保留。Release 构建 MUST NOT 执行此覆盖。

#### Scenario: First launch of 1.4.7.15 debug

- **WHEN** Debug 包 versionCode 首次达到 14715 且迁移尚未标记完成
- **THEN** 每一个 `AiCapability` MUST 被写成 `DISABLED`
- **AND** 能力禁用 MUST 走 `ForegroundCapabilityLifecycle`，MUST NOT 设 `userStopRequested`

#### Scenario: Later debug launches keep user choices

- **WHEN** 迁移标记已存在且用户随后打开了某项能力
- **THEN** 下次冷启动 MUST 仍为用户选择的值
- **AND** MUST NOT 再次刷成全部关闭

#### Scenario: Release is unchanged

- **WHEN** Release 构建升级到 1.4.7.15
- **THEN** 系统 MUST NOT 把能力默认或已有偏好改成 DISABLED
