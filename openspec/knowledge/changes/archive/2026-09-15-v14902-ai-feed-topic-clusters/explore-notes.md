---
type: Explore Notes
title: Explore — v14902-ai-feed-topic-clusters
description: Phase 1 探索结论（req-to-deliver）。
tags: [req-to-deliver, explore, phase-1]
timestamp: 2026-09-12T01:35:00+08:00
change: v14902-ai-feed-topic-clusters
---

# Explore — v14902-ai-feed-topic-clusters

- 路径：`explore-then-analyst`（INIT 已选）
- `investigator: used` — 大仓；graphify 两路 query 分别 514 / 89 节点，未收敛到 ≤3 模块；[定位 AI 分流首页](4a2a9e25-369e-456d-ac46-54ac41eb73eb) 与 [定位横屏摘要横滑](3cc283f0-ac43-448d-8dae-05fed863a1a0) 收口后补记如下（未改待决策、未代选）
- `graphify_bootstrap: exists` — `graphify-out/graph.json` 已在，未跑 bootstrap
- 版本：现网 `1.4.9.01` / `14901` → 调用明示 **1.4.9.02** / `14902`
- 竞品参考：小布资讯日报（**议题/事件名**组标题，如「购物消费趋势观察」「哈利波特影视动态」+ 首条大图文 + 后续无封面行 + 来源数）
- **本轮已改探索结论**：主题归堆与点按见「已确认」；方案草稿不写（`capture-no`）
- **用户纠正（2026-09-12）**：整份探索必须按已有规则把**完整命令目录**写进范围，不得只改界面、把 CLI 写成一句风险。依据：`app-cli-sync.mdc`、`.cursor/skills/lightspot-cli/SKILL.md`、mem-246 / mem-248 / mem-249

## graphify

| query | 收敛 | 要点 |
|-------|------|------|
| 首页 AI 分流 / 资讯列表 | 宽（514，起于 HomeScreen） | 入口：`HomeScreen`、`HomeFeedLazySection`、`FeedCard`、`UnifiedTopBar`、`UnifiedTip`、`AnomalyStrip` |
| 横屏 Rail / 摘要横滑 | 中（89，起于 AdaptiveScaffold） | `listUnderNavigationRailStartPadding`、`HomeFeedLazySection`、`NavigationRailFrostedStrip`、`InboxTriageContentCardBox` |
| explain HomeFeedLazySection | 9 度 | 仅 `HomeScreen` 调用；横屏视口伸进走 `extendListViewportUnderNavigationRail` |
| path HomeScreen→AnomalyStrip | 1 hop | 分流卡内直接画异常条 |
| path HomeScreen→InboxTriageContentCardBox | 2 hop | `InboxTriageContentArea` → 卡盒 |

结论：分流与首页列表同树；横屏「伸进玻璃」已有列表级实现，摘要横滑是另一套 Pager，未接同一视口溢出。

## 调用链（现状）

### 首页列表

主列表 `HomeFeedLazySection` → `LazyColumn`（`clip=false` + 横屏视口伸进 Rail）。`computeHomeFeedSections` 按 **pubDate 新→旧 + 日期分组**，不受 NOW/LATER/SKIP 排序。条目含：推理 tip、`summary_section`（`UnifiedSummarySection` 4 页：第 0 页 **现有 AI 分流卡** + 每日/7天/收藏）、资讯 `HomeFeedListItem`→`SwipeFavoriteActionCard`→`FeedCard`、空态。

筛选：`HomeSearchFilterChrome.filterContent` → `UnifiedFilterDropdownBar`（日期 / 来源 / 状态）。首页**不用** `UnifiedTopBarFilterTagRow`。**无**「AI 分流」模式按钮。分桶切换只在分流卡内 Large Tag，不联动主列表。

页面数据主路径订 `HomeViewModel`。仍有直读待迁：`rememberArticleInsightCardFields` → `articleInsightDataStore.observe(link)`；文件内 suspend 助手写 `readLaterDataStore`（mem-231 未完全收口）。

列表动效：`newsFeedAnimateItemModifier` / `HomeFeedListItemAnimations`（新入 320ms+fade，组内位移 520ms）。`summary_section` 外层 `placementSpec=null`。规格 `feed-refresh-visibility`：筛选取消 replay、摘要切页收起窗抑制 placement；禁改 padding/行高/Lazy key。

### AI 分流（将被移除的卡 + 仍要保留的数据）

- **任务**：`HomeViewModel` → `LlmTaskRouter.triageInboxBuckets`（端侧/云分批）→ `InboxTriageBucketsResult`；快照 `InboxTriageDataStore`。触发：刷新后 / 冷启动恢复 / `forceInboxTriageFromUser`。CLI：`home.inbox.triage`。结束后 `handoffAfterInboxTriage`。
- **候选**：`buildInboxTriageCandidates`（24h、未读、done，pubDate 新→旧）在 VM 单源。
- **三桶顺序**：只作用于分流卡内。NOW/SKIP 跟 feed 原序；LATER 默认可按发布时间，同次可有 `READLATER_ORDER`。主列表**不**按 读>稍后>可跳过 排。
- **UI**：`SummaryGradientCardShell` + 「重新分流」+ `AnomalyStrip` + 三枚 Large Tag + `InboxTriageContentArea`（垂直列表，**无**卡内横滑）。整卡在摘要 Pager 第 0 页。
- **缺口**：没有主题图文集合 item；没有列表级模式切换；没有「正在刷新分流」顶 tip / 空页；去掉卡须改 Pager 页数（4→3）并改 CLI。

### 异常 tips

`AnomalyAlert`：`text`、`kind`、`evidenceLinks`、可选 `timeline` / `evidenceSources`、`enrichState`。同次推理硬限 `AnomalyAlertConstraints.MAX_ALERTS = 2`。仅画在分流卡内（非主列表 item）；ENRICHED 可展开时间线+证据。需求：提到**列表最前**并做成主题图文集合，时间线/多条按时间排。

### 主题从哪来（已改：不用现有简单主题分类）

**用户已否决**「按现有 `tagToTopic` 简单主题分类归堆」。集合标题要像附图那样，按**资讯实际议题/事件**归堆（「购物消费趋势观察」「哈利波特影视动态」），不是「科技 / 财经」那种粗分类，也不是主题页那套标签→主题表。

现状：`FeedItem` 无 tags；`tagToTopic` / `summaryTagsByLink` 仍服务主题页与速览相关性，**不能当本需求的集合键**。现有分流只出 NOW/LATER/SKIP + 异常，**没有**议题名。**已确认**：议题名在做分流的那一次顺便写出（和读/稍后读/可跳过同一批），不再另跑一轮归纳。

### 已确认（本轮 Ask）

| 项 | 结论 |
|----|------|
| 没主题的资讯 | 单独一块「未分类」，不从分流列表消失 |
| 点按 | 大图和各行进对应资讯；**标题本版不可点**，下个版本再定 |
| AI 模式下筛选 | 日期/来源/状态仍在，筛集合里的资讯 |
| 模式记忆 | 关掉再打开仍记住 AI 分流列表 |
| 多条异常 | 一条异常一块集合，都置顶（现网硬限 2 条） |
| 再跑分流 | **已改**：AI 分流模式下允许一枚手动重跑按钮；有新资讯仍自动跑，刷新仍可用顶 tip / 空页 |
| AI 模式列表范围 | **全部首页资讯**，不只 24 小时未读 |
| 第一次打开 | 还没有记住的模式时，默认**普通列表** |
| 毛玻璃 / 按压 | 不允许关毛玻璃、关按压回弹、按压只铺底色 |
| 采样层 | 不允许新增采样层，须符合现有统一采样层架构 |
| 同一堆 | 模型直接指定哪几篇一堆，并给堆名 |
| 三档怎么排 | 堆按堆里最高那档排，堆里再按读 > 稍后读 > 可跳过 |
| 再跑后位置 | 尽量保住滑动位置和右侧已开的文，对不上就停在原处 |
| 筛空的堆 | 藏掉 |
| 大图被筛掉 | 用还看得见的第一行顶成大图 |
| 没封面 | 有封面的第一篇当大图，都没有就只出标题和行 |
| 「来源数」 | 不做单独来源数；用现有资讯卡上的 RSS 源标签和时间 |
| 异常大图 | 证据里第一篇；不在首页列表则不能开 |
| 产品形态 | 手机 App |
| 方案草稿 | 先不写，只留探索笔记 |
| 议题名从哪来 | 分流那一次顺便写出，不另跑一轮归纳 |
| 命令目录 | **必须完整同步**（规则已强制，不是可选项）：能点的都有令；竖屏链+横屏链；僵尸令删掉；观察/指南/skill/`lsctl` 同一套 |

### 横屏：资讯左滑 vs 摘要横滑

| | 资讯卡左滑 | 摘要卡左右横滑 |
|--|-----------|----------------|
| 手势 | `SwipeFavoriteActionCard`：`detectHorizontalDragGestures` → `Animatable offsetX` → `.offset` | `UnifiedSummarySection` → `UnifiedHorizontalPager`（Foundation Pager，**不是** per-card offset） |
| 玻璃下完整移动 | LazyColumn 级 `extendListViewportUnderNavigationRail` + `clip=false`；卡仍在树里跟手伸进 Rail；`NavigationRailFrostedStrip` 采 `pageBackdrop`（zIndex 内容 9 / Rail 7 / Tab 8） | 同 LazyColumn **继承** extend，但 `parentHorizontalPadding=0`，**未走** Pager layout breakout；邻页进不了 Rail 负坐标带 |
| 守卫 | `ListUnderNavigationRailTest` 锁 Feed/Podcast 接 extend，禁 hideVisual 双卡 | **未覆盖** Summary Pager |
| 禁区 | mem-224 同卡伸进；mem-080 玻璃不过分割线（那是左右 pane，与穿 Rail 不同轴）；mem-194 卡上禁 LayerBackdrop；渐变卡 `GradientCardChromeScope` + `SkipNested` | 同左；分流首卡内 `InboxTriageContentCardBox` 仅垂直，无横滑 |

横屏壳：`AdaptiveScaffold` → `LandscapeSplitHomeListHost`（左列表含摘要，右文章）。穿 Rail ≠ 穿左右 pane 分割线。

## 历史记忆核对

### 边界与禁区

| id | 结论 | 说明 |
|----|------|------|
| mem-003 / mem-076 / mem-087 | 已核对 | 模式切换与横滑不得拆 Backdrop / tint-only / 拆形变 |
| mem-004 / mem-079 / mem-086 | 已核对 | 顶栏新按钮走 `UnifiedCapsuleButton`/`UnifiedTag` + 统一 chrome；禁改 16/8/6/40/10 |
| mem-042 | 已核对 | 禁擅自回滚 / 对照 HEAD |
| mem-080 | 已核对 | 修摘要横滑不得把玻璃画过父子级分割线 |
| mem-105 / mem-112 | 不适用 | 不改旋转 freeze / 顶栏 key(orientation) |
| mem-141 | 不适用 | 不收窄 OpenCL 驻留 |

### 架构锚点

| id | 结论 | 说明 |
|----|------|------|
| mem-011 | 已核对 | AI 模式/筛选切换不得把过滤结果写入 `feedSectionsAndLabels` 异步缓存 |
| mem-013 / mem-090 / mem-094 | 已核对 | 新资讯触发分流须走可见列表 flush，禁 defer 早标 lastLoaded |
| mem-189 | 已核对 | 首页列表仍走 `ProvideUnifiedListScroll` |
| mem-092 / mem-194 / mem-198 | 已核对 | 集合卡/摘要卡禁新建 LayerBackdrop；Rail 源不与 Page 合并 |
| mem-109 | 已核对 | 横竖屏状态走 Preserver，不合并两套树 |
| mem-246 | 已核对 | 大屏观察 left/right/leftover；AI 模式仍以**左栏**判断首页，禁把整窗写成已回首页 |
| mem-248 | 已核对 | 连发只走 `lsctl serial --id <场景> --run`；目录不加 `journey.*`；链接从 hits 填 |
| mem-186 | 不适用 | 不改底栏岛叠放 |
| mem-231 | 待确认 | 新模式进 VM；首页仍有 insight observe / readLater 助手直读，实现时不得再扩 |
| mem-006 / mem-154 | 已核对 | 集合封面仍走 Feed 封面 Coordinator / Coil 对齐，勿先改网络栈 |
| mem-002 | 待确认 | 集合大图是否沿用 Feed 封面规则（GIF 无 static crossfade） |

### 流程偏好

| id | 结论 | 说明 |
|----|------|------|
| mem-190 | 已核对 | 只收列表/分流相关；禁顺手打进菜单/Dialog 脏文件 |
| mem-176 | 不适用 | 本 change 不声称做完岛/HDR/Live/表+hero 四柱 |
| mem-182 | 已核对 | 新回归单测须对应 memory/spec |
| mem-151 | 已核对 | 构建勿并行 debug+release Kotlin |
| mem-249 | 已核对 | 会话总结 HTML 大白话四栏；skill / `lsctl help|collect` 同一套说法，禁另开 rule 只放文案 |

### 实现陷阱 / 反复（域包 + G-MEM）

| id | 结论 | 说明 |
|----|------|------|
| mem-224 | 已核对 | 摘要横滑必须「同一张卡仍在列表里伸进已有全页源的 Rail」；禁左栏叠第二张、禁只垫窗外采样 |
| mem-059 | 已核对 | 若摘要/渐变卡还在，卡内控件仍走 `GradientCardChromeScope`；**分流卡整卡将移除** |
| mem-012 | 已核对 | 外跳返回后筛选/模式不得错回到旧列表 |
| mem-226 | 已核对 | 资讯 TAB keepAlive；禁为少采缩卸树 |
| mem-214 | 已核对 | Feed 标题表合并、禁滑动冻整表 |
| mem-159 | 不适用 | 不改 Catalog 滑条 |

## 需求分析报告：1.4.9.02 AI分流主题图文集合

### 1. 问题定义

现在的「AI 分流」是首页摘要区里的一张三桶卡片，资讯列表仍是按时间铺的单卡。用户要的是：分流结果变成**按资讯实际议题/事件归堆的图文集合**（参考小布日报组标题，不是现有简单主题分类），用顶栏按钮切换并去掉分流卡。横屏摘要横滑要像资讯左滑一样完整钻进左栏玻璃。点大图/行进对应资讯；组标题本版不可点。**凡用户能点的，都必须按现有命令规则补全目录、竖横链、观察、指南与套餐**（先前探索只写了一句「改 CLI」，不够）。

来源：用户书面需求 + 竞品附图。紧迫性：本版 1.4.9.02 主需求。

### 2. 利益相关方

| 角色 | 诉求 | 痛点 |
|------|------|------|
| 首页读者 | 按主题扫、点进具体一篇 | 现在要先理解三桶标签，主题感弱 |
| 想处理异常的人 | 异常置顶、能顺着时间线点到相关篇 | 异常埋在分流卡里面 |
| 横屏用户 | 摘要横滑过程完整、玻璃下能看见 | 资讯卡可以，摘要卡像被左栏切掉 |
| 内部（推理/CLI） | 分流任务、命令、观察仍可用 | 去掉分流卡后入口和命令要对齐 |

### 3. 约束

- 版本号已明示，只 bump 到 1.4.9.02。
- 统一组件、边距冻结、方案 C 玻璃、Screen 只订本页 VM、CLI 目录同步。
- 分流三桶与 24h 未读候选可复用；**集合标题/归堆不能复用现有简单主题分类**。议题名在分流同一次写出。
- 列表动效须优雅，但禁止用砍玻璃/砍回弹换顺滑。
- **命令目录（写死）**：改首页能点的东西，必须同时改 `CliCatalog`（由 `CliProductSurface` 生成）+ 竖横两条手势链 + `CliUserPath` + `CliAgentGuide` + `.cursor/skills/lightspot-cli/SKILL.md` + 宿主 `scripts/lsctl help|collect`。只打已有完整手势链。观察四栏跟命令走。新令按 `home.` 前缀继承左栏（`CliPaneModel`）。大屏看 `observe.ui.left/right/leftover`。连发用已有/新增**套餐** `lsctl serial --id … --run`，禁止 `journey.*`、禁止适配器写 `selectedTab`/`openSubPage`/`scrollToItem`/`finalizeCloseArticle`。守卫：`CliAdapterSourceGuardTest`（及现有 hit/guide 对照）。不得为做绿关毛玻璃、只铺色、拆按压回弹。

### 4. 风险

| 风险 | 可能 × 影响 | 应对思路 |
|------|-------------|----------|
| 同一次既分桶又起议题名 | 高 × 高 | 已拍板不另跑归纳；现网输出只有「索引\|三桶」，没有堆名/堆键，质量与格式仍是挑刺点 |
| 没主题的资讯 | 低 × 中 | 已定为单独「未分类」 |
| 模式切换动画叠在现有 320/520 上发飘或 replay | 中 × 中 | 复用 `HomeFeedListItemAnimations` + 收起窗抑制，不改边距 |
| 摘要横滑修成「左栏再画一张」回归 mem-224 | 中 × 高 | 只伸列表视口 / Pager 溢出，不复印、不跨分割线画玻璃 |
| 去掉分流卡后没法手动再跑分流 | 中 × 中 | 待决策是否另留入口 |
| 只改界面不改目录（本探索曾写轻了） | 高 × 高 | 按下一节「完整命令目录」整表交付，否则守卫红、发令断 |

### 5. 建议方向（产品，非技术方案）

1. **列表换成议题图文集合（主方向，已收窄）**：顶栏切换普通列表 ↔ 分流集合；块标题像附图的议题名，不是现有粗分类；块序与块内序按 读>稍后>可跳过。代价：必须新增「议题名」数据，不能只改 UI。
2. **异常置顶各成一块**：一条异常一块，点大图/行进对应资讯。标题本版不可点。
3. **横屏只补摘要横滑钻进左栏玻璃**：对齐资讯左滑，不改分栏骨架。

### 6. 待确认问题

- 议题名从哪来：**已确认**（分流同一次写出）
- 命令**是否要做**不是待确认（规则已强制）。新令编号在立项按现网 `home.*` 习惯登记，不现编 `journey.*`

## 完整命令目录（按已有规则 · 本 change 必做）

依据：`app-cli-sync.mdc`、`lightspot-cli/SKILL.md`、mem-246 / 248 / 249。`CliCatalog.entries` **就是** `CliProductSurface.catalog`，两处一起改。

### 现网会断的

| 现状 | 本需求之后 | 必须 |
|------|------------|------|
| `home.inbox.triage` 点分流卡「重新分流」（`cliId` 挂在卡上） | 分流卡删除；**AI 模式另有一枚手动重跑钮** | 旧卡上的令不得留僵尸。新钮必须有令 + 竖横链（可改挂现令或按 `home.` 习惯新登记，立项时按现网习惯写，不现编连发令） |
| 卡内 now/later/skip 只有 testTag、未进目录 | 三桶 UI 删除 | 不要补这三枚的令 |
| `article.open --link` 吃 `observe.ui.hits` 的 `article.card.` | 集合大图/行也要能开文 | 大图与各行挂同一套 `article.card.<link>` 命中（或等价前缀并写入对照表）。**标题本版不可点 = 不挂号、不写令** |
| `home.filter.date/source/mode` + 选项前缀 | AI 模式筛选仍生效 | 链仍可用；指南写明：在分流列表里筛的是集合内资讯 |
| `home.summary.*` / `home.summary.expand` | 摘要卡还在，只少第 0 页分流卡 | 页数 4→3；竖横链按摘要 Pager 仍在左栏。横滑钻玻璃是视觉，不另发明令 |
| `list.scroll.home` / `list.top.home` / `favorite-swipe` | 分流列表仍是首页左栏 Lazy | 甩滑/回顶/资讯卡左滑收藏仍走现令；套餐须能在**分流列表**上跑，不得假设只有日期分组卡 |
| `home-insight-batch` | 与分流卡无关 | 保留；到首页后入队，不点刷新 |

### 用户新能点的（必须有令 + 竖屏链 + 横屏链）

| 能点的东西 | 目录要求 | 面 |
|------------|----------|----|
| 顶栏「AI 分流」模式切换 | 新 `home.` 令；点顶栏筛选行里那枚钮；链：到首页 → 点该命中。横屏 `hitLayer=rail` 时仍点左栏顶栏，不点侧栏 TAB 冒充 | LEFT |
| AI 模式下手动重跑分流 | 必须有令；只在分流列表里点这枚钮；已在跑则只拨向「重跑」一次，不得先停再开 | LEFT |
| 集合大图 / 集合内一行 / 异常块大图或行 | 不新开「开集合页」令；走 `article.open --link`，`--link` 只从 hits 里这篇来 | 开文后 RIGHT；点卡时 LEFT |
| 刷新分流 tip / 加载空页 | 不可点则**不写令** | — |

禁止：适配器里切模式、滚到某集合、写路由。只点真实命中。

### 观察

- `observe.ui.left`：分流列表时左栏仍是资讯面，能看到集合命中与 `article.card.`
- `observe.ui.right` / `leftover`：横屏开文或残留设置子页；**首页相关判断只看左栏**（mem-246）
- `observe.ui.hits`：普通列表与分流列表两套命中都要真；没有 id 就不要点
- 观察四栏跟命令编号走；禁为做绿关玻璃 / 只铺色 / 拆回弹

### 指南 / skill / 宿主（必须同一套说法）

改 `CliAgentGuide` + `.cursor/skills/lightspot-cli/SKILL.md` + `scripts/lsctl help|collect`：

- 怎么切分流列表、怎么从集合开文、分流下列表怎么甩
- 旧分流卡上的「重新分流」说法删掉；改成「在 AI 分流列表里点手动重跑」
- 连发：新增套餐（例如切到分流列表再开一篇、分流列表连甩），步骤只串**已登记**命令，`--run` 填 `$HIT_ARTICLE`，禁止占位网址，禁止 `journey.*`（mem-248）
- 会话 HTML 大白话：停在哪一页、左栏、右栏、还留着旧页（mem-249）

### 守卫（实现时必须绿）

`CliAdapterSourceGuardTest`；现有 `CliHitCoverageGuardTest` / `CliAgentGuideTest` / `CliPaneModelTest` 凡目录一改都要绿。

## 建议方向（补）

产品方向不变。交付时**界面与命令目录同一批**，不是「先做列表以后再补令」。

## 拟写入的文件路径（须 `stop1-capture` 点「写进去」才写）

- `openspec/changes/v14902-ai-feed-topic-clusters/proposal.md`
- `openspec/changes/v14902-ai-feed-topic-clusters/design.md`
- `openspec/changes/v14902-ai-feed-topic-clusters/specs/home-ai-feed-topic-clusters/spec.md`
- `openspec/changes/v14902-ai-feed-topic-clusters/specs/landscape-summary-pager-under-rail/spec.md`

只写 `explore-notes.md` 本身不需要这道同意。

## 模块清单（探索收口）

1. `ui/screens/HomeScreen.kt` — 首页编排、分流卡、筛选
2. `ui/screens/HomeViewModel.kt` — 分流任务、异常、主题切片
3. `ui/screens/home/HomeFeedLazySection.kt` — 主列表 + 横屏视口
4. `ui/adaptive/ListUnderNavigationRail.kt` — 伸进 Rail
5. `ui/screens/HomeScreenComponents.kt` — `SwipeFavoriteActionCard` / `FeedCard`
6. `ui/business/UnifiedSummarySection.kt` — 摘要 Pager
7. `ui/unified/UnifiedPager.kt` — `UnifiedHorizontalPager`（`parentHorizontalPadding=0` 无 breakout）
8. `ui/business/AnomalyStrip.kt` + `data/insight/AnomalyAlert.kt`（硬限 2 条）
9. `ui/unified/UnifiedFilterDropdownBar.kt` + `HomeSearchFilterChrome`
10. `ui/unified/AdaptiveScaffold.kt` + `LandscapeSplitHomeListHost` + `NavigationRailFrostedStrip`
11. `data/llm/LlmTaskRouter.kt` + `InboxTriageDataStore`
12. `cli/CliProductSurface.kt` + `CliCatalog` + `CliUserPath` + `CliAgentGuide` + `lightspot-cli/SKILL.md` + `scripts/lsctl` — **完整命令目录**；旧分流卡令不得留僵尸；AI 模式手动重跑钮必须有令；新模式切换令；集合开文走 `article.open`；套餐与观察；`CliAdapterSourceGuardTest`
