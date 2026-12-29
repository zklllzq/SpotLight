---
surface: android-native
req-deliver-change: v14904-feed-card-soft-motion
version-bump-authorized: true
visual-preview-enabled: false
---

# Design — v14904-feed-card-soft-motion

## Context

见 `proposal.md` Why。现网所有者已是 `HomeFeedListItemAnimations` + `newsFeedAnimateItemModifier` + 首页同一列 + `HomeSearchListScenePolicy` 瞬间到位。缺口是时长/错开范围/两页未接线，以及 hold 窗会把上一波编号冻到播完。画布规格与架构约束已锁定；STOP_2 把五条写成可验收规则。

## Goals / Non-Goals

**Goals:**

- 只改资讯卡列表动效所有者与两页接线，使进出符合柔和档。
- 错开按「新编号」而不是整列下标；最多 8 张。
- 新一批编号立刻替换 hold，禁止排队。
- 冷启动第一次仍冻成 Idle。
- 14904 有存储变化（`selected_source_filter` 增加日期键）；文档写全主题与覆盖安装语义。

**Non-Goals:**

- 不改 unified 默认 320ms、不改 380ms 回顶内核、不改卡片高度弹簧。
- 不修专题「查看更多」临近顶部停顿（已回退过两笔，不在本版）。
- 不另做 SoftEnterCard / Helper、不涨 HomeScreen、不加 CLI 命令。
- 不碰 Backdrop 建源、chip 边距、筛选分段缓存、冷启动快照。

## Decisions

### D1 只改资讯卡所有者，不改 unified 默认

- **选择**：时长、错开、进出 spec 写在 `CardListSoftMotion`；首页、关注主题、稍后阅读、推理任务列表、播客 TAB、RSS 订阅列表共用。其余仍走 `ListItemPlacementAnimationSpec` 320ms tween 的列表保持原默认。共用名必须是卡片列表柔和档，禁止 `HomeFeed*` / `newsFeed*` 当共用 API。
- **不选**：改 unified 默认。不选把共用定义叫成首页资讯专用。

### D2 入场走 animateItem 淡入 + 短位移，不另做 slideIn 修饰符

- **选择**：enter 的 `fadeInSpec` = 450ms tween；短上滑用同一项的 `placementSpec` 短 tween（错开项），留下的项仍 MediumBouncy 弹簧。禁止 `AnimatedVisibility` + `slideInVertically` 第二通道。
- **不选**：每张卡独立 `slideIn` Composable（即 SoftEnterCard）。

### D3 退场淡出 + 缩到 0.94 挂在同一项修饰符上

- **选择**：`fadeOutSpec` = 300ms。缩放到 0.94 写在 `cardListSoftAnimateItemModifier` 同一条修饰符链（离开项），不新开会飞的卡、不 Popup。Compose `animateItem` 本身没有 scale 参数，缩放必须跟这条接线走，不得再包一张卡。
- **不选**：只加长淡出丢掉画布缩小；也不选独立飞入卡做 scale。

### D4 错开按新编号序，最多 8 张，其余同时到

- **选择**：`cardListSoftStaggerDelayMs` 的输入改为「该 key 在本批 newEnterKeys 中的序」（0–7），步长 45ms，封顶 `7 * 45 = 315ms`。第 9 张及之后的新 key 也用 315ms，与第 8 张同时到。留下的 key 延迟 0。整表换身份与同批筛选都走这套；append-only 仍 Idle。
- **不选**：继续用整列 `indexByKey`（会让屏幕上已有的卡也错开）。

### D5 新一批编号立刻替换 hold

- **选择**：现网 `homeFeedHeldMotionKeys(holdActive, held, incoming)` 在 hold 期丢弃 incoming，连续改字会播完旧结果再换。改为：incoming 的 enter/leave/stay 与 held 不是同一批时，立即用 incoming 重开 hold 窗。搜索防抖 200ms 仍只管发检索，不管动画队列。
- **不选**：把 450ms 入场播完再接下一波。

### D6 冷启动第一次继续 freezeToIdle

- **选择**：保持 `previous == null` 不算 enter，以及 `appearAnimationsReady == false && !searchMode` 冻 Idle。解冻后的第一次**变换**（切模式、进搜索）才走柔和档；解冻本身不得把首屏再播一遍入场。
- **不选**：解冻后对当前已可见 key 补播 450ms。

### D7 已滚动进搜索仍 instant snap

- **选择**：不改 `HomeSearchListScenePolicy.shouldInstantSnapFeedToTopOnSearchEnter`。380ms 仍只属于 `UnifiedBackToTopScroll`。
- **不选**：进搜索套回顶动画，或改成原地滑。

### D8 两页只补接线

- **选择**：`AiSearchResultScreen` 与 `TopicHeapArticlesScreen` 的 Lazy 项挂 `cardListSoftAnimateItemModifier`，复用同一 policy。专题 L2 回顶会话保持现有 380ms；禁止为顿挫关 preJump 或加近顶 Lite 预组。
- **不选**：这两页各自写一套时长。

### D9 失败 = 降视觉，不是「有点卡」

- **选择**：本版不得关 Backdrop、tint-only、拆按压回弹、改 chip 冻结边距。卡顿只能改采样观察范围 / 错开上限（已是 8）/ 既有 motion suppress。交付前跑禁降视觉四件套。
- **不选**：用关玻璃换顺滑。

### D10 版本与迁移最后写

- **选择**：动效与单测绿后再 bump `1.4.9.04` / `14904`，追加 `LightSpotV14904Migration.declaration()` 且登记 `home_feed_date_filter_v14904`（`selected_source_filter`）。README/UPGRADE 新开 1.4.9.04，写进出、错开、同一列、五张列表接线、全量结果与查看更多、有存储变化与覆盖安装语义，禁止一句「优化动画」。
- **不选**：先改版本号再改动效。不选把真实日期键写成「无存储变化」。覆盖安装禁止改写已有来源、禁止为补空日期整表刷库。

### D11 HomeScreen 零增长

- **选择**：首页接线已在 `HomeScreenHeapsAndFeed`；本 change 不往 `HomeScreen.kt` 加行。FileSizeBudget 1071 只许减。
- **不选**：把 policy 再抄进 HomeScreen。

## 项目记忆合规

与 proposal 同一表。实现时 task 须自检 mem-076/004/011/090/227/231/083/042。旋转仍走 mem-109 Preserver；现网「remount 跳过首次 animateItem」不得拆掉。

## Risks / Trade-offs

- [450ms 入场 + 弹簧位移看起来像卡住再弹] → 留下的卡只用弹簧、新卡用短位移 tween；hold 可被新 key 打断，避免旧弹簧拖进下一波。
- [缩放不在 animateItem API] → 缩放只挂在 `cardListSoftAnimateItemModifier`；单测锁离开项 scale 目标 0.94，禁止第二套卡。
- [一次换几十张，后段一起到显得硬] → STOP_2 已定为做成；文档与 QA 按此验收。
- [专题 L2 回顶仍顿] → 明确非本版；禁止借机改回顶估算。
- [HomeScreen 超行] → 规格改动不进该文件；守卫行数。

## Migration Plan

覆盖安装 14903→14904：登记 `home_feed_date_filter_v14904`，inspect 为空（缺日期键当空集），不改写已有来源。回滚：卸包清数据才回到上一版筛选语义；禁止 git restore 整文件（mem-042）。

## Open Questions

无。STOP_3 已拍板：安卓、会改对外表现、不要出效果图。

## 测试覆盖图

```
冷启动第一次（无入场）
        |
   首页同一列
   /         \
普通列表     AI 分流
   \         /
    搜索变换
   /         \
顶上：柔和挪位   已滚：瞬间到顶（禁止 380ms）
        |
   改字：最新编号打断
        |
   新卡错开 ≤8，其余同时到
        |
   全量结果页 / 查看更多 L2 同一档
        |
   禁降视觉四件套 + HomeScreen≤1071 + 14904 日期筛选存储
```

单测锚点：`HomeFeedListItemAnimationsTest`、`HomeFeedListMotionPolicyTest`、`HomeSearchListScenePolicyTest`、两页接线守卫、`FileSizeBudget`、禁降视觉四件套、`ToolchainPinGuardTest`。

## 代码健康基线

本仓健康栈是 Gradle 单测，不是 JS lint。审计阶段**未跑**全量 `testReleaseUnitTest`（实现关按 tasks 跑指定类）。现网已有动效/搜索场景单测与禁降视觉守卫；本 change 尚无应用代码 diff。综合分 **7/10**（基础设施在、本版行为未实测）。

建议（≤3）：

1. 实现关先红后绿改 `HomeFeedListItemAnimationsTest` 时长断言，避免先改产品再补测。
2. 离开项 0.94 必须有单测，否则缩放会在后续重构里丢掉。
3. 全量页/查看更多用源码守卫锁接线，不要只靠真机眼看。

## 统一审计报告

> 分支：`req/v14904-feed-card-soft-motion` | 更新：2026-09-19T23:40:00+08:00

**Memory 合规：PASS**（mem-076/087/098、mem-003/092/194/198、mem-004/079/086、mem-011、mem-090/227、mem-083/258、mem-176 已接受、mem-231、mem-042、mem-249、mem-257）

### 一句话结论

方案可以按现在的写法去做：只改资讯卡进出，不改别的列表，也不关玻璃。最大风险是退场缩小不在系统列表动画接口里，必须挂在同一条接线修饰符上，不能另做一张会飞的卡。

### 规格真改动

全是 ADDED（无 MODIFIED/REMOVED/RENAMED）：

- `home-feed-list-motion`（新）：柔和进出、错开最多 8、改字打断、冷启动第一次无入场、同一列+已滚动瞬间到位、禁止降视觉。
- `home-ai-feed-topic-clusters`：查看更多 L2 同一档进出；回顶顿挫不在本版。
- `ai-search-semantic`：全量结果页同一档进出；改查询打断。
- `version-aware-data-migration`：14904 首页列表日期筛选存储变化与覆盖安装语义。

### 阶段状态（表）

| 阶段 | 状态 | 要点 |
|------|------|------|
| 问题澄清 | 跳过 | 需求已清，用户选建议套 |
| 健康基线 | DONE_WITH_CONCERNS | 7/10；未跑全量 Gradle |
| 产品审查 | DONE | 范围已锁；不重问画布 |
| 设计系统 | 跳过 | 已有 design |
| 界面文字审查 | DONE | 8/10；不出效果图 |
| 工程审查 | DONE | 接线与 hold 打断是正修；不改 unified 默认 |
| 根因分析 | 跳过 | 不是排障单 |

### 你已确认的决定

- 会改对外表现，已写规格
- 安卓手机
- 不要出效果图
- 审查按建议套：健康 + 产品 + 界面文字 + 工程
- STOP_2 五条已写入方案

### 待你决定

无（本审计无新的方案分叉）。

### 专业修改摘要

- 未改应用源码。plan 补了测试覆盖图、健康基线、验收里搜空/遮罩揭开两句。
- 实现时须改 `homeFeedHeldMotionKeys`：hold 期不得丢弃新一批 incoming。
- 错开输入从整列下标改为新 key 序。

### 明确不做（NOT in scope）

- 改 unified 默认 320ms、380ms 回顶、高度弹簧、chip 边距、关玻璃/tint-only
- 专题查看更多回顶顿挫、冷启动快照再做一遍、命令目录、HomeScreen 涨行

**VERDICT:** 可实施
