## ADDED Requirements

### Requirement: Clear news cache setting row

设置「清理数据 → 资讯数据清理」组 MUST 在既有卡片组内新增「清理资讯缓存」项，表现与组内其它项一致（UnifiedCard + 说明 + 胶囊「清理」）。

#### Scenario: Row sits in existing group

- **WHEN** 用户打开清理数据页
- **THEN** 「资讯数据清理」组 MUST 出现清理资讯缓存项
- **AND** 该项 MUST 使用与组内其它项相同的卡片分组与按钮样式

### Requirement: Locked cleanup scope

确认后系统 MUST 删除：资讯列表与正文缓存、收藏、已读、不感兴趣、Coil 图片磁盘缓存、预向量化向量库、AI 速览。系统 MUST NOT 删除 RSS 订阅源。确认文案 MUST 短，且 MUST 写明不可恢复。

#### Scenario: User marks and caches are removed

- **WHEN** 用户确认清理资讯缓存
- **THEN** 列表、正文、收藏、已读、不感兴趣、速览、向量库 MUST 被清空

#### Scenario: RSS subscriptions remain

- **WHEN** 清理资讯缓存完成
- **THEN** RSS 订阅源配置 MUST 仍在

#### Scenario: Confirm copy is short and irreversible

- **WHEN** 显示确认弹窗
- **THEN** 文案 MUST 明确不可恢复并点到收藏/已读
- **AND** 文案 MUST 保持简短（不得长文罗列全部路径）

### Requirement: Cancel in-flight work before clearing

清理 MUST 先取消在途收藏、前台推理与预向量化，再删数据。

#### Scenario: In-flight jobs are cancelled first

- **WHEN** 存在进行中或排队的收藏/推理/预向量化且用户确认清理
- **THEN** 系统 MUST 先取消这些任务
- **AND** 然后才删除存储

### Requirement: Countdown dialog then restart

确认后系统 MUST 显示 UnifiedDialog：3 秒倒计时与进度，不可点击关闭，到时重启应用。MUST NOT 用 toast 代替该弹窗。

#### Scenario: Dialog cannot be dismissed

- **WHEN** 倒计时弹窗可见
- **THEN** 用户 MUST NOT 能通过点击外侧或返回关掉弹窗
- **AND** 满 3 秒后进程 MUST 重启到主界面

### Requirement: First refresh after restart skips one-minute cooldown

重启后用户第一次点资讯刷新 MUST 不受 1 分钟内不可重复刷新限制，且可见列表 MUST 在该次刷新成功后更新，MUST NOT 再要第二次冷启动才看见新数据。

#### Scenario: Cooldown is skipped once

- **WHEN** 清理重启后用户首次点刷新
- **THEN** 系统 MUST 允许立即发起刷新
- **AND** MUST NOT 提示「已在 1 分钟内刷新」

#### Scenario: Visible list updates without second cold start

- **WHEN** 该次刷新网络与缓存成功
- **THEN** 首页可见列表 MUST 被更新或 flush
- **AND** MUST NOT 仅把结果留在 pending 直到下次冷启动（mem-090）
