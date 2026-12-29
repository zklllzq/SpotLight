---
surface: android-native
req-deliver-change: article-content-video-fix
version-bump-authorized: true
version-target: 1.4.6.21
version-code-target: 14621
visual-preview-enabled: false
---

## Context

LightSpot 资讯正文流水线：`RSS/HTML → ArticleContentParser → ArticleBlock[] → ArticleBlockList/NativeArticleRenderer`。视频支路：`VideoBlock → VideoBlockView → VideoSourceResolver → VideoPlayerActivity(WebView/ExoPlayer)`；外链目前统一 `ACTION_VIEW`。

用户反馈 4 组正文排版差异 + 2 组视频体验缺口；plan 与 explore-notes 已映射根因。STOP_2 决策：WebView 内嵌 best-effort；**must-fix-smooth** 禁止全文 merge 闪变。

## Goals / Non-Goals

**Goals:**

- 正文 faithful：ifanr 摘要同行、小节标题/figure 图、IT之家相关阅读链接、钛媒体头图全宽
- 视频：App 优先 deep link；优酷/爱奇艺解析+封面+播放路径与 B 站/腾讯同层
- 全文就绪时平滑替换块列表，无突变闪变
- 发版 **1.4.6.21** / **14621**

**Non-Goals:**

- WebView 整页正文 / Readability
- chip 边距 / UnifiedTopBar 冻结数值改动
- 优酷/爱奇艺 DRM/会员破解
- androidTest / 全库历史文章强制重抓

## Decisions

### D1 — 扩 Parser，不新栈

**选择**：在 `ArticleContentParser` 增启发式与白名单。  
**备选**：WebView 正文 — 否决（plan NOT in scope）。

### D2 — 相关阅读白名单

`isEditorialRelatedReadingSection`：正文容器内、前一兄弟为「相关阅读/延伸阅读」时，跳过 `related`/`recommend` 关键词过滤；侧栏 `aside/widget` 仍滤。

### D3 — 标题启发式

`tryPromoteToHeadingBlock`：独立短 `strong` 行 / 类名含 title|heading；安全阀：quote/list 内不提升、连续提升间隔。

### D4 — 全文 merge 平滑（stop2-d-3）

**选择**：`ArticleScreen` / `rememberArticleBlocksState` 层 — 全文 blocks 就绪后通过 `UnifiedAnimatedVisibility` 或 crossfade 切换；merge 完成前**保持**当前 RSS 预览块可见。  
**禁止**：`blocks = newBlocks` 无过渡的一帧硬切。

### D5 — VideoPlatformLauncher

表驱动：`VideoSource → List<Intent(app)>` + `browserUrl`；`resolveActivity` 首个可用即启动；失败回退浏览器。

### D6 — 优酷/爱奇艺 Embed

`YoukuEmbed` / `IqiyiEmbed` + Resolver 正则；`VideoPlayerActivity` WebView embed + Referer；禁嵌时降级 Launcher。

### D7 — cache v5

`ARTICLE_BLOCK_CACHE_VERSION = 5`；结构变更自然失效；再次打开应直接磁盘全文，无二次闪变。

## Risks / Trade-offs

| 风险 | 缓解 |
|------|------|
| 标题启发式误提升 | 长度/上下文安全阀 + 单测 |
| deep link 随 App 版本失效 | URI 单测 + manual-qa 真机矩阵（装/不装） |
| WebView 优酷/爱奇艺禁嵌 | accept-risk：封面+按钮过关 |
| mem-012 筛选回归 | Phase 6 manual-qa 必测 |

## Migration Plan

- 发版后用户首次打开文章可能触发 v5 重解析（一次）；同会话 merge 须平滑
- 无服务端迁移

## Open Questions

- （无 — Phase 5 前若 fixture 与真实 DOM 不符再 append memory-candidates）

## 测试覆盖图

| 模块 | 单测 | Manual QA |
|------|------|-----------|
| Parser 相关阅读/标题/hero/ifanr merge | `ArticleContentParser*` fixture ×4 站点 | ifanr×2、ithome、tmtpost URL |
| QualityGate + cache v5 | 随 Parser 测试 | 清缓存后重开 |
| 全文 merge 平滑 | checklist / 可选 UI 测试 | 弱网长文无闪变 |
| VideoPlatformLauncher | `VideoPlatformLauncherTest` | B站/优酷/爱奇艺/腾讯 装/不装 |
| Youku/Iqiyi Resolver + Cover | `VideoSourceResolver*` + `VideoProviderCoverFetcher*` | 优酷/爱奇艺块 + mem-014 腾讯封面 |
| mem-012 筛选回归 | — | 外跳返回→全部来源 |

## 根因与验证计划

| 现象 | 代码锚点 | 验证 |
|------|----------|------|
| IT之家相关阅读空链 | `isProbablyNonContentContainer` 含 `related` 关键词整段丢弃 | fixture + 969/499 URL |
| 钛媒体头图 120dp | `RichSpanText` 行内图固定 120.dp | tmtpost fixture + 8043821 |
| 全文 merge 闪变 | `rememberArticleBlocksState` L1060 直接赋值 | manual 弱网 + UnifiedAnimatedVisibility |
| 视频一律浏览器 | `ArticleScreen` L2209/2220 `ACTION_VIEW` | Launcher 单测 + 真机矩阵 |

## 统一审计报告

> 分支：main | 更新：2026-06-30T14:30:00+08:00

### 一句话结论

Plan 与现有 ArticleBlock/VideoSource 双流水线对齐，根因已锚定到具体代码行；TDD 任务顺序合理，memory 合规 PASS；**可实施**。

### 阶段状态

| 阶段 | 状态 | 说明 |
|------|------|------|
| 0A office-hours | SKIP | 问题与方案已在 STOP_1/2 闭合 |
| 0B health | SKIP | health 脚本不可用；不影响本 change 范围 |
| 1 CEO | DONE | 范围清晰，NOT in scope 明确 |
| 2A/2B 视觉 | SKIP | `visual-preview-enabled: false` |
| 3 eng-review | DONE_WITH_CONCERNS | 见下方 Concerns |
| 4 investigate | DONE | 根因表已写入 |

### 你已确认的决定

- stop2-d-3 must-fix-smooth：禁止 RSS→全文硬切
- stop2-d-4/5：manual-qa 真机矩阵 + mem-012/014
- stop3-gate：next-audit
- 版本 1.4.6.21 / 14621 已授权

### 待你决定

- （无）

### 专业修改摘要

1. **tasks.md §2.3** 实施时须改 `rememberArticleBlocksState` 两处赋值路径（磁盘 resolve L1039 与 fullFetch merge L1060），避免只修 merge 漏掉首次 resolve 闪变。
2. **tasks.md §3.2** `VideoPlatformLauncher` 须同时替换 `ArticleScreen.onOpenExternalUrl` 与 `VideoBlockView` 回调，勿只改一处。
3. **Parser fixture** 建议从真实 HTML snapshot 抽取（非手工编造 DOM），降低 Phase 5 与真机 DOM 漂移风险。

### 明确不做（NOT in scope）

WebView 整页正文、Readability、chip 边距改动、DRM 破解、androidTest

**Memory 合规：PASS**（mem-004 未触碰；mem-005 封面 sidecar 沿用；mem-012/014 已列入 manual-qa）

**VERDICT:** 可实施
