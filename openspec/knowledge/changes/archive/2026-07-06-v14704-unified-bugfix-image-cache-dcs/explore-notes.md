---
type: Explore Notes
title: Explore — v14704-unified-bugfix-image-cache-dcs
description: Phase 1 探索结论（req-to-deliver）；三 plan 合并 scope 验证。
tags: [req-to-deliver, explore, phase-1]
timestamp: 2026-07-06T12:10:00+08:00
change: v14704-unified-bugfix-image-cache-dcs
---

# Explore — v14704-unified-bugfix-image-cache-dcs

**版本**：1.4.7.04 · **surface**：android-native · **输入**：桌面 3 份 plan（6 BUG / 图片缓存 / DCS）

## graphify

- `graphify_bootstrap`: **exists**（跳过 bootstrap）
- **query 1**（ImageCacheRepository）：38 nodes — `DataStoreImageCacheRepository` / `AppContainer` / `scheduleImageCachePersist`
- **query 2**（FrostedChrome/UnifiedMenu/Panel）：270 nodes — `FrostedChrome.kt`、`UnifiedMenu.kt`、`UnifiedPanel.kt`、`ArticleScreen`、`LightSpotApp`
- **query 3**（DCS）：48 nodes — `DisplayCopyFormatter`、`ArticleHelper.resolveDisplayBlocksForUi`、`DisplayTextKind`

## investigator

- **skipped** — 用户 3 份 plan 已含文件路径与行号；本轮为 **spot-validate + 冲突识别**（用户要求：发现冲突先 Ask 流程决策），非大仓盲扫。

## 三 plan 与现状对照（spot-validate）

### A. 统一组件 6 BUG

| # | plan 要点 | 现状核对 | 状态 |
|---|-----------|----------|------|
| 1 | 关注主题页补 OverlayProvider/Layer | `MainActivity.kt:487` 已有 `UnifiedMenuOverlayProvider`；`:1734` 已有 `UnifiedMenuOverlayLayer` 包裹全 App。`TopicClassificationScreen` 使用 `TopicTagChipWithMenuGrid` + `UnifiedMenu` | **待确认**：根级 overlay 已存在，BUG 是否仍复现或 plan 过时 |
| 2 | `resolveMenuChromeHazeSnapshot` 优先 `LocalPageContentHazeState` | 当前 `:219-226` **先** `LocalTopBarHazeState`，**未**读 PageContent | **plan 仍有效** |
| 3 | 二级菜单 dismiss 重置 submenuExpanded | `UnifiedMenu.kt` 有 `submenuSlot`；dismiss 路径需对照 plan 是否已部分修复（v14703 mem-055 二级菜单多轮迭代） | **待 Phase 5 精查** |
| 4 | overlay 内 `resolveVerticalScrollFadeHazeState` 回落 frosted/pageContent | 当前 `:271-276` overlay host **仅** `LocalOverlayHazeState`，无回落链 | **plan 仍有效** |
| 5 | Panel 短内容不顶 0.75 | `UnifiedPanel.kt` 默认 `maxHeightFraction=0.75f`；`TagSelectionPanelMaxHeightFraction=0.75f` | **plan 仍有效** |
| 6 | `UnifiedPanelSheetShape` 底角跟随系统 | 待改 `UnifiedGlassSurface.kt` | **plan 仍有效**（未 spot 读行） |

### B. 统一图片缓存

| 项 | 现状 | plan 差距 |
|----|------|-----------|
| Repository API | `get/set/exists/clear`；**无** `delete`、**无** binary stream | plan 需扩展 |
| Resolver/Writer/Pruner | **不存在** | 新建 |
| Feed 封面 | `FeedCoverImageCacheKeys` 仍双 Referer 键；`CoilCacheCleaner` 仍双键 | plan 要单键 + 删 Referer 变体 |
| 正文/GIF query | `UnifiedImage`/`ArticleBodyImage` 路径 plan 称 query 关闭 / GIF persist 关闭 | 与 mem-005/mem-031 对齐需大改 |
| OpenSpec | `openspec/specs/image-cache-repository/spec.md` 已有封面场景；**无**正文/GIF/全屏 delta | plan 含 openspec-spec task |

### C. Display Copy System (DCS)

| 项 | 现状 | plan 差距 |
|----|------|-----------|
| Gateway/Coalescer | **不存在** | 新建 `util/display/*` |
| 格式化入口 | `DisplayCopyFormatter` + 散落 `displayCopyForUi`（Unified/Article 多处） | 收编至 Gateway |
| 文章块 | `ArticleHelper.resolveDisplayBlocksForUi` 私有 suspend | plan 删除并改 Gateway |
| OpenSpec | **无** `display-copy-system` capability | plan Phase 0 新建 spec |
| 富文本 | `ArticleInlineTypography` emoji 规则与 Formatter CJK **分层** | plan 合并至 Coalescer |

## 交叉冲突（须流程决策）

```text
                    ┌─ 6 BUG (FrostedChrome/Panel/Menu)
                    │
v14704 change ──────┼─ Image Cache (NativeArticleRenderer/UnifiedImage/ArticleBodyImage)
                    │
                    └─ DCS (NativeArticleRenderer/ArticleTitle/Paragraph/RichSpanText)
                              │
                              └──► NativeArticleRenderer + ArticleScreen 三向重叠
```

1. **文章渲染三向重叠**：图片缓存与 DCS 均改 `NativeArticleRenderer`、`ArticleScreen`、正文块路径 — **实施顺序**影响 Phase 5 task 编排。
2. **BUG#2 vs mem-055**：mem-055 记「pageContentHaze Screen 策略在 SubcomposeLayout 内不 blur」；BUG#2 要求菜单 Haze **优先 PageContent** — 二级菜单/Subcompose 场景可能仍踩坑，需 Critic/Propose 明确验收边界。
3. **BUG#1 可能过时**：MainActivity 根级 overlay 已挂载；若用户仍复现长按菜单失败，根因可能非「缺 Provider」而是 anchor/pane（mem-055 类问题）。
4. **scope 体量**：三 plan 合计 ~30+ task，单 change 1.4.7.04 风险高；是否 Phase 3 拆 wave 或 task 分优先级需决策。
5. **DCS Phase 0 spec + rules**：会改 `code-standards.mdc` / `unified-components.mdc` — 与 6 BUG 的 unified 铁律同一轮 rule 变更需协调。

## 历史记忆核对

| mem | 与本需求 | 核对 |
|-----|----------|------|
| mem-001/051 | Panel/Dialog 渐隐 frosted 单管线 | **已核对** — BUG#4 改 FrostedChrome 单点，符合 |
| mem-003/039/040 | liquid-glass / LocalLiquidGlassEnabled | **已核对** — BUG#2/#4 不改开关架构 |
| mem-004 | chip 边距铁律 | **已核对** — 6 BUG plan 未改 padding |
| mem-005/008 | Repository 权威 / 封面双轨 | **已核对** — 图片缓存 plan 直接对齐 |
| mem-031/002 | 正文 ImageBlock 统一入口 / GIF crossfade | **已核对** — 图片缓存须保持 ArticleImageBlockContent 单入口 |
| mem-049/055 | UnifiedMenu  systemic / 二级菜单 pane | **已核对** — BUG#1/#3 须 systemic；#2 与 mem-055 冲突 **待确认** |
| mem-056/057 | 单测同步 / 必读 mem-055 | **已核对** — 6 BUG 含 6 单测；Phase 5 铁律 |
| mem-042 | 禁止私自 HEAD 还原 | **已核对** — 探索未用 HEAD 对照 |
| mem-020~033 等 AI/Feed | 非本 change 主路径 | **不适用** |

## 需求分析报告：v14704 三合一

### 1. 问题定义

- **核心**：1.4.7.04 交付统一组件回归修复、图片缓存五能力、DCS 排版架构三套能力，提升 UI 一致性、离线图片可靠性与正文/Feed 文案显示质量。
- **来源**：桌面 3 份已审计 plan + 用户指定版本号。
- **紧迫性**：6 BUG 影响全 TAB Menu/Panel；图片缓存缺口影响离线/清理；DCS 解决文章排版分裂。

### 2. 利益相关方

| 角色 | 诉求 | 影响 |
|------|------|------|
| 终端用户 | 菜单/面板/渐隐/排版/缓存可靠 | 直接体验 |
| 开发 | 单点 FrostedChrome/Gateway/Repository，减分叉 | 维护成本 |
| QA | installDebug + 全 TAB 回归 + 单测 | Phase 6 工作量大 |

### 3. 约束

- 版本 **1.4.7.04** 已授权 bump
- Mobile：仅 debug 包 + manual-qa
- mem-004 chip 边距、mem-055 二级菜单、mem-056 单测纪律
- 1 change = 1 OpenSpec（req-to-deliver 铁律）

### 4. 风险

| 风险 | 可能 | 影响 | 缓解 |
|------|------|------|------|
| 三 plan 同 change 超 scope | 高 | Phase 5/6 延期 | Phase 3 task 分 wave / 优先级 |
| NativeArticleRenderer 双改冲突 | 中 | 合并冲突/回归 | 定顺序：BUG frosted → 图片 cache → DCS 或 DCS 先 Gateway 后 cache |
| BUG#2 PageContent vs mem-055 | 中 | 菜单 blur 仍失败 | Critic 列验收场景；保留回退链 |
| BUG#1 plan 过时 | 中 | 无效改动 | STOP_1 确认是否仍复现 |
| Referer 单键迁移 | 中 | 旧缓存 miss | 迁移/一次性 prune 策略 |

### 5. 建议方向（产品策略，非技术）

1. **单版本全交付**：用户一次拿 1.4.7.04 全能力 — 体验完整，风险集中。
2. **同 change 分 wave task**：OpenSpec 一个 change，tasks 分 P0(6 BUG) → P1(图片) → P2(DCS Phase0-1) — 可 Phase 6 分次验收。
3. **缩小 1.4.7.04**：仅 6 BUG + 图片缓存，DCS 延至 1.4.7.05 — 降风险（须用户授权砍 scope）。

### 6. 待确认问题

- BUG#1 在 v14703 根 overlay 下是否仍复现？
- 三 plan 实施顺序（BUG → 图片 → DCS 是否接受）？
- 1.4.7.04 是否必须三 plan 全进，还是可砍 DCS？
- BUG#2 PageContent 优先在播客/设置 Subcompose 场景的验收标准？

## caveman lite（查阅包）

**一句话**：三 plan 与代码 spot-validate 完成；6 BUG 中 #2/#4/#5 明确待修，#1 可能过时；图片/DCS  largely greenfield；**NativeArticleRenderer 三向重叠**须决策顺序与 scope。

**核心模块**：`FrostedChrome.kt` · `UnifiedMenu.kt` · `UnifiedPanel.kt` · `ImageCacheRepository.kt` · `DisplayCopyFormatter.kt` · `ArticleHelper.kt` · `NativeArticleRenderer.kt`

**未决**：scope _wave · BUG#1 有效性 · 实施顺序 · BUG#2/mem-055

---

## 补充探索（revise-explore · STOP_1 第二轮）

### STOP_1 已决（用户 Ask 2026-07-06）

| id | 值 |
|----|-----|
| stop1-d-scope | **all-three-in** |
| stop1-d-order | **order-bug-image-dcs** |
| stop1-d-bug1 | **still-repro-bug1** |
| stop1-d-bug2-mem055 | **未决** |
| stop1-surface | **mobile-native** |
| stop1-gate | **revise-explore** |

### BUG#1 深化（仍复现 · 修正根因假设）

根级已有 Provider+Layer；**不是**缺挂载。修正方向：Pager/LazyColumn 锚点 publish、settings 子页坐标、logcat UniMenuFix。**禁止**重复 Screen 级 Provider（mem-049）。

### BUG#2 大白话

菜单毛玻璃只糊正文、不含顶栏/筛选 → 因先采 TopBar Haze（source 仅正文）。plan 改先采整屏 PageContent + 回退。mem-055：分屏 Subcompose 偶发 PageContent 不 blur → 须保留回退 + 分屏验收。

| id | 人话 |
|----|------|
| accept-with-fallback-qa | 优先整屏采样，不行再回退；分屏单独测（推荐） |
| revert-bug2-to-topbar-first | 不改，播客菜单问题留着 |
| defer-to-critic | Phase 2 再定 |

---

## BUG#1 logcat 调查（2026-07-06 · 用户真机复现）

**复现步骤**：设置 → 关注主题 → 标签长按（失败）；顶栏 ⋮ 更多（成功）  
**包**：`com.xmankevin.lightspot.debug` · `1.4.7.03-debug` · pid=705

### 日志证据（`bug1-logcat.txt`）

| 时间 | 事件 |
|------|------|
| 12:33:11.069 | `publish owner=@5e7d4f anchor=IntRect(2377,114–2484,221) align=TopEnd` → **顶栏 ⋮ 菜单** |
| 12:33:11.089 | `OverlaySurface` 绘制成功 |
| 12:33:11.812 | `markExpanded(false) anchorZero=false` → 顶栏菜单关闭 |
| （全程） | **无任何** 标签长按对应的 `publish` / `markExpanded(anchorZero=true)` |

### 根因结论（修正 plan）

1. **排除**：缺 `UnifiedMenuOverlayProvider/Layer` — 同页顶栏菜单 publish+绘制正常，overlay 管线 OK。  
2. **排除**：`overlayState==null` silent return — 顶栏 UnifiedMenu 同树可用。  
3. **锁定**：标签长按 **未到达** `UnifiedMenu.publish()` — 问题在 **手势/状态链上游**：
   - `UnifiedTag.onLongClick` → `longPressedTag` 未触发或未保持；或
   - `TagChipWithMenu` 内条件挂载 `UnifiedMenu(expanded=true)` 未发生（日志侧证：无第二 owner publish）。
4. **高嫌疑**：`TopicTagChipWithMenuGrid` 位于 **LazyColumn + UnifiedHorizontalPager + InteractiveChipPressPopup** 嵌套滚动/Popup 层，长按被滚动或按压缩放时序吞掉（对比：顶栏 `UnifiedMenu` **常驻 composition** + `expanded` 切换）。

### Phase 5 修点建议（写入 propose，非「补 Provider」）

- 对齐顶栏模式：**常驻** `UnifiedMenu` + `expanded=(longPressedTag==tag)`，避免条件首帧 compose。  
- 审查 `interactiveChipTapGestures` 在 LazyColumn/Pager 内 `onLongPress` 是否触发；必要时 tag 行长按走 `pointerInput` + `detectTapGestures` 或 defer long press to parent。  
- 复验 log：`publish owner=… align=TopStart`（标签菜单预期）+ 菜单 popup 窗口 VRI。

**state**：`bug1_investigation: root-cause-gesture-chain`
