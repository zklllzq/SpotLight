## ADDED Requirements

### Requirement: 14902 declares list-mode and heap-snapshot storage

版本 14902（1.4.9.02）MUST 在迁移清单中声明本版持久化变化：首页列表模式记忆，以及 AI 分流堆快照（堆名、堆内篇目、读/稍后/可跳过）。无关存储 MUST NOT 因 14901→14902 被整表刷新。

#### Scenario: Adjacent upgrade 14901 to 14902

- **WHEN** 用户从 14901 升级到 14902
- **THEN** 计划 MUST 只合并本版声明的模式记忆与堆快照步骤
- **AND** MUST NOT 重写与本版无关的存储

#### Scenario: Fresh 14902 install

- **WHEN** 新安装直接进入 14902
- **THEN** 系统 MUST 建立 14902 基线
- **AND** 缺模式记忆时 MUST 按「默认普通列表」对待，不得伪造旧模式

### Requirement: Follow from a heap reuses existing follow storage

一键关注 MUST 写入既有关注主题存储，名称用该堆议题名。MUST NOT 另开一套堆关注表。无关关注记录 MUST NOT 因 14901→14902 被整表刷新。

#### Scenario: Follow does not create a parallel store

- **WHEN** the user follows a heap after upgrading to 14902
- **THEN** the existing follow-topic store MUST contain that heap issue name
- **AND** MUST NOT require a second heap-only follow table
