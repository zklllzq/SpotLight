---
type: Explore Notes
title: Explore — v14905-ai-triage-merge-ignore
description: Phase 1 探索结论（req-to-deliver）。
tags: [req-to-deliver, explore, phase-1]
timestamp: 2026-09-20T22:45:00+08:00
change: v14905-ai-triage-merge-ignore
---

# Explore — v14905-ai-triage-merge-ignore

- 路径：`explore-then-analyst`（INIT 已选）
- `investigator: used` — 大仓；graphify 中文 query 未收敛到 ≤3 模块。无 `cavecrew-investigator` 子代理类型，用 graphify `explain` + 主线程定位收口
- `graphify_bootstrap: exists` — `graphify-out/graph.json` 已在，未跑 bootstrap
- 版本：现网 `1.4.9.04` / `14904` → 调用明示 **1.4.9.05** / `14905`
- 架构约束：`/Users/kevincheung/Desktop/LightSpot-后续开发架构设计约束.md`（本 change 必须对照，不得当路线图夹带未授权项）
- **方案草稿不写**（拟 `capture-no`；须 Ask 单独拍板）

## graphify

| query / explain | 收敛 | 要点 |
|-----------------|------|------|
| 资讯正文 PNG | 未收敛（README 11 节点） | 中文起词偏文档 |
| UnifiedDialog / UnifiedPanel / Backdrop | 宽（333） | 入口含 `UnifiedDialog`、`UnifiedPanel`、玻璃层 |
| AI分流 / 冷启动 / 异常 | 偏归档文档 | 命中 v14902 proposal，不是现网调用链 |
| explain `ArticleBodyImage` | 10 度 | `ArticleImageBlockContent` / Placeholder / HDR / decode 宽 |
| explain `UnifiedOverlayBackdrop` | 11 度 | 量化糊、`OverlayBackdropHost`、dim 同源、禁 `FLAG_BLUR_BEHIND` |
| explain `InboxTriageHeapCoordinator` | 24 度 | `buildVisibleTopicHeaps` / `prependAnomalyHeaps` / 别名并组 |

结论：PNG、遮罩、分流是三条已有主链，禁止新开渲染/导航/分流旁路。

## 调用链（现状）

### 1. PNG 正文图底部大矩形

主链：`NativeArticleImageBlock` → `aspectRatio(safeAspectRatio)` 盒子 → `ArticleImageBlockContent` → `UnifiedImage` / `UnifiedAnimatedImage`。

- 容器先按 HTML/缓存比占位（无可信尺寸时默认 **16:9**）。透明 PNG 真实内容往往更扁/更小，底部会露出占位层、阴影层、纯色底，看起来像「几个大矩形」。
- `UnifiedImage.isLikelyOpaqueImageFormat` 只放行 jpg；png 应走 ARGB_8888。`allowLowMemoryDecode` 在非 SVG 正文仍为 true，依赖扩展名守门。
- 近乎全透明会改占位图（`isMostlyTransparent`）。稀疏透明图（图标、示意图）可能误判。
- 旧数据：Coil 磁盘/进程比缓存、HTML 宽高、旧 RGB_565 条目都可能把错误比或错误像素冻住。需求写明**新旧数据都要好**。
- 禁区：不得为修矩形关玻璃/改 chip 边距；正文 Cached 图仍走 `ArticleBodyImage` 直出（mem-002），不得给 Cached 加 crossfade。

### 2. 弹窗/面板背后糊不是从 0 渐变、收起时糊突然归 0

主链：`UnifiedOverlayBackdrop.kt` + `UnifiedPanel` 线性 `updatePanelBackdropFromProgress` + `UnifiedOverlayDialogBackdropEffect`。

- **暗色遮罩**走 `unifiedPanelScrimAlpha`（慢启动曲线），观感连续。
- **糊**走 8 档量化 `ceil(progress * 8)`：任意 >0 至少 1/8；收起时 1/8→0 是跳变。`panelVisible=false` / `onDialogHidden` **立刻把糊写成 0**，不等最后一档动画。
- 现网单测还锁着「隐藏即清零」「小 peek 至少一档」。修这个 bug 必须改量化与会话清零时序，并改测试；**禁止**用关 Backdrop / tint-only 顶。
- 禁区：mem-066 禁止 `FLAG_BLUR_BEHIND`；mem-003/076/092 有 Backdrop 必须方案 C；mem-077 禁止改弹窗宽度躲问题；mem-148 Overlay alpha 须 `ModulateAlpha`；mem-100 嵌套走 `OverlayCaptureStack`。

### 3. Debug「异常 TIPS」与现网 AI 分流列表不匹配

- 设置 → 更多：文案仍是「AI 分流异常 tip」「回资讯 Tab 看**分流卡**」。五枚钮：可跳转 / 增强中 / 可展开 / 双条 / 清空。
- 注入：`DebugInboxAnomalyScenario` → `HomeViewModel.debugInjectInboxAnomalyScenarioImpl` 只写 `anomalyAlerts`（+ 可能垫 NOW 桶），文案仍像旧 tip。
- 现网首页是 **异常组**（组标签 + 已读），不是分流卡内 tip。用户要改成「AI 分流分组调试」，按钮/场景对齐：骤增组、已读、忽略、普通组关注/合并等。
- 卡内五钮已走 `FlowRow` + `spacedBy(8.dp)`（设置卡行铁律，保持）。
- CLI：`debug.anomaly.*` 仍登记；需改名/改场景并同步 `CliCatalog` / `CliProductSurface` / 竖横链 / `lsctl`。

### 4. 冷启动 AI 列表只见异常组

主链：`ColdStartFirstScreenStore.InboxLayoutRecord`（`heapRecords` + `anomalyAlerts` + `memberItems` + `seated`）→ `ColdStartFeedHost` → `InboxTriageHeapCoordinator.prependAnomalyHeaps` → `HomeInboxHeaps`。

- 政策已写：普通议题组下一帧暂时算不出来也要留着；已读异常组不得冻回；overlay 仅当分流 key 且组 ID 集合一致才沿用快照组序（`shouldReuseSnapshotSeatedHeapRecords`）。
- `HomeInboxHeaps`：`!restoreFinished && heapRecords.isEmpty()` 时仍可能只拼出异常组。
- 首屏 JSON 会按 peek 条数切片；sidecar 成员必须是完整当前集，禁止用 24 条预览冒充组（2026-09-18 回退口径）。
- 架构约束 §9：**分流列表模式**杀进程不硬验收；本 bug 修的是「已经在 AI 列表时组内容残缺」，不是把模式改成可丢。

### 5. 新功能：合并 / 忽略

现网：

- 普通组标签右侧只有「关注」；异常组只有「已读」。`UnifiedSectionLabelItem` **只有一个** trailing。
- 点组标题 → `HeapIndexPanelContent` 议题目录（与「合并」面板数据须同一套）。
- `InboxTriageHeapAliasMerge` 是模型侧**自动别名并组**，不是用户点的合并规则。
- 骤增：`AnomalyAlert.Kind.SURGE` + `AnomalyAlertText.surgeTitle`。无「忽略后不再出组」的持久规则。

需求：

- 普通组：关注左侧加「合并」→ 议题目录 → 卡右「合并到这里」→ 源组消失、卡片位移进目标组（复用现有 `animateItem`）→ 以后增量/重跑分到源目录仍显示在目标组。
- 目录最底「合并规则」：统一卡片组 + 「取消合并」→ 源组重新出现、卡片移回。
- 骤增异常组：已读左侧加「忽略」→ 组移除且该话题以后骤增不再出组。
- 目录在合并规则下方「已忽略的骤增话题」+ 「取消忽略」。

落点：

- 规则持久化进现有分流店（`InboxTriageDataStore` 或同 Graph 注册店），**禁止** Screen/data 直读 `AppContainer`。
- 增量分流仍只 merge pending（mem-255）；应用合并规则是展示/落座层，不是再开一套分流。
- 组标签双按钮：扩展 `UnifiedSectionLabelItem` 参数，禁止 Screen 私有 `Row + SpaceBetween`。
- 目录规则卡：`UnifiedCard` + `UnifiedCardRow` + `UnifiedCapsuleButton`。
- 文案走 `DisplayCopyGateway` / `DisplayText`。
- 新可点操作必须完整命令目录（mem-246 口径）：`home.heap.merge` / `home.heap.ignore` / `panel.heap.merge_here` / `panel.heap.cancel_merge` / `panel.heap.cancel_ignore` 等，竖屏+横屏链；适配器禁止写 `selectedTab`。

### 6. CLI + MVVM

- 目录由 `CliProductSurface` 生成，`CliCatalog` 只转发。
- 现网 `home.inbox.triage` 仍挂推理历史卡「重新分流」，与首页 AI 列表不是同一条手势。新令不得再写进适配器改 tab。
- 合并/忽略/调试：本页 `HomeViewModel` 为唯一写入；面板经 `PanelCoordinatorViewModel`；Factory 装配，身体零 `AppContainer`。

### 7. 冷启动 350ms + 关联任务不额外延后

- 首屏：`ColdStartFirstScreenStore` peek + sidecar，禁止为 350ms 再推迟刷新/分流/预向量化。
- mem-007：约 8 秒稳定窗只 defer **列表全量替换**，不 defer `refreshFeeds`。350ms 是首帧，不是拆掉稳定窗。
- 禁区：卸已挂载 TAB 成空 Box、关玻璃、改冻结边距、滚动写 SSH。

### 8. 死代码

B7：零调用 / `@Deprecated` 不回潮。本 change 至少会碰到：旧 tip 调试文案与场景、只写 `anomalyAlerts` 的注入、可能过时的 `home.inbox.triage` 产品面描述。全仓大扫 vs 只清本需求碰到的面 → 待决策。

## 架构约束对照（摘）

| 条 | 对本 change |
|----|-------------|
| 一件事一个所有者 | 分流规则 → 现有 InboxTriage 店 + HeapCoordinator；面板 → PanelCoordinator；导航不新开 |
| 不做补 MVVM 运动 | 只立所有者 + Dependencies/Factory |
| 视觉/动效一行不减 | 修糊与 PNG 不得降玻璃/形变 |
| Overlay 在 blit 外、方案 C | 只改糊进度曲线/量化，不改采样拓扑 |
| FileSizeBudget | `HomeScreen` 1071、`UnifiedPanel` 1016 已顶格；组按钮进 `HomeScreenHeapsAndFeed`；目录进 `HeapIndexPanelContent` |
| CLI 同步 | 新按钮必须目录+双链 |
| 明确不做 | 不引入 Hilt/Haze/Room；不夹带 Router 新入口；不改 `<queries>` |
| 杀进程 | 修组内容完整；不把「模式必须记住」扩成新硬验收，除非用户另写 |

## 历史记忆核对

### 边界与禁区

| id | 结论 | 说明 |
|----|------|------|
| mem-001 | 已核对 | 目录长列表渐隐走上层遮罩，禁止 DstIn |
| mem-002 | 已核对 | 修 PNG 不得给 Cached 加 crossfade；GIF 仍排除 static crossfade |
| mem-003 / mem-076 / mem-087 | 已核对 | 修糊/ANR 禁止拆 Backdrop、tint-only、拆形变、加回 Haze |
| mem-004 / mem-079 / mem-086 | 已核对 | 组标签/目录按钮走 Unified chrome；禁改 16/8/6/40/10 |
| mem-042 | 已核对 | 禁擅自回滚 / 对照 HEAD |
| mem-066 | 已核对 | 背后糊禁止 `FLAG_BLUR_BEHIND` |
| mem-077 | 已核对 | 禁止改弹窗宽度躲糊的问题 |
| mem-083 | 已核对 | UPGRADE/README 须覆盖本会话全部大主题 |
| mem-141 | 不适用 | 不收窄 OpenCL 驻留 |

### 架构锚点

| id | 结论 | 说明 |
|----|------|------|
| mem-007 | 待确认 | 8 秒窗 vs 用户 350ms 首帧：建议首帧 350ms，稳定窗仍只挡整表替换、不额外延后关联任务 |
| mem-011 | 已核对 | 合并/忽略/筛选不得把过滤结果写入 `feedSectionsAndLabels` 异步缓存 |
| mem-090 | 已核对 | 禁 defer 早标 lastLoaded；完整组须写入首屏快照 |
| mem-092 / mem-194 / mem-198 / mem-199 | 已核对 | 不新增 LayerBackdrop；不把 list 源并进 Page |
| mem-100 | 已核对 | 议题目录在 Panel 栈内，嵌套采 overlay 栈 |
| mem-186 / mem-193 | 不适用 | 不改底栏岛 / HDR SkipNested |

### 实现陷阱 / 其它域包命中

| id | 结论 | 说明 |
|----|------|------|
| mem-095 / mem-148 | 已核对 | 修糊不得自采、Overlay alpha 须 ModulateAlpha |
| mem-154 | 不适用 | 不改 Coil 网络栈/prune 分叉 |
| mem-159 | 不适用 | 不改 Catalog 滑条 |
| mem-214 | 已核对 | 冷启动标题表合并，不整表替换 |
| mem-255 | 已核对 | 自动分流仍只 merge pending；用户合并规则是展示层 |
| mem-015 | 已核对 | 糊须跟手渐变，blur 与 dim 同源 scrim |
| HDR 域包 mem-173/196/115/170/174/167/160 | 不适用 | 本 change 不改 HDR/LIVE 角标；PNG 走 SDR 正文管线 |
| mem-180 / mem-181 / mem-188 | 已核对 | 流程记忆；与既有 mem 冲突须 Ask |
| chip/feed/delivery 其余 | 已核对 | 见上 |

## 需求分析报告：1.4.9.05 AI分流合并忽略与修复

### 1. 问题定义

用户在 AI 分流列表里无法把相近议题并到一组、也无法永久关掉某条骤增异常；同时正文透明 PNG、面板/弹窗背后糊、Debug 入口、杀进程后组列表残缺，会让分流列表看起来像坏掉。核心是：**分流结果要能被用户改、改完还要能冷启动完整看见，并且玻璃和图片不能再露馅。**

来源：本条书面需求。紧迫：版本号已点名，须同一 change 交付。

### 2. 利益相关方

| 角色 | 诉求 / 痛点 |
|------|-------------|
| 主用户 | 列表干净、合并/忽略可撤销、杀进程后组还在且完整、图片和弹窗观感正常 |
| Debug 使用者 | 调试钮能造出现网「组」而不是已下线的 tip 卡 |
| 后续开发 | 少踩死代码和错误分支 |

### 3. 约束

- 架构约束全文 + `.cursor/rules/` 铁律；有 Unified 必用；Screen 只订本页 VM
- 合并/忽略必须影响之后的增量/重跑，故须落盘
- 命令目录与可点操作同步；竖屏+横屏
- 版本 1.4.9.04 → 1.4.9.05；README/UPGRADE 全主题
- 真机仅 debug 主应用（后续 Phase 5）；禁 androidTest

### 4. 风险

| 风险 | 可能 × 影响 | 应对思路 |
|------|-------------|----------|
| 修糊时关玻璃或改量化导致跟手变差 | 中 × 高 | 只改进度曲线/清零时序；ANR 四分册单测必须绿 |
| 合并规则与自动别名并组打架 | 中 × 中 | 用户规则优先于自动别名；取消合并后恢复源组 |
| 首屏 peek 切掉普通组、只留异常 | 高 × 高 | sidecar 完整组；禁止 24 条预览冒充 |
| 组标签双按钮撑破行高/边距 | 中 × 中 | 扩 Unified 参数，不改冻结 dp |
| 全仓清死代码误删仍在用的分支 | 中 × 高 | 范围待用户选；先守卫再删 |
| 为 350ms 再推迟分流/刷新 | 中 × 高 | 明确禁止；稳定窗不扩 |

### 5. 建议方向

1. **用户规则叠在现有分流之上**（建议）：合并/忽略是可撤销规则，增量分流仍按目录分，显示时再映射。不另跑一轮模型。
2. **调试与正式列表同一套组**：Debug 注入骤增组/已读/忽略等现网交互，不再注入旧 tip 卡。
3. **冷启动保完整组、首帧保快**：peek 只服务首帧资讯条；组装配走完整 sidecar。不把 8 秒列表稳定窗改成延后关联任务。

### 6. 待确认问题

1. 旧 PNG 缓存：运行时兼容重解，还是升级时清图片缓存？
2. 死代码：只清本需求碰到的面，还是全仓扫未调用分支？
3. 350ms 首帧与现有约 8 秒列表稳定窗：是否按「首帧 350ms、稳定窗仍只挡整表替换」理解？

## 明确不做（本 change 不夹带）

- 新开分流引擎 / 往 `LlmTaskRouter` 加入口
- 把自动别名并组改成用户合并（两套并存，用户规则优先）
- 杀进程恢复滚动、卸 TAB 成空 Box、引入 Haze/Hilt
- 改 chip 冻结边距、弹窗默认宽度、UnifiedSwitch
- rust-lightspot / TTS / 主题观察 Runner 补流水线

## 拟写入的文件路径

不写方案文件。本关只留本探索笔记。

## 建议 surface

手机 App（`mobile-native`）。
