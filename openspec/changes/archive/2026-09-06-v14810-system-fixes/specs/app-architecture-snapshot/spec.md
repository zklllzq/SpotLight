## ADDED Requirements

### Requirement: 架构与持久层治理文档

本 change SHALL 交付业务架构治理文档（分层、耦合点、页面跳转与滑动热点清单及处置）与持久层治理文档（存储总表、查询/写入/快照/清理联动及缺口处置）；热点修复 SHALL 只走架构正修，禁止以降低视觉或动效为代价。

#### Scenario: 文档落盘且热点有处置

- **WHEN** change 进入开发阶段
- **THEN** 两份治理文档落盘于 change 目录，热点清单每项有「修复/缓修+理由」处置

### Requirement: 清理联动缺口对齐

持久层清理 SHALL 保持不感兴趣向量库独立于普通 feed prune（删资讯不得影响 AI 画像数据）；清理数据设置页 SHALL 提供独立的「不感兴趣数据」清理卡片；缓存清理策略与列表 prune 策略 SHALL 保持同一口径，不得出现「列表仍在展示而缓存被清」的分叉。

#### Scenario: 删资讯不动不感兴趣向量

- **WHEN** feed prune 或清理资讯缓存执行
- **THEN** 不感兴趣向量库不受影响，AI 画像/分流数据完整

#### Scenario: 独立清理不感兴趣数据

- **WHEN** 用户在清理数据设置页点击「不感兴趣数据」清理卡片并确认
- **THEN** 不感兴趣向量库与相关 DataStore 被清空，其他数据不受影响

### Requirement: 不感兴趣数据清理卡片形式

清理数据设置页的「不感兴趣数据」卡片 SHALL 遵循设置卡行规范：`UnifiedCard` + `UnifiedCardRow`（左侧标题+说明，右侧带 icon 的 `UnifiedCapsuleButton`，对齐既有清理按钮行范本）；点击 SHALL 弹 `UnifiedDeleteConfirmDialog` 确认；清理完成后 SHALL 给出计数归零与提示反馈。

#### Scenario: 卡片形式合规

- **WHEN** 查看清理数据设置页
- **THEN** 「不感兴趣数据」卡片与其他清理卡片形式一致（CardRow + 胶囊按钮 + 确认弹窗 + 清理后反馈）
