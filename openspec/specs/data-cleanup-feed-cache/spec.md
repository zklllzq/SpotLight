# data-cleanup-feed-cache

## Purpose

设置「清理资讯缓存」：锁定范围、先取消在途任务、UnifiedDialog 倒计时重启、首次刷新跳过冷却且列表一次可见。

## Requirements

### Requirement: Clear news cache setting row

设置「清理数据 → 资讯数据清理」组 MUST 在既有卡片组内新增「清理资讯缓存」项，表现与组内其它项一致（UnifiedCard + 说明 + 胶囊「清理」）。

#### Scenario: Row sits in existing group

- **WHEN** 用户打开清理数据页
- **THEN** 「资讯数据清理」组 MUST 出现清理资讯缓存项
- **AND** 该项 MUST 使用与组内其它项相同的卡片分组与按钮样式

### Requirement: Locked cleanup scope

确认后系统 MUST 删除：资讯列表与正文缓存、收藏、已读、不感兴趣、Coil 图片磁盘缓存、预向量化向量库、AI 速览、文章展示副本、Feed 展示副本、PDF 原件与译本。系统 MUST NOT 删除 RSS 订阅源。确认文案 MUST 短，且 MUST 写明不可恢复。确认文案与倒计时弹窗交互 MUST NOT 因展示副本清理被改写或改回 toast。

#### Scenario: User marks and caches are removed

- **WHEN** 用户确认清理资讯缓存
- **THEN** 列表、正文、收藏、已读、不感兴趣、速览、向量库 MUST 被清空
- **AND** 文章展示副本与 Feed 展示副本 MUST 一并删除
- **AND** `files/article_pdf` 下的 PDF 原件、译本与页索引 MUST 一并删除

#### Scenario: RSS subscriptions remain

- **WHEN** 清理资讯缓存完成
- **THEN** RSS 订阅源配置 MUST 仍在

#### Scenario: Confirm copy is short and irreversible

- **WHEN** 显示确认弹窗
- **THEN** 文案 MUST 明确不可恢复并点到收藏/已读
- **AND** 文案 MUST 保持简短（不得长文罗列全部路径）
- **AND** 文案与倒计时交互 MUST 与扩删副本之前同一口径

### Requirement: PDF 文件随资讯管理

PDF 原件、译本与页索引 MUST 存在应用私有目录 `files/article_pdf`，MUST NOT 放在系统缓存目录。文件名 MUST 以资讯链接哈希开头，按链接能一次删净。7 天自动清理 MUST 跳过收藏的 PDF；资讯被移出列表时 MUST 删除它的 PDF 文件；不在收藏、资讯列表、稍后阅读里的文件 MUST 超龄后清扫。「清理译文缓存」MUST 删除全部 PDF 译本与页索引，MUST 保留原件；正在排版的译本 MUST 由发布任务自行发布或删除，清理与发布 MUST 互斥，不得留下缺索引的译本。

#### Scenario: 收藏的 PDF 不被自动清理

- **WHEN** 7 天自动清理运行，某篇已收藏 PDF 资讯超龄
- **THEN** 它的原件与译本 MUST 保留

#### Scenario: 清理译文缓存后回到原件

- **WHEN** 用户清理译文缓存
- **THEN** PDF 译本与页索引 MUST 删除，原件 MUST 保留
- **AND** 正在阅读的 PDF MUST 回到原文显示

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

### Requirement: Reset home feed filters after successful cleanup

资讯缓存清理**成功**后，系统 MUST 将资讯 TAB 筛选复位为全部：来源、状态、日期。复位 MUST 由 `FeedCacheCleanupOrchestrator`（或其所调用的单一清理步骤）写入筛选 DataStore（含 `SelectedSourceFilterDataStore`）并复位内存筛。清理**失败**时系统 MUST NOT 改动筛选。复位后首页 sections 缓存 MUST NOT 仍展示旧筛选切片（mem-011/012）。

#### Scenario: Success resets all three filters

- **WHEN** 清理资讯缓存成功并即将重启
- **THEN** 来源筛选 MUST 为全部来源
- **AND** 状态筛选 MUST 为全部状态
- **AND** 日期筛选 MUST 为全部日期

#### Scenario: Failure leaves filters unchanged

- **WHEN** 清理资讯缓存失败
- **THEN** 来源/状态/日期筛选 MUST 保持失败前的值

### Requirement: 清理资讯分流缓存

清理数据页 MUST 新增「清理资讯分流缓存」。该行 MUST 使用与本页其它清理项相同的统一卡片和胶囊按钮。确认清理之后，MUST 删除应用内资讯的全部 AI 分流结果，以及全部分组习惯，包括合并分组、分流关注、异常骤增忽略和分组更换。首页 AI 分流列表数据 MUST 清空，并切换回普通资讯列表。清理结束时 MUST NOT 留下任何旧的分流分组。关注主题页的主题与 AI 收藏的标签 MUST NOT 因这次清理而改变。

#### Scenario: 清理后回到普通列表且没有旧分组

- **WHEN** 用户在清理数据页执行「清理资讯分流缓存」
- **THEN** 首页 MUST 显示普通资讯列表
- **AND** MUST NOT 再显示清理前的分流分组或分组习惯

#### Scenario: 清理不碰关注主题页和收藏

- **WHEN** 用户执行「清理资讯分流缓存」
- **THEN** 关注主题页的主题 MUST 与清理前相同
- **AND** AI 收藏的标签与归属主题 MUST 与清理前相同
