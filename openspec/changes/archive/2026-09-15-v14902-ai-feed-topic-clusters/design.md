---
surface: android-native
req-deliver-change: v14902-ai-feed-topic-clusters
version-bump-authorized: true
visual-preview-enabled: false
---

# Design — v14902-ai-feed-topic-clusters

## Context

见 `proposal.md` Why。现网分流输出只有「索引|三桶」，候选是 24 小时未读；首页主列表按日期分组。摘要 Pager 在横屏继承列表视口延伸，但邻页没有走进 Rail 负坐标带。本版要在同一棵首页树上换列表形态，并让摘要分页走与资讯左滑同一条「同卡伸进已有全页源」的路。

## Goals / Non-Goals

**Goals:**

- 首页 VM 单源：模式、堆快照、筛选后的可见堆、重跑与 tip/空页。
- 分流同一次产出三桶 + 堆归属 + 堆名；列表按已拍板规则画集合。
- 先抽分组协调器与统一集合卡，再接到同一棵首页树。
- 摘要分页与集合大图左滑共用 under-rail 延伸，不另建采源。
- 目录、指南、skill、`lsctl` 与界面同一批。

**Non-Goals:**

- 不改底栏岛、目录滑条、chip 冻结边距、方案 C 角色矩阵。
- 不另开「来源数」、不做主题详情页、不做集合收起展开。
- 不收窄 OpenCL 驻留、不截短正文、不另写争用判断。
- 不把苹果端当本版交付（已拍板：安卓）。

## Decisions

### D1 堆数据落在分流快照，不落在 FeedItem 标签

- **选择**：扩展 `InboxTriageDataStore`（或等价首页分流快照）保存堆 id、堆名、篇目、三档。`FeedItem` 仍无 tags；禁止用 `tagToTopic` 当集合键。
- **不选**：用 `tagToTopic` 粗分类当集合键，或把粗分类名写进关注。一键关注只写入这次分流给出的实际议题名。

### D2 全量首页进同一次分流；三档仍分批，专题不按批发明

- **选择**：候选从「24h 未读」改为当前首页资讯全集。NOW/LATER/SKIP 仍按批走 `LlmTaskRouter`。专题走两步：先根据全部标题+RSS 摘要出总目录，再按这份目录归篇；归属可分段。有短专名的组即使 1 篇也保留；未分类只留给没有可用堆名的篇。
- **不选**：每批 24 条各自起专题名；不选用标题短语包含并组；不选为分组再喂正文。

### D3 可见列表在 VM 同步切片，缓存只存未筛原堆

- **选择**：无筛选时可用异步分段缓存存「未筛堆」；有日期/来源/状态筛选时同步从原堆切片，结果不得写回未筛缓存。模式切换不把 AI 堆写进普通列表的 `feedSectionsAndLabels`。
- **不选**：筛完把堆列表当唯一快照。切回「全部来源」会脏。

### D4 摘要横滑与集合大图只做视口溢出，不复印卡片

- **选择**：给 `UnifiedHorizontalPager`、摘要段与集合大图左滑接上与 Feed 相同的 `extendListViewportUnderNavigationRail` / `clip=false` 溢出，走进已有 `pageBackdrop` 的 Rail 带。守卫覆盖摘要分页与集合大图。
- **不选**：左栏叠第二张、窗外采样垫一层、把玻璃画过左右 pane 缝。

### D5 新控件走统一 chrome，命令只打命中

- **选择**：顶栏模式钮走 `UnifiedCapsuleButton` 或与筛选行一致的胶囊；手动重跑走同一套统一按钮。可点标签走统一 chrome。命令只点 hits；模式开关只朝 `--enabled` 拨一次。
- **不选**：另起 Popup 按压、改 16/8/6/40/10、适配器写 `selectedTab` / `scrollToItem`。

### D6 去掉分流卡后摘要仍走渐变卡内源

- **选择**：删除第 0 页分流卡；每日/7天/收藏仍在 `GradientCardChromeScope`。集合卡是列表项，禁止 `rememberLayerBackdrop`。
- **不选**：给集合卡、组标题面板或摘要邻页再挂一层 LayerBackdrop。

### D7 先抽协调器与统一集合卡再接线

- **选择**：新增首页分组协调器（数据/可见堆/定位键）与 `ui/unified` 纯视觉集合卡；业务层绑定 VM 回调。仍接到现有 `HomeFeedLazySection` 同一棵树，不另开资讯页。
- **不选**：在 Screen 里堆私有集合布局；不另开第二棵资讯树。

### D8 组标题打开目录面板并定位

- **选择**：点组标题拉开统一面板，列出当前可见全部组标题并显示组数；点一项后面板收起，列表快速滚到该组。大图和行仍开对应资讯。定位走现有列表滑动会话，适配器禁止 `scrollToItem`。
- **不选**：点标题只筛成一堆、新开主题页、或标题点了直接开文。

### D9 组标题旁一键关注与篇数

- **选择**：每堆组标题旁放关注钮（统一胶囊/圆钮 + 统一 chrome）和篇数。关注写入现有关注主题，名称用该堆议题名。手动重跑钮放在顶栏筛选行，仅 AI 模式可见。
- **不选**：关注钮只放进面板；不把篇数做成「来源数」。

### D10 异常块可标已读；组标题前有异常 icon；集合大图同卡钻玻璃

- **选择**：异常块点「已读」只下这一组；未已读的按该组最新资讯时间挂 24 小时，到期只下这一组；增量分流不得整表清空。组标题必须是「话题名」话题骤增；组标题文字前用异常 icon。证据开文规则不变。横屏集合大图左滑收藏与资讯卡同一条同卡伸进侧栏玻璃。
- **不选**：异常只能看不能处理；集合大图另画一张进 Rail。

## Architecture

| 层 | 职责 |
|---|---|
| 分组协调器（data / 首页业务，不进 `ui/unified`） | 堆快照、可见堆、筛选切片、定位键、再跑后位置 |
| `ui/unified` 集合卡 | 纯视觉：标题、篇数槽、关注槽、大图、行；禁止 `data.*` |
| `ui/business` | 绑定 VM 回调：开文、关注、异常已读、开面板 |
| `HomeScreen` | 只订 `HomeViewModel` |
| 组标题面板 | 既有 `UnifiedPanel` + `OverlayCaptureStack`；内容用统一列表 + 面板内渐隐遮罩；禁止自建 LayerBackdrop |
| 横滑钻玻璃 | 摘要 Pager 与集合大图共用 `extendListViewportUnderNavigationRail` |

展示文案（堆名、篇数、组数）走既有文案通道，禁止页面裸字。

### MVVM（本 change 写死）

首页这次改动必须按既有 MVVM 分层落地，禁止页面自己读总容器、禁止视觉层碰数据层。

| 层 | 必须 | 禁止 |
|---|---|---|
| `HomeScreen` | 只订本页 `HomeViewModel` 的 UiState / StateFlow；开文、切模式、重跑、关注、开面板都走 VM 回调 | 直读 `AppContainer` 拿页面数据；在 Screen 里重算可见堆 / 关注写入 / 分流候选 |
| `HomeViewModel` | 列表模式、可见堆、重跑、关注（只写堆议题名）、异常已读的唯一写入点 | 把 `tagToTopic` 当关注名；让 Screen 自己改 DataStore |
| `ui/unified` | 纯视觉槽位（标题、篇数、关注钮、大图槽、行槽） | `import com.xmankevin.lightspot.data.*` |
| `ui/business` | 把 VM 状态和回调绑到统一集合卡 / 面板内容 | 再写一套私有列表卡 |

进程门控豁免仍只有三条：`setUiPerformanceProtected` / `appResumedFlow` / `ensureEmbeddingLoaded`。不得借这次改动扩大。守卫：`HomeScreenSubscriptionGuardTest`（mem-231）。关注写入走 `TopicClassificationDataStore.addCustomTopic`，禁止 `mergeTagToTopic` / `tagToTopic`（mem-234）。

### 命令目录必须跟界面同批（本 change 写死）

每加一枚用户可点的控件，**同一批**改目录、竖横链、命中、说明书；禁止先做界面、把命令攒到组 6 再补。

| 必须同时改 | 说明 |
|---|---|
| `CliProductSurface` / `CliCatalog` | 新控件有令；旧分流卡令改挂或删除，禁止僵尸 |
| `CliUserPath` | 竖横同一 id；开关只朝 `--enabled` 拨一次，已在目标态不得先拨反（mem-245） |
| 控件 `cliId` / `cliHit` | 真手指打到真实命中点；开文只走 `article.card.`；组标题不是开文 hit |
| `CliAgentGuide`、`.cursor/skills/lightspot-cli/SKILL.md`、`scripts/lsctl` | 说法一致（mem-249）；连发只走 `lsctl serial --id … --run`，不加 `journey.*`（mem-248） |
| 大屏观察 | 首页相关判断看左栏；`leftover` 时右栏可能仍是设置子页（mem-246） |

适配器禁止 `selectedTab =` / `openSubPage =` / `scrollToItem(` / `finalizeCloseArticle(`。组标题定位走现有列表滑动会话。组 3 / 4 / 9 每完成一枚可点控件，对应组 6 / 9.6 的令必须已经在同一批源码里。

## Risks / Trade-offs

- **全量进同一次分流，耗时与失败面变大** → 三档仍分批、可重试；专题用标题+RSS 摘要对全集一次聚类。失败时保留上一份堆，tip/空页说正在刷新；提供手动重跑。
- **一篇一堆或大量未分类** → 有短专名即成组，禁止再靠「至少 3 篇」把小组丢进未分类；验收看「跨批能并进同一专题」，不把「看起来像附图」当无法证伪的口号。
- **摘要溢出与左右缝冲突** → 只延伸列表视口进 Rail，不把玻璃画过 pane 分割线；单测锁两条。
- **命令做绿诱惑** → 对照守卫 + 禁降视觉四件套必须绿；采集失败不得关效果。
- **组标题面板与定位** → 走统一面板 + 现有列表滑动会话；禁止适配器写 `scrollToItem`，禁止面板内容自建采源。
- **一键关注污染主题页** → 只写入本次堆名，禁止 `tagToTopic`。

## Migration Plan

- 14902 迁移清单登记：列表模式键、堆快照格式。从 14901 升级只跑这两项。
- 无模式键 → 普通列表。无堆快照 → AI 模式走空页「正在刷新分流」并自动跑一次。
- 回滚（须用户书面授权）只撤本版键与快照，不得整页对回旧分流卡文件。

## Open Questions

无。审查扩范围已拍板：组标题面板定位、一键关注、篇数、异常已读、组标题异常 icon、集合大图钻玻璃、重跑在筛选行、关注在组标题旁。不做集合收起展开。

## 代码健康基线

用户否决「只跑编译缓存」后重做探测，并授权先清静态检查再开工：

| 项 | 工具 | 分 | 说明 |
|---|---|---|---|
| 类型检查 | `compileReleaseKotlin` / `compileReleaseUnitTestKotlin` | 10 | 全量检查任务中为 UP-TO-DATE，退出码 0 |
| 静态检查 | `./gradlew :app:lintRelease` | 10 | **已清零**（2026-09-12 复跑）：0 errors / 0 warnings，报告 `No issues found.`，`BUILD SUCCESSFUL in 1m 23s`。清债：播客三处改 `androidx.annotation.OptIn(UnstableApi)`；迁移完成标记走 `commitMigrationWatermark()`（仍同步 `commit()`，禁止改 `apply()`）；`filesDir` 可用空间改 `StorageManager.getAllocatableBytes`。本机无 detekt |
| 单测 | `./gradlew :app:cleanTestReleaseUnitTest :app:testReleaseUnitTest` | 10 | **强制重跑**后 3653 通过 / 0 失败 / 0 跳过，报告时长 17.291s，退出码 0 |
| 死代码 | 无对应工具 | — | 跳过 |
| 脚本检查 | 本机无 shellcheck | — | 跳过 |
| 综合 | — | 10 | lint 绿、单测绿。编译缓存不得再当健康证明 |

建议（最多 3 条；集合需求仍未开工）：

1. 健康基线必须同时有 lint 与强制重跑的全量单测，禁止再用 2 秒编译缓存交差。
2. Android lint 的 `UnsafeOptInUsageError` 只认 `androidx.annotation.OptIn`，不认 Kotlin `kotlin.OptIn`。
3. 写代码时仍须保证禁降视觉四件套与命令对照守卫在全量单测里保持绿。

## 项目记忆合规

与 `proposal.md`「项目记忆合规」同一组条目。D3/D4/D5/D6 对应 mem-011、mem-224/080/194、mem-004/079、mem-059。D7–D10 另守 mem-231（页面不直读总容器）、mem-100/194（面板走 OverlayCaptureStack、不自建采源）、mem-234（关注写入走既有主题选择仓库，Screen 不直读 DataStore）、mem-245/246/248（开关只拨一次、大屏看左栏、无 journey）、mem-173/196（封面角标就地画、视频永不打 HDR 角标）。冲突须先问用户，本设计无 override。

## 测试覆盖图

```
                    分流同一次堆+名
                           |
            +--------------+--------------+
            |              |              |
         解析单测       快照往返        争用政策
            |              |              |
            +------+-------+------+-------+
                   |              |
              VM 可见堆        筛选不脏缓存
                   |              |
         +---------+---------+----+
         |         |         |
      集合卡    标题面板    关注/异常
         |         |         |
      同卡钻玻璃  滑动会话   命令 hits
         |         |         |
         +---------+---------+
                   |
         禁降视觉四件套 + 目录对照
```

## 统一审计报告

> 分支：`req/v14902-ai-feed-topic-clusters` | 更新：2026-09-12

### 一句话结论

方案可以按「先抽协调器和统一集合卡再接线」落地；审查里加进来的组标题面板、关注、篇数、异常处理和集合钻玻璃都已写进方案。

### 规格真改动

立项时约 26 条新增；审查回写后再增：组标题面板定位、关注、篇数、异常已读、组标题异常 icon、集合大图钻玻璃、对应命令。无 REMOVED / RENAMED。

### 阶段状态

| 段 | 状态 |
|---|---|
| 问题澄清 | 跳过 |
| 代码健康 | DONE（lint 已清到 0 错 0 警；全量单测 3653 绿；已否决编译缓存当基线） |
| 产品视角 | DONE |
| 设计规范 | 跳过 |
| 界面文字 | DONE（集合卡/面板/筛选行控件齐全；不出图） |
| 工程实现 | DONE |
| 根因 | 跳过 |
| 出图 | 跳过（已选不出图） |

### 你已确认的决定

- 安卓；不出图；先抽再接线；功能按已拍板做大
- 组标题：面板列全部组名和组数，点一项收起并定位
- 一键关注；组旁篇数；不做收起展开
- 异常可标已读；组标题前有异常 icon；集合大图同卡钻玻璃
- 重跑在筛选行；关注在组标题旁

### 待你决定

过关：方案审完了，下一步做什么？（见下一轮选择题）

### 专业修改摘要

补了落地结构（协调器 + 统一集合卡）、组标题面板、关注与异常动作、集合钻玻璃，以及命令不得写死滑动。

### 明确不做（NOT in scope）

集合收起展开；主题详情页；单独来源数；第二棵资讯树；关玻璃/关回弹/按压只铺色；改 chip 边距；改底栏岛与目录滑条。

**VERDICT:** 可实施

**Memory 合规：PASS**（已对照 mem-003/076/092/118/194/198/186/193/199/159/224/080/011/010/034/231/234/245/246/248/004/079/100/173/196；无 override）
