# ai-search-semantic

## Purpose

首页与全量页的 AI 语义搜索：一点执行立刻跑，只用已落盘向量，组标题四档互斥，端侧能力受部署门控，查找走 native 连续块。

## Requirements

### Requirement: Immediate AI search dispatch

用户点「执行」或「刷新」后，系统 MUST 立刻开始本次 AI 搜索，MUST NOT 因为前台还有排队任务而先插队再干等当前生成结束。系统 MUST NOT 取消或抢占正在生成的端侧任务。

#### Scenario: Nothing is generating

- **WHEN** 用户点执行且当时没有端侧正在生成
- **THEN** 系统 MUST 按 AI 搜索设置立刻跑：本地向量、本地向量加扩词、或云端

#### Scenario: Something is generating

- **WHEN** 用户点执行且当时有端侧正在生成
- **THEN** 系统 MUST 立刻开始本次搜索
- **AND** 若设置为端侧（含「向量加扩词」）MUST 只跑本地向量，MUST NOT 调用主模型扩词
- **AND** 若设置为云端 MUST 走云端，MUST NOT 插入端侧生成队列
- **AND** 正在生成的任务 MUST 继续，MUST NOT 被取消

#### Scenario: Cloud search never joins on-device queue

- **WHEN** 本次 AI 搜索走云端
- **THEN** 系统 MUST NOT 把它插入端侧摘要队列

### Requirement: Persisted vectors only and keyword fallback

点执行 MUST NOT 现场为资讯计算向量。检索 MUST 使用已落盘且尚未清理的向量。新资讯进入预计算的资格 MUST 仍为近 24 小时或收藏。搜索路径 MUST NOT 再过滤「只查近 24 小时」。

#### Scenario: Library has vectors

- **WHEN** 向量库中有未清理的落盘向量且端侧向量模型可用
- **THEN** 系统 MUST 用这些向量做语义查找
- **AND** MUST NOT 仅因安静窗或自身队列忙而改走关键词

#### Scenario: Library empty or no hits

- **WHEN** 没有可用落盘向量或语义查找没有可用命中
- **THEN** 系统 MUST 回落关键词匹配
- **AND** 组标签 MUST 为「关键词匹配搜索结果」

### Requirement: Ranking is vector-first then light rerank

系统 MUST 先按向量分取 top N，再仅在该子集内做标题或实体轻量重排。系统 MUST NOT 用整表相关度融合加标题高加分，把子集外的字面命中排到语义第一名之前。

#### Scenario: Strong vector hit stays first

- **WHEN** 某条向量分明显高于其他，且另一条仅标题命中问句里的实体
- **THEN** 向量分高的那条 MUST 仍排在前面

### Requirement: Result section mode not string equality

首页 AI 段、全量结果页顶栏、从历史点进来的列表 MUST 使用同一套形态枚举生成标题。系统 MUST NOT 靠旧字面量相等识别 AI 段。标题 MUST 为下列四档之一，且互斥：`端侧语义搜索结果`（仅端侧向量）、`端侧增强语义搜索结果`（端侧向量且本次扩词成功并参与）、`云侧搜索结果`、`关键词匹配搜索结果`（关键词回落，覆盖上一形态）。实现 MUST 只经单一函数输出，禁止各屏自拼。

#### Scenario: Home and full page share one function

- **WHEN** 同一次搜索同时出现在首页组和全量页顶栏
- **THEN** 两处标题 MUST 来自同一函数且为同一档四档文案

#### Scenario: History without stored mode

- **WHEN** 用户从历史点进来且旧记录没有形态字段
- **THEN** 系统 MUST NOT 把它标成「本次扩过词」
- **AND** 可以显示笼统或仅本地向量（已接受风险）

### Requirement: AI search capability deploy gate

AI 能力管理中的「AI 搜索」MUST 提供端侧**一个**选择器、两个值：`Embedding` 与 `Embedding + Main`。选 `Embedding` MUST 已部署向量模型。选 `Embedding + Main` MUST 已部署向量模型与 Main。用户在未部署所需模型时选择端侧值，系统 MUST 挡住并短 toast，MUST NOT 静默写成端侧。用户已经选了端侧值、随后移除所需部署，系统 MUST 把该能力改为始终云侧。

#### Scenario: Select on-device without deploy

- **WHEN** 所需端侧模型未部署且用户选择端侧选项
- **THEN** 选项 MUST 保持未改成端侧
- **AND** 系统 MUST 以短 toast 说明须先部署

#### Scenario: Undeploy after selecting on-device

- **WHEN** 用户曾选端侧且随后移除对应部署
- **THEN** AI 搜索选项 MUST 变为始终云侧

### Requirement: Query expansion is not on the first-result clock

首屏超时 MUST 只覆盖向量加载、问句编码、查找与融合。扩词 MUST NOT 与上述步骤共用同一段 25 秒超时。仅当当时没有正在生成且设置允许扩词时，系统 MAY 在首屏之后扩词；失败 MUST NOT 撤掉已出的向量结果。与生成并行时 MUST NOT 扩词。

#### Scenario: Parallel search skips expansion

- **WHEN** 搜索与正在生成同时进行
- **THEN** 本次 MUST NOT 调用主模型扩词
- **AND** 若走端侧且未回落关键词，组标签 MUST 为「端侧语义搜索结果」

### Requirement: Vector search uses native contiguous scan

向量查找 MUST 在 native 连续浮点块上做点积 top-k（优先旁路映射文件）。系统 MUST NOT 再在 Kotlin 里用游标逐行抠二进制做全表扫描。SQLite 行表仍是插入、删除、清理的真相源；写入与删除 MUST 同时更新库与 native 块。本期 MUST NOT 换成自带数据库、MUST NOT 静态编进系统向量扩展、MUST NOT 另建近似索引。映射大文件时 MUST NOT 整文件触页去预热主模型权重。

#### Scenario: Search does not page blobs in Kotlin

- **WHEN** 用户执行端侧 AI 搜索且库中有向量
- **THEN** 查找 MUST 走 native top-k
- **AND** MUST NOT 用 Kotlin 分页游标抠出全部向量再算分

### Requirement: Full AI search results use the news-card soft motion band

The full AI search results page MUST apply the same news-card enter and leave band as the home feed: 450ms fade-plus-slide enter, 300ms fade-plus-scale-to-0.94 leave, and at most eight new identities staggered by 45ms. Result grouping titles MUST still come from the shared four-way mode function. The page MUST NOT invent a second flying-card animation channel.

#### Scenario: Full results cards enter on first paint of a new query

- **WHEN** the user opens the full AI search results page for a query that has hits
- **THEN** newly appearing result cards MUST use the news-card soft enter band
- **AND** MUST NOT pop in with no enter or leave

#### Scenario: Changing the query interrupts in-flight motion

- **WHEN** result identities change before the previous enter or leave finishes
- **THEN** the page MUST apply the latest identity set
- **AND** MUST NOT queue the previous generation
