---
type: Review Report
title: Critic — article-content-video-fix
description: Phase 2 需求挑战报告（req-to-deliver）。
tags: [req-to-deliver, critic, phase-2]
timestamp: 2026-06-30T13:45:00+08:00
change: article-content-video-fix
---

# 需求挑战报告：资讯正文解析与视频外链修复

## 核心假设（需验证）

- **假设：ifanr 早报 emoji 是「图标块+段落」DOM 结构** — 若实际是 Unicode emoji 纯文本，合并逻辑可能无效或产生重复字符；需 fixture 验证真实 HTML 片段。
- **假设：h3/启发式可覆盖 ifanr 小节标题** — 若标题在 figure 外容器或被 quality gate 拒绝的全文版本覆盖，用户仍看不到标题；需确认 full_fetch 是否稳定优于 RSS。
- **假设：IT之家「相关阅读」链接在 `related` class 容器内** — 白名单若只认前一兄弟文本，链接在深层嵌套或 JS 渲染占位时仍可能空；需 fixture 断言 href 非空。
- **假设：钛媒体头图是行内混排** — 若实际是独立 figure 但 CSS 定宽，Parser 提升可能仍错 aspect；需对照真实 HTML。
- **假设：各平台 deep link 在主流 Android 版本可用** — 优酷/爱奇艺/B 站 scheme 随 App 版本变化；未装 App 时回退浏览器是保底，但「已安装仍落浏览器」会违背用户预期。
- **假设：优酷/爱奇艺 WebView embed 可播** — 两站常禁嵌或需 Cookie/会员；封面可显示但内嵌播放失败时，用户路径是否清晰（仅 App 按钮）未定义验收标准。

## 缺失场景

- **block cache v4→5 升级**：老用户已缓存错误排版，首次打开需重解析；弱网/离线时是否短暂显示旧块未说明。
- **翻译模式**：正文块结构变化后，译文 HTML 重建（ArticleBlocksTranslationSource）是否同步支持新 HeadingBlock/合并段落。
- **分屏/平板 ArticleScreen**：ImageBlockView 解码尺寸兜底在宽 pane 下行为未验证。
- **视频外跳返回首页筛选**（mem-012）：改 Intent 为 App deep link 后，返回栈与 Home 筛选状态是否回归。
- **未安装任何视频 App**：按钮文案「在浏览器打开」vs「在优酷打开」切换条件需 UI 一致。
- **爱奇艺 iframe 在 IT之家正文**：白名单加入后，非视频 iframe 误识别为 VideoBlock 的误报场景。
- **RSS 摘要 vs 全文竞态**：打开文章瞬间先 RSS 块后全文 merge，用户是否看到排版闪烁。

## 优先级疑问

- **P0 正文 4 项 + 视频 Launcher** — 用户截图驱动，理由充分。
- **P0 优酷/爱奇艺 WebView 内嵌** — 若 embed 常失败，是否应降为 P1（仅封面+App 打开）以控 scope？与 plan「播放」表述可能冲突。
- **ArticleContentQualityGate 增强** — 辅助 merge 决策，非用户可见；是否可 Phase 5 末项而非阻塞正文修复。

## 用户故事矛盾

- **「对齐浏览器排版」 vs 「App 优先打开视频」** — 阅读流内希望留 App 内；视频则希望离开 WebView 进原生 App，目标一致但交互分裂，需明确按钮语义（阅读 vs 观看）。
- **「保留相关阅读链接」 vs 「过滤侧栏推荐」** — 边界靠启发式；若站点把推荐塞进正文末尾，可能误保留广告链，与「净化阅读」隐含目标张力。
- **「通用启发式标题」 vs 「不误杀列表加粗」** — 安全阀冲突时，用户更在意哪类错误未定义。

## 待解决清单（可写入 PRD 遗留问题）

- [ ] **stop2-d-1**：ifanr 早报 DOM 结构是否已用真实 HTML fixture 确认？
- [ ] **stop2-d-2**：优酷/爱奇艺 WebView 内嵌失败时，验收是否接受「封面 + App/浏览器按钮」即通过？
- [ ] **stop2-d-3**：block cache v5 导致首次打开排版闪变是否可接受？
- [ ] **stop2-d-4**：视频 App deep link 真机矩阵范围（装/不装 B站/优酷/爱奇艺/腾讯）是否在 manual-qa 强制？
- [ ] **stop2-d-5**：mem-012 首页筛选回归是否纳入 Phase 6 必测项？

## 记忆回归检查

| memory | 判定 | 说明 |
|--------|------|------|
| mem-004 chip 边距 | accept-risk | plan 已承诺不动 padding |
| mem-012 视频外跳后筛选 | **must-fix-before-propose** | Launcher 改 Intent 必须写进 manual-qa |
| mem-014 腾讯封面+筛选 | must-fix-before-propose | 扩优酷/爱奇艺封面时一并回归腾讯 |
| mem-005 缓存权威 | defer-to-prd | 视频封面 sidecar 已有路径，需在 tasks 注明 |
| mem-002 GIF crossfade | accept-risk | 正文图不走 static crossfade，无冲突 |

## STOP_2 决策结果（已闭合）

| ID | 结果 |
|----|------|
| stop2-d-1 | accept-risk |
| stop2-d-2 | accept-risk（WebView best-effort；封面+按钮过关） |
| stop2-d-3 | must-fix-smooth（禁止闪变，允许平滑过渡） |
| stop2-d-4 | must-fix-before-propose |
| stop2-d-5 | must-fix-before-propose |

**修订**：explore-notes 已追加平滑过渡与 WebView 说明；Phase 3 design 须显式写 merge 动画策略。
