---
surface: android-native
req-deliver-change: v14905-ai-triage-merge-ignore
version-bump-authorized: true
visual-preview-enabled: false
---

# Design — v14905-ai-triage-merge-ignore

## Context

见 `proposal.md` Why。三条现网主链：正文图 `ArticleBodyImage`、overlay `UnifiedOverlayBackdrop`、分流 `InboxTriageHeapCoordinator` + 首屏 sidecar。STOP_2 已把验收写成可观察规则。本文件只定落点与禁区，不写补丁式旁路。

## Goals / Non-Goals

**Goals:**

- PNG 新旧数据、同一链接以后都不再出现底部大矩形。
- Panel/Dialog 背后糊从 0 渐变出现、渐变回 0，禁止闪 0。
- Debug 分组调试对齐现网异常组；注入不落盘。
- 冷启动第一屏即完整 AI 组；杀掉后恢复原列表模式。
- 合并/忽略可撤销、落盘、导入导出；增量/全量仍按规则显示。
- 新按钮进命令目录；全仓死代码扫完才能过关。
- 版本 1.4.9.05 / 14905，有存储变化。

**Non-Goals:**

- 不引入 Hilt / Haze / Room / 新 Router 能力入口。
- 不改 chip 冻结边距、弹窗默认宽度、滚动杀进程恢复。
- 不把自动别名并组 `InboxTriageHeapAliasMerge` 当成用户合并。
- 不为 350ms 推迟刷新/分流/预向量化，也不关玻璃。

## Decisions

### D1 PNG：运行时按解码像素收盒子，不清缓存

- **选择**：容器不再用 HTML/缺省 16:9 把透明 PNG 撑出底部空矩形。以本次解码 Bitmap 的内容尺寸收高；同一 `link` 以后再进必须仍走这条路径（换解码/量盒，不换缓存键、不升级清图缓存）。Cached 正文图继续直出，禁止加 crossfade（mem-002）。GIF/动图仍走 `UnifiedAnimatedImage`。
- **不选**：升级清 Coil；给 Cached 加淡入淡出。

### D2 背后糊：与位移同进度，含 0，隐藏前必须先到 0

- **选择**：`overlayBackdropBlurIntensityFromProgress` 在开/关全过程包含 0。打开从 0 跟手/跟动画升到满；收起跟手/跟动画降到 0。`panelVisible=false` / `onDialogHidden` **不得**在强度尚未到 0 时把糊写成 0。叠层时关上面那层不得把下面那层的糊瞬间清零（仍走 OverlayCaptureStack）。RenderEffect 仍可按档缓存，但档位必须含 0，且最后一档到 0 是连续降到 0，不是从 1/8 跳 0。draw 阶段写 GraphicsLayer。禁 `FLAG_BLUR_BEHIND`、禁 tint-only、禁拆 Backdrop。暗色继续走现有慢启动曲线。
- **不选**：保持「任意 >0 至少 1/8」；隐藏瞬间清零。

### D3 第一屏完整组进 sidecar，1 秒只挡整表替换

- **选择**：`ColdStartFirstScreenStore` 的 `heapRecords` / 成员 / 异常证据必须是完整当前集，禁止 peek 切片把普通组切掉。`HomeInboxHeaps` 在 `!restoreFinished && heapRecords.isEmpty()` 时不得只拼异常组。350ms 约束的是第一屏可画。约 1 秒稳定窗只 defer **内存列表全量替换**，不 defer `refreshFeeds` / 分流 / 预向量化。
- **不选**：用 1 秒后再整表一换来补普通组。

### D4 杀掉后恢复列表模式；Debug 注入不落盘

- **选择**：`InboxTriageDataStore.homeListMode` 已有落盘；冷启动读它。杀掉前是 AI，回来就是 AI，且 D3 的完整组。Debug 注入只进进程内状态，杀进程后消失。
- **不选**：架构旧句「分流模式不硬验收」覆盖本版用户口径。

### D5 用户合并是展示/落座规则，不是再跑一遍分流

- **选择**：规则存 `InboxTriageDataStore`（或同 Graph 注册的分流店 sidecar），键为源议题目录身份 → 目标议题目录身份。`InboxTriageHeapCoordinator` 在组装可见组时解析规则（含 A→B→C 链、多源同一目标）。增量分流仍只 merge pending（mem-255）；新文章分到源目录则落到目标组。列表动效复用现有 `animateItem`。
- **不选**：点合并就全量重跑；不把自动别名并组当作用户合并。

### D6 合并对象限制

- **选择**：源只能是普通命名组。目标只能是普通命名组。禁止未分类、禁止异常组、禁止自己。目录里当前组那张卡不出「合并到这里」。允许链条与多源。取消合并：源目录在当前分流结果里仍能重建则组重新出现并移回卡片；源目录已不存在则规则删除、卡片留在当时所在组，不再变出空组。
- **不选**：并进未分类或异常组。

### D7 忽略按抽出话题名

- **选择**：身份 = 骤增组标题里抽出的话题名（与现网 `AnomalyAlertText.surgeTitle` 同源规范化）。以后任何骤增组抽出名相同则不再显示。取消忽略后，以后的骤增可以再出组；不得立刻造一条空骤增组。
- **不选**：按整段标题原文或易变签名。

### D8 组标签双按钮：扩 Unified，标题可换行

- **选择**：`UnifiedSectionLabelItem` 增加第二枚 trailing（合并在关注左；忽略在已读左）。挤不下时标题换行。禁止改冻结 dp、禁止 Screen 私有 SpaceBetween、禁止默认 Popup。
- **不选**：改 16/8/6/40/10；另起浮层。

### D9 目录底部分组用统一卡片行

- **选择**：`HeapIndexPanelContent` 最下方「合并规则」再下方「已忽略的骤增话题」。每条 `UnifiedCard` + `UnifiedCardRow` + 右置 `UnifiedCapsuleButton`（取消合并 / 取消忽略）。与点组标题同一份议题数据。文案走 DisplayCopyGateway。
- **不选**：私有 Row 摆按钮。

### D10 落盘 + 导入导出

- **选择**：规则随分流店持久化。`ExportableStore` / 配置 ZIP 增加对应键。14905 迁移声明有存储变化：覆盖安装保留已有规则；旧包无键视为空规则。导入跑与冷启动同一套 `VersionAwareMigrationEngine.runAfterConfigImport`。
- **不选**：只内存规则；不进备份。

### D11 Debug 场景对齐现网组

- **选择**：文案改为「AI 分流分组调试」。按钮注入现网异常组（至少：可跳转骤增、已读、可忽略、与普通组并存）。不再写「回资讯 Tab 看分流卡」。五钮保持 FlowRow + 8.dp。CLI `debug.anomaly*` 改到 `debug.heap.*`（或保留别名一版，目录主名必须新）。
- **不选**：继续注入 AnomalyAlert-as-tip。

### D12 CLI

- **选择**：`CliProductSurface` 生成；`CliCatalog` 只转发。至少：`home.heap.merge`、`home.heap.ignore`、`panel.heap.merge_here`、`panel.heap.cancel_merge`、`panel.heap.cancel_ignore`、调试注入。竖屏+横屏链。到达=落稳看得见。适配器禁止 `selectedTab` / `openSubPage` / `scrollToItem` / `finalizeCloseArticle`。
- **不选**：只改界面不改目录。

### D13 死代码全仓挡过关

- **选择**：零调用、错误实现、过时 Debug 分流卡文案，本版必须清完才能过关。删除前用源码守卫确认无 CLI / 测试 / 反射 / Graph 装配引用。FileSizeBudget 只许再减，禁止机械拆文件。
- **不选**：只清本需求碰到的面就宣称过关。

### D14 版本最后写

- **选择**：行为单测绿后再 bump `1.4.9.05` / `14905`，追加 `LightSpotV14905Migration`。README/UPGRADE 新开 1.4.9.05 块，写全 PNG、糊、Debug、冷启动、合并、忽略、CLI、死代码、存储与覆盖安装，禁止一句「修复与优化」。
- **不选**：先改版本再改行为。

### D15 失败 = 降视觉或丢规则

- **选择**：关玻璃、tint-only、拆回弹、改 chip 边距、窗口模糊、拉满弹窗、Screen/data 直读 AppContainer、往 Router 塞流水线，本版即失败。
- **不选**：用降画质换 350ms 或跟手。

## Risks / Trade-offs

| 风险 | 处理 |
|------|------|
| 糊连续重建 RenderEffect | 仍可按档缓存，但必须含 0 且不得跳到 0 |
| 首屏完整组 vs 350ms | sidecar 预写完整组，不在主线程算组 |
| 全仓删死代码误伤 | 守卫 + 测试 + CLI 对照表；不确定则留下并记 retrospective |
| 合并链环 | 解析时检测环，环则忽略该条规则并记日志，不得卡死组装 |

## Migration Plan

14905 **有存储变化**：

- `inbox_triage` 增加合并规则、已忽略骤增话题名。
- 配置导入导出增加这两键。
- `homeListMode` 已存在，本版不改键，只把冷启动恢复列为硬验收。
- 覆盖安装：已有分流快照保留；缺规则键当空集，不整表刷库。

## Open Questions

无。STOP_2 / STOP_3 已拍板；不要出效果图。

## 项目记忆合规

同 `proposal.md` 表。额外：mem-007 以用户「缩短到 1 秒」覆盖旧约 8 秒，且不得把窗拿去挡关联任务。

## 统一审计报告
> 分支：req/v14905-ai-triage-merge-ignore | 更新：2026-09-20T23:20:00+08:00

### 一句话结论
按已拍板细节可以实施；不出效果图；全仓清死代码仍然按「扫不完不能过关」，实现时用守卫防止误删。

### 规格真改动
16 条全部是 **ADDED**（无 MODIFIED 旧条款正文、无 REMOVED）：
CLI 命令与产品面；正文 PNG 量盒；冷启动 350ms/1秒窗；配置导入导出规则键；Debug 分组调试；AI 第一屏完整组与双按钮；合并/忽略/目录底/落盘；overlay 糊从 0 到 0；组标签第二枚 trailing；14905 存储声明。

### 阶段状态（表）
| 段 | 状态 |
|----|------|
| 问题是否清楚 | DONE（跳过再摸问题） |
| 代码健康一瞥 | DONE_WITH_CONCERNS（未跑全量构建；待办已钉禁降视觉与分层守卫） |
| 产品审查 | DONE |
| 界面文字审查 | DONE（不出图；2B-a 文字规格已在 design） |
| 视觉定稿 | 跳过（用户选不要出图） |
| 工程审查 | DONE |
| 根因 | DONE（PNG 16:9 空底、糊量化+隐藏清零、sidecar peek 切普通组，均已写进 design） |

### 你已确认的决定
安卓；会改对外表现；不要出效果图；STOP_2 全部产品口径（PNG 同一链接以后、第一屏普通组、死代码挡过关、合并限制与链条、忽略按抽出话题名、标题可换行、糊从 0 到 0、落盘+导入导出、杀进程恢复模式、350ms/1秒）。

### 待你决定
无新的方案分叉。

### 专业修改摘要
审计把「关内层不得清外层糊」补进 D2，避免叠层再踩隐藏清零。其余不改已拍板口径。FileSizeBudget 与 TDD 任务已够用。

### 明确不做（NOT in scope）
Hilt/Haze/Room、Router 新入口、改 chip 冻结边距、弹窗拉满、滚动杀进程恢复、升级清图缓存、Debug 注入落盘。

**Memory 合规：PASS**（mem-007 时长覆盖已写明；mem-002/003/004/066/090/231/255/083 均有对应任务）

**VERDICT:** 可实施

