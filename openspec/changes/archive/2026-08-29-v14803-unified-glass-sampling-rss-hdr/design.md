---
surface: android-native
req-deliver-change: v14803-unified-glass-sampling-rss-hdr
version-bump-authorized: true
visual-preview-enabled: false
---

# Design: v14803-unified-glass-sampling-rss-hdr

## Context

探索确认：Scaffold 已有全页源 A，但每 Screen 仍建 `listBackdrop`(C)+`menuSampleBackdrop`(D)；`GlassSampleSession` 仅单测；Menu 无触发分流；Panel/Dialog 无低于顶栏死拦截。STOP_1：内 overlay glass-on-glass 允许；筛选 Menu 算顶栏；RSS Sidecar。STOP_2：B/C 均纳入 Session；P0–P3 全量；MenuSampleOrigin API；Tag 长按 spec；perf 基线 defer manual-qa。

## Goals / Non-Goals

**Goals:**

1. 单一 Page 源 + TopBar portal + MenuSampleOrigin 分流（B/C 经 Session）。
2. Dialog/Panel 打开全页捕获 + 布局 dead intercept。
3. 播客/标签 tint-only profile（非按压 tint-only）。
4. RSS P0–P3：Policy + Sidecar + 解析 + 抓取 + 探测脚本。
5. 版本 1.4.8.03；ANR 四件套 + GlassSample/Menu 回归绿。

**Non-Goals:**

- 改 chip 边距铁律（mem-004）。
- 顶栏 glass hold/降采样/按压 tint-only（mem-076）。
- 关 Haze 或 Haze 冒充 C（mem-003）。
- 强制 Systrace 基线（defer manual-qa）。
- 改 Dialog 宽度/fullbleed 策略（mem-077）。

## Decisions

### D1 — 全页源 + TopBar Portal

- **选择**：`AdaptiveScaffold` 注册唯一 `LocalPageContentBackdrop`/`LocalPageContentHazeState`；`LayerBackdropFloatingChromePortal(KeyTopBar)` 承载 `UnifiedTopBar`+筛选行；deprecate `TopBarFrostedBackdropHost` 双 Backdrop。
- **理由**：消除每页重复录制；与底栏/回顶/Rail 同源。
- **备选**：仅合并 Menu 源 — 否决（探索根因含双 Backdrop）。

### D2 — GlassSampleSession 生产接入

- **选择**：`GlassSampleBridge.resolve(role)` 为唯一生产入口；B 走 Haze 角色、C 走 Backdrop 角色；删 `LiquidGlassBackdrop` 散落 resolve 旁路。
- **角色扩展**：`Page`、`TopBarChrome`、`MenuFromTopBar`、`MenuFromPage`、`OverlayExport`、`TintOnlyChrome`。
- **理由**：mem-099/118 must-fix。

### D3 — MenuSampleOrigin API

- **选择**：`UnifiedMenu(menuSampleOrigin: MenuSampleOrigin)` 显式参数；默认 `FromPage`；TopBar/FilterRow call site 传 `FromTopBar`；二级继承一级 origin。
- **Tag 长按**：`FromPage`（STOP_2 d-6）。
- **理由**：禁启发式误判（mem-049 仍须全站单管线）。

### D4 — Dialog/Panel 捕获与 dead intercept

- **选择**：打开时 `resolveDialogPageBackdropCapture`/`resolvePanelLiquidGlassBackdrop` 仅 Page/Foreground；内 chrome 用 `OverlayExport` 角色 glass-on-glass。
- **Dead intercept**：Panel/Dialog 根 `Modifier.offset/y` 或 `padding(top)` 保证 `top >= shell.measuredTopBarHeight`；横屏 `x >= LocalLeftPaneSplitPx`；单测读 window bounds。
- **理由**：mem-080 布局非 blur；mem-095 禁自采。

### D5 — Tint-only profiles（非按压 tint-only）

- **选择**：`UnifiedChromeProfile.PodcastTransport`、`DenseTag`：`useFrostedChrome=false`；保留 scrim、`UnifiedInteractiveChrome` 形变、Solution C token。
- **Tag 未选中**：`secondaryContainer` 提高 alpha + 可选 1dp border token。
- **理由**：用户「不采样保留质感」≠ mem-076 按压 tint-only。

### D6 — RSS 管线

- **P0**：`ArticleMediaUrlPolicy.rewrite(url, host)` 于 normalizer 后、Coil 前。
- **P1 Sidecar**：`ArticleMediaSidecarStore` key=(articleLink, imageUrl) → hints/pairedVideoUrl。
- **P2**：`LivePhotoPairedAssetResolver` + `LivePhotoOriginalBytes` fetchUrl 直拉。
- **P3**：`scripts/audit-rss-media-urls.sh` per-host 报告。

## 视觉预览规格

本 change **跳过** mockup 审阅（架构/性能为主；局部 Tag 底色可在 manual-qa 验收）。`visual-preview-enabled: false`。

## Risks / Mitigations

| 风险 | 缓解 |
|------|------|
| 顶栏 portal 横屏回归 | MenuSplitPane + TopBarPortal 单测 |
| Session 迁移漏网 | 源码守卫 + GlassSampleBridgeContractTest |
| RSS URL 改写 404 | fixture + 失败回退原 URL |
| PodcastFullScreen 去 host | 横屏 embedded 人工 QA |

## 项目记忆合规

见 proposal §项目记忆合规；Phase 5 触禁区 task 须 STOP 或用户 override。

## Migration Plan

1. Session + 守卫 RED
2. Scaffold portal + deprecate 双 Backdrop
3. Menu origin + Dialog/Panel intercept
4. Tint profiles
5. RSS P0→P3 波次
6. 删 dead resolve + 文档

## Open Questions

无（STOP_1/2 已锁）。

## 代码健康基线

- 分支：`feature/v14803-unified-glass-sampling-rss-hdr`；工作区仅 OpenSpec 产物未提交
- GlassSample/Menu 既有单测：**GREEN**（audit 抽样）
- 风险：TopBar portal 触达全 Tab Screen；RSS P0–P3 与 glass 同版交付面大

## 测试覆盖图

| 区域 | RED 守卫 | GREEN 验收 | manual-qa |
|------|----------|------------|-----------|
| Session/Portal | GlassSampleBridgeContract + 源码守卫 | resolve 等价 legacy | 列表滑动 |
| Menu origin | MenuSampleOrigin 缺参编译/守卫 | MenuSplitPane + origin 单测 | 顶栏/设置 Menu |
| Dead zone | DialogPanelDeadZoneTest | layout clamp | 横屏 split |
| Tint profiles | Profile 守卫 | Podcast/Tag 无 live blur | 播客/标签 |
| RSS P0 | URL fixture | policy rewrite | 正文图 |
| RSS P1–P3 | Sidecar/parser/resolver | mock HTML + audit script | 样本页 |

## 统一审计报告

> 分支：feature/v14803-unified-glass-sampling-rss-hdr | 更新：2026-08-27

### 一句话结论

计划可实施；范围大但 task/spec 已对齐 STOP 决策；Phase 5 须严格 TDD 顺序（Task 2 RED 先于 Task 3 GREEN），PodcastFullScreen 去独立 host 已补入 Task 3.3。

### 阶段状态

| 阶段 | 结果 |
|------|------|
| 0B health | 抽样单测绿；范围触达 15+ 核心文件 |
| 1 CEO | 三大主题边界清晰；RSS P0–P3 与用户/STOP_2 一致 |
| 2B-b | **跳过**（visual-review-no） |
| 3 eng | 测试图覆盖；Task 3.3 Podcast host 已补 |

### 你已确认的决定

- visual-review-no；android-native；B/C Session；MenuSampleOrigin；dead intercept；RSS P0–P3 全量；perf defer manual-qa

### 待你决定（STOP_4 Ask）

- stop4-d-1：三大主题是否 accept 同版交付（或 accept-concern 分 PR 顺序）
- stop4-gate：prep-apply / revise-audit

### 专业修改摘要

- tasks.md：补 Task 3.3 PodcastFullScreen 去独立 host；视觉定稿文案锁定
- design.md：增测试覆盖图 + 本报告

### 明确不做（NOT in scope）

- chip 边距改动；Systrace 强制基线；Haze 冒充 C；按压 tint-only；视频 HDR 角标

**Memory 合规：PASS**（mem-076/118/099/095/004/080/049/170/104 均在 proposal/tasks 显式）

**VERDICT:** 可实施（DONE_WITH_CONCERNS — 范围大，依赖 Task 2 守卫先行）
