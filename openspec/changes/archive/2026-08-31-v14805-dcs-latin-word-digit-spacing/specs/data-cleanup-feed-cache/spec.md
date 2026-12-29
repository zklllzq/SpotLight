## MODIFIED Requirements

### Requirement: Locked cleanup scope

确认后系统 MUST 删除：资讯列表与正文缓存、收藏、已读、不感兴趣、Coil 图片磁盘缓存、预向量化向量库、AI 速览、文章展示副本、Feed 展示副本。系统 MUST NOT 删除 RSS 订阅源。确认文案 MUST 短，且 MUST 写明不可恢复。确认文案与倒计时弹窗交互 MUST NOT 因本 change 被改写或改回 toast。

#### Scenario: User marks and caches are removed

- **WHEN** 用户确认清理资讯缓存
- **THEN** 列表、正文、收藏、已读、不感兴趣、速览、向量库 MUST 被清空
- **AND** 文章展示副本与 Feed 展示副本 MUST 一并删除

#### Scenario: RSS subscriptions remain

- **WHEN** 清理资讯缓存完成
- **THEN** RSS 订阅源配置 MUST 仍在

#### Scenario: Confirm copy is short and irreversible

- **WHEN** 显示确认弹窗
- **THEN** 文案 MUST 明确不可恢复并点到收藏/已读
- **AND** 文案 MUST 保持简短（不得长文罗列全部路径）
- **AND** 文案与倒计时交互 MUST 与本 change 之前同一口径
