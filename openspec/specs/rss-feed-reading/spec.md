# rss-feed-reading Specification

## Purpose
端侧 RSS 在不改下载、缓存合并和文章块展示的前提下，补上认不全的源、每个源的图片地址副本、相对图片地址、过短原页的正文抽取，以及添加源时只在唯一候选时采用。

## Requirements

### Requirement: 现有解析为主，库只补认不出的源和缺的封面

系统 MUST 先用现有解析读取 RSS 2.0 和 Atom。根节点是 RDF 时，系统 MUST 再用解析库补条目。根节点是 rss 或 feed 但条目为空时，系统 MUST NOT 因为空列表再跑库。Atom 条目没有封面，且原文含媒体缩略图或 YouTube 视频号时，系统 MUST 只把库给出的封面填进仍然没有封面的条目。库给出的正文 MUST NOT 覆盖已有非空正文。已有条目的链接 MUST 保留。库少返回的条目 MUST NOT 从结果里消失。

#### Scenario: 普通 RSS 2.0 不跑库

- **WHEN** 文档根节点是 rss，且现有解析已经得到条目
- **THEN** 系统 MUST NOT 为同一正文再跑一遍解析库

#### Scenario: RDF 才用库的条目

- **WHEN** 文档根节点是 RDF
- **THEN** 系统 MUST 用解析库的条目
- **AND** MUST NOT 把 rss 或 feed 的空结果当成 RDF

### Requirement: 每个源都记下正文图片地址

每个 RSS 源的文章 MUST 把正文里的图片地址写入图片地址列表。系统 MUST NOT 只对名为 IT之家 的来源做这件事。封面 MUST 仍优先使用原有封面地址。列表落盘 MUST 仍最多保留 16 条。打开文章 MUST 仍把正文拆成文章块再原生显示。

#### Scenario: 非 IT之家 也记下全部正文图

- **WHEN** 来源不是 IT之家，正文里有多张图
- **THEN** 图片地址列表 MUST 包含这些图的地址
- **AND** 封面 MUST 仍是原来的第一张或附件图

### Requirement: 相对图片地址按页面基准补全

已经是 http 或 https 的图片地址 MUST 保持不变。缺少协议的地址 MUST 先用页面里的 base，没有再用文章链接，收成绝对地址。

#### Scenario: 绝对地址不动

- **WHEN** 图片地址以 http 或 https 开头
- **THEN** 系统 MUST 保持该地址不变

### Requirement: 正文已经够用时不抽原页

RSS 带来的正文已经通过质量门时，系统 MUST NOT 再从原页抽取。只有原页规范化也不达标时才抽取。抽取结果 MUST 同时好过原页和 RSS 正文才采用。抽取为空、失败或被站点拦截时，系统 MUST 继续用 RSS 正文拆成文章块显示。

#### Scenario: RSS 正文达标

- **WHEN** RSS 正文已经通过质量门
- **THEN** 系统 MUST NOT 运行原页抽取

### Requirement: 添加源只在唯一候选时采用

已经是订阅源的地址 MUST 直接沿用现有拉标题，不再发发现请求。普通网页只检查页面本身、头部备用链接和正文里的订阅链接。正好一条时 MUST 采用。零条或多条时 MUST NOT 自动添加，也 MUST NOT 猜测常见路径。feed 协议 MUST 先收成 http 或 https。个人配置里的订阅地址导入 MUST NOT 再跑发现。

#### Scenario: 多条候选不自动订

- **WHEN** 页面上发现多于一条订阅地址
- **THEN** 系统 MUST NOT 自动添加其中任何一条

### Requirement: JSON Feed 按条目映射成资讯

订阅地址返回 JSON Feed 时，系统 MUST 按条目映射成资讯列表项。源名 MUST 用 JSON 解析取根节点的 `title`。系统 MUST NOT 把 JSON Feed 当成解析失败而丢弃。

#### Scenario: JSON Feed 有条目

- **WHEN** 订阅正文是 JSON Feed 且含条目
- **THEN** 系统 MUST 把条目写入资讯列表
- **AND** 源名 MUST 来自根 `title`
