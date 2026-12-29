---
type: Explore Notes
title: Explore — article-content-video-fix
description: Phase 1 探索结论（req-to-deliver）。
tags: [req-to-deliver, explore, phase-1]
timestamp: 2026-06-30T13:30:00+08:00
change: article-content-video-fix
---

# Explore — article-content-video-fix

## 历史记忆核对

| memory | 条目 | 核对 |
|--------|------|------|
| mem-004 | chip 边距铁律 | **已核对** — 本次不改顶栏/chip padding |
| mem-002 | GIF crossfade | **已核对** — 正文/封面图沿用 UnifiedImage/UnifiedAnimatedImage |
| mem-005 | 图片缓存以 Repository 为准 | **已核对** — 视频封面走 ArticleVideoCoverCacheHelper + Coil sidecar |
| mem-012 | 视频外跳返回后首页筛选 | **待确认** — VideoPlatformLauncher 改 Intent 后需 Phase 6 回归 |
| mem-014 | 来源筛选 + 腾讯视频封面 | **已核对** — 腾讯封面已有；本 change 扩优酷/爱奇艺 |
| 其余 AI/Feed 条目 | — | **不适用** |

## graphify

- `graphify_bootstrap`: **exists**（`graphify-out/graph.json` 已存在，跳过 bootstrap）
- **query 摘要**：从 `ArticleContentParser`、`VideoSourceResolver`、`VideoBlockView` BFS 收敛到资讯正文双流水线：`Parser → ArticleBlock → NativeArticleRenderer/ArticleBlockList`；视频支路 `VideoBlock → VideoBlockView → VideoSourceResolver → VideoPlayerActivity / VideoProviderCoverFetcher`；入口页 `ArticleScreen`。

## investigator

- **skipped** — 用户已提供 plan + 4 组截图根因；模块边界 ≤10 个明确路径；非大仓盲探场景。

## 需求范围（来自 plan + 用户授权）

### 正文排版（4 项）

1. ifanr 早报：摘要 emoji/图标与标题分行 → 合并为同行
2. ifanr 正文：小节标题 + figure 图缺失 → 容器选择器 + h 启发式 + lazy 图
3. IT之家：「相关阅读」链接被 `related` 过滤 → 正文内白名单
4. 钛媒体：头图 120dp 行内 → hero ImageBlock 提升

### 视频（2 项）

5. 全平台：`UnifiedCapsuleButton` App 优先 deep link，未安装回退浏览器
6. 优酷/爱奇艺：Resolver + WebView 播放 + 封面 + iframe 白名单

### 版本

- 用户明示：**1.4.6.21**（当前 `1.4.6.20` / `versionCode 14620` → `14621`）
- 记录于 state `version_bump_authorized: true`

## 架构与改动面（ASCII）

```
RSS/HTML ──► ArticleContentParser ──► ArticleBlock[] ──► ArticleBlockList
                    │                                      └── NativeArticleRenderer
                    └── parseIframeAsVideo ──► VideoBlock ──► VideoBlockView
                                                      │
                    VideoSourceResolver ◄─────────────┤
                         │                            ├── UnifiedCapsuleButton
                         ├── VideoProviderCoverFetcher  └── VideoPlayerActivity
                         └── VideoPlatformLauncher (NEW)
```

**主改文件**（≤12）：

| 层 | 文件 |
|----|------|
| 解析 | `ArticleContentParser.kt`, `ArticleContentQualityGate.kt` |
| 引擎 | `ArticleContentEngine.kt`（cache v4→5） |
| 视频数据 | `VideoSource.kt`, `VideoSourceResolver.kt`, `VideoPlatformLauncher.kt` (new) |
| 视频封面 | `VideoProviderCoverFetcher.kt` |
| UI | `NativeArticleRenderer.kt`, `VideoBlockView.kt`, `VideoPlayerActivity.kt`, `ArticleScreen.kt` |

## 需求分析报告：资讯正文与视频外链修复

### 1. 问题定义

资讯内容页与浏览器原文在排版（标题/图/相关阅读）和视频外链体验上存在系统性差距；用户期望在 App 内阅读体验对齐原文，视频一键进已安装平台 App。

### 2. 利益相关方

| 角色 | 诉求 | 影响 |
|------|------|------|
| 阅读用户 | 正文排版 faithful、视频少跳浏览器 | 留存与阅读时长 |
| 开发 | 扩展现有 Parser/VideoSource，不新栈 | 维护成本可控 |
| 产品 | 不牺牲 chip/Unified 规范 | 视觉一致性 |

### 3. 约束

- 禁止 WebView 整页正文 / Readability
- chip 边距铁律（mem-004）
- 仅 installDebug + manual-qa；禁 androidTest
- 版本 **1.4.6.21** 用户已授权

### 4. 风险

| 风险 | 可能 | 影响 | 应对 |
|------|------|------|------|
| 标题启发式误提升 | 中 | 列表项变标题 | 长度/上下文安全阀 + 单测 |
| deep link 随 App 版本失效 | 中 | 落浏览器 | 单测 URI + 真机矩阵 |
| block cache v5 重解析 | 低 | 首次打开略慢 | 自然失效，不批量迁移 |
| 视频外跳回归 mem-012 | 中 | 首页筛选错乱 | Phase 6 manual-qa |

### 5. 建议方向

**方向 A（推荐）**：扩展现有 `ArticleContentParser` + `VideoSourceResolver` + 新增 `VideoPlatformLauncher` — 与 plan 一致，改动面清晰。

**方向 B**：正文 WebView 降级 — 否决（plan NOT in scope）。

**方向 C**：仅站点白名单硬编码 — 否决（不够通用，与用户「系统性」要求冲突）。

### 6. 待确认问题

Phase 2 critic 决策已闭合（见下「STOP_2 决策」）。

## STOP_2 决策（2026-06-30）

| ID | 决策 | 落地要求 |
|----|------|----------|
| stop2-d-1 | accept-risk | Phase 5 用离线 HTML fixture 验证 ifanr 早报 DOM |
| stop2-d-2 | accept-risk | 优酷/爱奇艺 WebView 禁嵌时：**封面 + 下方 App/浏览器按钮**即验收；内嵌为 best-effort（与现有 B 站/腾讯同层） |
| stop2-d-3 | **must-fix-smooth** | **禁止** RSS→全文 / cache v5 替换时的块列表突变闪变；全文就绪前保持当前块或做平滑过渡（如内容区 crossfade / 延后 swap） |
| stop2-d-4 | must-fix-before-propose | manual-qa 强制真机：装/不装 B站、优酷、爱奇艺、腾讯 |
| stop2-d-5 | must-fix-before-propose | mem-012：视频外跳返回后首页来源筛选回归，Phase 6 必测 |

### stop2-d-2 说明（WebView 内嵌）

现有视频块：**点封面** → `VideoPlayerActivity` 内 **WebView** 加载官方 embed（B站/YouTube/腾讯等），非系统浏览器；**下方胶囊钮** → 外链（本 change 改为 App deep link 优先）。优酷/爱奇艺沿用该架构；WebView 失败不阻塞发版。

### stop2-d-3 平滑过渡（design 必写）

- `ArticleContentEngine.mergeAndPersistFullText` / `ArticleScreen` 块状态：**禁止**一次性 `blocks = newBlocks` 硬切
- 允许：全文解析完成后 crossfade；或 merge 完成前继续展示 RSS 预览块
- cache v5 失效重解析：同文章再次打开应直接磁盘全文，无二次闪变

## OpenSpec change

- **name**: `article-content-video-fix`
- **changeRoot**: `openspec/changes/article-content-video-fix`
- **capability 候选**: 新建 `article-content-rendering` 或扩展现有 feed/article 相关 spec（Phase 3 定）

## caveman 查阅包 lite

一句话：修资讯正文 Jsoup 解析 + 视频 App 优先打开，加优酷/爱奇艺全链路，版本 1.4.6.21。

核心：Parser 边界/标题/图；VideoPlatformLauncher；YoukuEmbed/IqiyiEmbed。

graphify：exists；Parser/VideoBlockView 双流水线已定位。

surface：**mobile-native**（Android LightSpot）。

未决：无（Phase 3 再定 capability spec 名）。
