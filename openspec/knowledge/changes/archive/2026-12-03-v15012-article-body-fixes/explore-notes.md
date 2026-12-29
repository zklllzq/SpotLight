---
type: Explore Notes
title: Explore — v15012-article-body-fixes
description: Phase 1 探索结论（req-to-deliver）。续跑既有 Cursor plan 与调试会话根因，核对代码锚点与记忆。
tags: [req-to-deliver, explore, phase-1]
timestamp: 2026-12-01T15:51:14Z
change: v15012-article-body-fixes
---

# Explore — v15012-article-body-fixes

## 元数据

- `investigator: skipped` — 本环境无 `cavecrew-investigator` 子代理类型；graphify 已定位正文块/摘要/视频入口，既有 Cursor plan 已点名模块；主线程核对锚点即可。
- `graphify_bootstrap: exists` — `graphify-out/graph.json` 已存在；已 `graphify query`（起点含 `ArticleTitleView` / `HeadingBlock` / `FavoriteSummaryRunner` / `ArticleBlockList` / `ArticleScreenAnimatedBody` 等）。
- 设计输入：`~/.cursor/plans/plan_20005d88.plan.md`（调试包 11 项收成共用链路；版本 1.5.0.12）。
- 会话日志：`~/Desktop/adb-logs/lightspot-debug-session-20261201-232957/session-20261201-230348.log`（本机已有，未再拷）。
- 版本：`1.5.0.12` / `15012`（INIT 已记 `version_bump.authorized`）。
- 分支：`req/v15012-article-body-fixes`（INIT 过关后新建）。
- 探索路径：接着上次探索往下挖（官方记为 `explore`）。

## 一句话

修资讯正文共用链路：小图/SVG/转圈、重复标题、视频全屏交接与外开圆钮、YouTube 嵌入基址、主题收回色、PDF 空态与滑块对比、JS 空壳/5xx 恢复 tip、收藏摘要字数尾巴；升到 1.5.0.12；不按单 URL 打补丁，不新增玻璃/HDR 层。

## 核心问题 / 约束 / 风险

| 项 | 问题 | 关键路径（本轮已核对仍在） |
|---|---|---|
| 图布局/解码 | ≤160px 当不可信比例后仍全栏宽；`Size.ORIGINAL` 对 SVG 零尺寸失败；srcset 丢唯一 SVG；失败仍转圈 | `ArticleImageBlockLayout.kt`；`NativeArticleImageBlock.kt`（`Size.ORIGINAL` ~269）；`ArticleBodyImage.kt`；`ArticleContentParserMediaUrl.pickBestRasterFromSrcSet` |
| 视频交接 | `release` 清 owner 不 pause → 全屏时正文不停；外开私有 chrome | `ActiveVideoPlayerCoordinator.release`；`VideoBlockInlineDirectStream`；`VideoBlockView.VideoExternalOpenChrome` |
| YouTube | 伪造 Referer/顶层 nocookie → 152-4 | `VideoPlayerActivity` |
| 双标题 | 页头 `ArticleTitleView` + 首块 `HeadingBlock` 同文 | `NativeArticleRenderer` / 正文块入列表前唯一去重点 |
| 主题收回 | 冻结 blit 未因主题重录一帧；溶回色仍是点开时 | `HomeSnapshotDrawMode` / `HomeSnapshotReseedGate`；`FluxGrowOriginStore` / `FluxPaneMotion` |
| PDF | loading 走带标题占位；滑块跟 Material 主题在白页上发虚 | `ArticleScreenPlaceholders`；`UnifiedScrollIndicator`；插画复用 `FluxColumnLamp` |
| 空壳/失败 tip | noscript JS 壳可 reuse Ready；浏览器 fail / HTTP 520 无恢复 tip | `ClientRenderedShellPolicy`；浏览器失败收口；`isBrowserOnlyHttpStatus` |
| 摘要字数 | 提示词含字数目标 → 模型写入 summary | `FavoriteSummaryRunner` + 解析出口 strip |

**硬约束**：不碰 aec0bc55 主线程/封面预热与「冻结窗灌一帧后只 blit」；主题只允许 `HomeSnapshotReseedGate` 再请求一帧；不新增 Backdrop/HDR；外开钮走现有 `UnifiedCircleButton`+交互铬；正文图仍经 `ArticleImageBlockContent`（mem-031）；PDF 阅读线锚点与禁止透明度藏阅读器（mem-324）；视频永不 HDR 角标（mem-173）；不降玻璃/形变（mem-076/003）。

**风险**：主题重录一帧若挂错触发器会变回每帧 record；外开圆钮若自建采样层违反玻璃禁区；520 进浏览器通道须保持双门控（mem-269），tip 仍以全文收口（mem-273）；摘要 strip 不得改写速览复用原文。

## 需求分析报告：1.5.0.12 资讯正文和视频修复

### 1. 问题定义

调试包真机 11 项可见缺陷，日志证明根因在共用布局/交接/缓存判定，不是单站特例；需系统性修，并交付版本 1.5.0.12。

### 2. 利益相关方

| 角色 | 诉求 |
|---|---|
| 终端用户 | 正文图正常、视频可交接/可外开、主题收回不错色、PDF 可读、失败有恢复、摘要无字数尾巴 |
| 维护者 | 所有者清晰、守卫可回归、不劣化玻璃/HDR/冻结快照架构 |

### 3. 约束

版本已授权 bump；Mobile 仅 debug 手测；行为项 TDD；禁止 host 白名单；视觉项须登 design-change-ledger。

### 4. 风险

| 风险 | 应对 |
|---|---|
| 快照每帧重录回潮 | 只走现有 ReseedGate 单帧 |
| 外开钮自建玻璃 | 复用 UnifiedCircle + 既有 chrome |
| WAF/浏览器 tip 分叉 | 沿用全文收口与双门控记忆 |
| QA 扩成「全站 HDR」 | mem-184：以 STOP_1/proposal 收窄为准 |

### 5. 建议方向

1. **按既有 plan 六条共用链路落地**（建议）— 与日志根因一致。  
2. 拆成多次发版只修图/视频 — 小于用户 11 项清单，不建议。  
3. 按域名特判 — 禁止。

### 6. 待确认问题

- 产品形态：手机 App（既定）。  
- 是否把 Cursor plan 路径写入后续 design 引用：建议是，**capture 时再写**；本关不写方案文件。  
- 无其它产品未决；技术细节以 plan 为准。

## 历史记忆核对

| mem | 结论 |
|---|---|
| mem-031 正文图统一入口 | 已核对 — 修布局/解码仍经 `ArticleImageBlockContent`，禁止 `ImageBlockView` 分叉 |
| mem-157 原始字节 | 已核对 — 本批不改 Live/HDR 检测字节路径；解码尺寸修复不得改成只留 Coil 位图当权威 |
| mem-076 / mem-003 不降玻璃 | 已核对 — 外开钮与 PDF 滑块只复用现有采样；禁止 tint-only / 新 Haze |
| mem-173 视频无 HDR 角标 | 已核对 — 外开/封面路径不加角标 |
| mem-184 QA 合同 | 已核对 — 验收以本 STOP/后续 proposal 收窄 11 项为准 |
| mem-269 / mem-273 WAF tip | 已核对 — 520/浏览器失败 tip 不另开 API，不揉双门控 |
| mem-131 收藏摘要旗标 | 不适用 — 本批只 strip 字数与 prompt，不动全局 generating 旗标 |
| mem-292 / mem-298 收回入口 | 已核对 — 主题重录/溶回色不得改成转屏前截图或共用「位置差不多就别改」误伤其它收回 |
| mem-014 视频外链 QA | 已核对 — 外开须仍经 `VideoPlatformLauncher` 回归路径可测 |
| mem-324 PDF 阅读线 | 已核对 — 空态/滑块对比不得用透明度藏阅读器或拆树覆盖锚点 |
| mem-005 图缓存权威 | 已核对 — 失败结束转圈不得绕过缓存权威写入约定 |
| delivery mem-180/181/188 | 已核对 — 流程记忆；与本批代码无冲突 |

## 拟写入的文件路径（capture）

不写方案文件。本关只保留本 `explore-notes.md`；既有 Cursor plan 继续作实现输入，待立项时再进 proposal/design。

## 需求修订（写方案前）

挑漏洞之后用户要求先改需求再写方案。下面四条替换探索里对应的原假设；其余项维持原需求。

1. **小图必须在正文里看得见。** 展示尺寸以解码后的像素为准。网页把尺寸标得很小、但解码出来是内容图的，按内容图铺栏宽，只缩小、不放大超过解码像素。只有解码后仍是小图标的，才按固有尺寸，不拉成整栏。验收：标错尺寸的内容图在正文里看得见；真图标不被拉成整栏灰框。
2. **5xx 立刻给出恢复提示。** 拉取失败且没有可读正文（含 520）时，马上显示现有的恢复提示。不得先自动跑一轮浏览器渲染、把提示推迟。提示上的「渲染原网页 / 到浏览器打开」仍由用户点了才执行。人机验证仍走现有窗口。
3. **换主题只改这一条收回的颜色，不改落点。** 文章盖住首页且正在用冻结画面时，主题变化只重录一帧，并把这一条收回动画的填充色改成当前卡片色。不改收回落点，不用转屏前的截图，也不在其它收回上加「位置差不多就别动」。
4. **离线空壳不能变成空白。** 「需要 JavaScript」这类空壳不当正文，也不再当可复用的成功缓存。浏览器渲染跑不了（没网或已经失败）时，显示现有恢复提示，不能只剩标题和空白块。

已接受、不改需求：YouTube 报错后可以改为外部打开，不保证应用内能播。十一项必须同一版全部验收通过。

写方案时再处理、本段不先改口：已经存好的收藏摘要末尾字数，由方案写明怎么清，不新增存储格式迁移。
