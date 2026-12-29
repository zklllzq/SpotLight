# Proposal — v14902-ai-feed-topic-clusters（1.4.9.02 AI 分流主题图文集合）

## Why

现在的「AI 分流」是摘要区里一张三桶卡，首页资讯仍按时间铺单卡；横屏摘要左右滑也看不到资讯左滑那种「整卡钻进左栏玻璃」。人要按议题扫、点进具体一篇，并在横屏看清摘要滑过。本版把分流结果做成议题图文集合，顶栏切换，去掉分流卡，并把摘要横滑接到与资讯左滑同一条「同卡伸进侧栏」路上。

## What Changes

### 首页 AI 分流列表

- 顶栏筛选行新增「AI 分流」按钮：普通列表 ↔ 议题图文集合。第一次打开默认普通列表；之后记住上次。
- AI 模式列出**全部首页资讯**（不是只列 24 小时未读）。没被模型归进议题的进单独一块「未分类」。
- 集合标题是资讯实际议题/事件名（如附图），不是现有粗分类。议题名在分流那一次写出；模型直接指定哪几篇一堆并给堆名。
- 堆按堆里最高那档（读 > 稍后读 > 可跳过）排上下；堆里再按这三档排。
- 一块：组标题（可点）+ 标题旁篇数 + 标题旁关注钮 + 有封面的第一篇当大图（都没有封面就只出标题和行）+ 后续无封面行。行上带现有资讯卡那套 RSS 源标签和时间，**不另做「来源数」**。
- 点组标题：拉开统一面板，列出当前可见全部组标题并显示组数；点一项后面板收起，列表快速定位到该组。不新开主题页。
- 点大图或行进对应资讯。
- 关注：把该堆议题名写入现有关注；禁止粗分类对照表。
- 异常块：可在列表里标已读或忽略；证据开文规则不变。
- 横屏集合大图左滑收藏：同一张卡伸进已有全页源侧栏玻璃。
- 手动重跑钮放在顶栏筛选行（仅 AI 模式）。
- 先抽分组协调器和统一集合卡，再接到同一棵首页树。不做集合收起展开。
- 日期/来源/状态筛选仍在，筛的是集合里的资讯。筛空的堆藏掉；大图被筛掉则用还看得见的第一行顶成大图。
- 有新资讯自动再跑分流；AI 模式另有一枚手动重跑按钮。正在刷新：已有集合时顶 tip「正在刷新分流」；没有集合时加载空页同一句。
- 再跑后尽量保住滑动位置和右侧已开的文，对不上就停在原处。
- **BREAKING（界面）**：删除现有 AI 分流卡（摘要第 0 页）及卡内三桶标签、「重新分流」。摘要 Pager 4 页变 3 页。
- 切到 AI 样式：资讯卡位移渐隐、主题集合位移渐显（复用现有列表位移，不改边距/行高）。

### 异常

- 一条异常一块集合，都放在分流列表最前（现网同次最多 2 条）。
- 大图用证据里第一篇；证据不在首页列表里则不能开。块标题用告警原文。时间线/多条按时间排。

### 横屏摘要横滑

- 摘要卡左右滑须像资讯卡左滑：同一张卡仍在列表里，跟手伸进已有全页源的左栏玻璃。
- 禁止左栏再画一张、禁止只垫窗外采样、禁止把玻璃画过左右栏分割线。
- 不改分栏骨架。

### MVVM（写死）

- 首页这次改动必须按既有 MVVM 分层落地：页面只订本页 ViewModel，禁止页面自己读总容器拿数据。
- `HomeScreen` 只订 `HomeViewModel` 的 UiState / StateFlow；开文、切模式、重跑、关注、开面板、异常已读/忽略都走 VM 回调。
- `HomeViewModel` 是列表模式、可见堆、重跑、关注（只写堆议题名）的唯一写入点；禁止 Screen 自己改 DataStore，禁止用 `tagToTopic` 当关注名。
- `ui/unified` 只做纯视觉槽位，禁止 `import com.xmankevin.lightspot.data.*`。
- `ui/business` 把 VM 状态和回调绑到统一集合卡 / 面板内容，禁止再写一套私有列表卡。
- 进程门控豁免仍只有三条：`setUiPerformanceProtected` / `appResumedFlow` / `ensureEmbeddingLoaded`。不得借这次改动扩大。
- 守卫：`HomeScreenSubscriptionGuardTest`。

### 命令目录（与界面同一批 · 写死）

- **禁止先做界面、把命令攒到后面再补。** 每加一枚用户可点的控件，同一批改目录、竖横链、命中、说明书。
- 顶栏模式钮：新 `home.` 令 + 竖横链；开关只朝目标拨一次。
- 手动重跑钮：必须有令 + 竖横链；旧分流卡上的令不得留僵尸。
- 集合/异常大图与行：走 `article.open --link`，link 只从 hits 的 `article.card.`。
- 组标题：开面板令；面板项：关面板并走现有列表滑动会话定位，**不是**开文令，适配器禁止 `scrollToItem`。
- 关注、异常标已读、异常忽略、筛选行重跑：各有令 + 竖横链。
- 保留并写清：`home.filter.*`、`home.summary.*`（页数 4→3）、`list.scroll.home` / `list.top.home` / 收藏左滑。
- 连发只串已登记命令 `lsctl serial --id … --run`，不加 `journey.*`。大屏看左栏/右栏/还留着的旧页；首页判断只看左栏。
- 同步 `CliProductSurface` / `CliCatalog`、指南、skill、`lsctl help|collect`。守卫必须绿。不得为做绿关玻璃或拆回弹。

### 版本与文档

- `versionName` `1.4.9.02` / `versionCode` `14902`（调用已明示）。
- 存储：列表模式记忆、分流堆快照（堆名/堆内篇目/三档）须登记；无则不得默写「无存储变化」。
- README + UPGRADE 新开 1.4.9.02 块。

## Capabilities

### New Capabilities

- `home-ai-feed-topic-clusters`：AI 分流列表的议题图文集合、筛选与刷新、异常块、模式切换与手动重跑、组标题面板定位、一键关注、篇数、异常已读/忽略、去掉分流卡。
- `landscape-summary-pager-under-rail`：横屏摘要分页与集合大图须同一张卡伸进已有全页源的侧栏玻璃。

### Modified Capabilities

- `feed-refresh-visibility`：新资讯触发分流后本轮列表必须能看见；筛选+AI 模式不得写脏分段缓存。
- `ai-task-orchestration`：分流同一次为全部首页资讯写出堆归属与议题名；不得截短正文换速度；不得乱挡预计算。
- `app-cli-command-catalog`：登记模式切换与手动重跑；集合开文走现有开文令；删僵尸分流卡令。
- `app-cli-product-sync`：界面与目录同一批；指南/skill/`lsctl` 同一套说法。
- `version-aware-data-migration`：登记 `14902` 及本版存储变化（模式记忆、堆快照）。

## Impact

- **首页**：`HomeScreen` / `HomeViewModel` / `HomeFeedLazySection` / 顶栏筛选行 / 分组协调器 / 统一集合卡 / 组标题面板；去掉 `InboxTriage` 卡 UI。
- **分流**：`LlmTaskRouter.triageInboxBuckets` 输出从「仅三桶」扩展为「三桶 + 堆」；`InboxTriageDataStore` 快照格式。
- **横屏**：`UnifiedHorizontalPager` / `UnifiedSummarySection` / `ListUnderNavigationRail`；守卫覆盖摘要分页。
- **命令**：`CliProductSurface`、`CliCatalog`、`CliUserPath`、`CliAgentGuide`、lightspot-cli skill、`scripts/lsctl`。
- **不改**：底栏岛叠放、目录滑条、chip 冻结边距、方案 C 采源角色、Screen 直读总容器的豁免不得扩大。
- **回归**：禁降视觉四件套、筛选缓存、Feed 封面 Coordinator、Screen 不直读总容器、命令对照守卫。

## 项目记忆合规

- **mem-076 / mem-087**：模式切换与钻玻璃不得关 Backdrop、关回弹、按压只铺色。
- **mem-003 / mem-092 / mem-194 / mem-118**：只走方案 C；卡上不另挂采源；不合并 Page/Rail/顶栏源；不改采样角色矩阵换顺滑。
- **mem-224 / mem-080**：摘要与集合大图须同一张卡伸进已有全页源的 Rail；玻璃不得画过左右栏缝。
- **mem-004 / mem-079 / mem-086**：顶栏新钮走统一按压；禁改 16/8/6/40/10。
- **mem-011 / mem-090 / mem-012**：筛选不得写脏分段缓存；新资讯本轮须能看见；外跳返回不得错列表。
- **mem-010 / mem-034**：不得截短正文；争用只问既有档位规则。
- **mem-231**：新模式、集合、重跑、关注、异常动作进本页 VM，页面不直读总容器。
- **mem-100 / mem-234**：组标题面板走统一面板与 OverlayCaptureStack；关注写入既有主题选择仓库。
- **mem-246 / mem-248 / mem-249 / mem-245**：大屏三栏；连发只串已有令；总结大白话；开关只拨一次。
- **mem-059**：去掉分流卡时不得改坏每日/7天/收藏卡玻璃。
- **mem-173 / mem-196**：集合大图沿用 Feed 封面与角标规矩，不另开 portal。
- **mem-042 / mem-186 / mem-159**：不整页还原；不改底栏岛与目录滑条。
- **mem-226**：切模式不得为少采卸资讯树。

对照 OKF 索引：`home-ai-feed-topic-clusters`、`landscape-summary-pager-under-rail` 为**新建**；`feed-refresh-visibility` / `ai-task-orchestration` / `app-cli-command-catalog` / `app-cli-product-sync` / `version-aware-data-migration` 为**扩展既有**。
