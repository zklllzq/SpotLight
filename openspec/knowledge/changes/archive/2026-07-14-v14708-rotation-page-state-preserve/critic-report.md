---
type: Review Report
title: Critic — v14708-rotation-page-state-preserve
description: Phase 2 需求挑战报告（req-to-deliver）。
tags: [req-to-deliver, critic, phase-2]
timestamp: 2026-07-13T23:45:00+08:00
change: v14708-rotation-page-state-preserve
---

## 需求挑战报告：旋转页面内状态保留（L2/L3/L4）

### 核心假设（需验证）

- **H1：丢失根因仅是 remount 后的页面内状态，而非路由/state hoist 缺口** — explore 已确认 LazyListState saveable 保留，但 L2 用户仍报选中/位置/背板闪；若部分页面丢失来自 `openSubPage` 重置或 `LaunchedEffect` 竞态，五机制 alone 可能不够，需 Phase 5 逐页验收。
- **H2：A 统一 Preserver 后 SettingsSubPageRemountMemory / ArticleHeavyContentGateMemory 委托等价** — 文章 L3 用 contentKey+heavyLatched+transition idle；L2 用 subPage key+AnimatedVisibility scope；强行合并 API 可能破坏 `awaitPaneEnterTransitionIdle` 语义，委托层须 spec 锁行为等价。
- **H3：freeze 延长能盖住背板闪且不引入可感知卡顿** — 仅改无动画路径 32ms→380ms+2帧；有动画路径不变。假设用户旋转多走系统动画；若设备无动画或极速旋转，背板闪是否仍可见未验证。
- **H4：播客文章 scroll 统一 namespace 不影响竖屏 overlay 与横屏子栈 push 差异** — 竖屏 `pushToStack=false` + `home:article_pane` vs 横屏 `podcast_child:article_pane` 是路由分叉；只改 saveable key 可能让两路共享 scroll 但打开路径仍不同，需明确「统一 key 后竖屏是否也读 podcast:article_pane」。
- **H5：LocalHomeFeedSkipInitialListAnimations 作 D 机制全局开关安全** — 该 Local 原为 Feed 冷启动设计（HomeScreen 提供）；L2/L3 重挂时 provides true 是否影响同树 Feed 卡片形变或 Tag 动画（mem-086 回归区）未在 plan 中单测约束。

### 缺失场景

- **进程杀后恢复**：Preserver 进程级；用户杀进程再进应回到默认筛选/空态 — plan 未写验收项。
- **L2→L3→旋转**：设置 L2 打开文章 L3 后旋转，ArticleHeavyContentGateMemory 与 Preserver 双轨是否冲突。
- **推理详情 record==null**：bootstrap historyRecords 仍 loading 时旋转；若误 onBack 是否仍可能发生。
- **多 L2 快速切换**：`onOpenSubPageChanged` 清 presentedKeys；用户 A→B→A 旋转是否丢 A 的 presented。
- **其他 L2（CloudLlm/Rss 等）**：plan 表写「D ✓ 按需」；范围边界模糊，Phase 3 须列全量还是仅四页+按需。
- **横屏 L2 Replace 淡入淡出**：用户报的问题多竖屏；横屏 L2 无 slide 是否为 out-of-scope 仍须 STOP 明确。

### 优先级疑问

- **P0 五机制全量 vs 四页痛点** — 用户反复报 Topic/ReadLater/NotInterested/MyAiProfile；其余 L2「D ✓」是否 P0 同批交付还是可 defer。
- **E 播客 namespace 与 A–D 同版** — 播客 Tab 文章 scroll 统一复杂度高；是否与 L2 四页同优先级。
- **freeze 唯一基础设施改动** — 影响全 App 旋转；是否应 P0 单测+真机全 Tab 回归先于 L2 接线。

### 用户故事矛盾

- **故事 A**：「旋转后同一页面位置/筛选不变」 vs **故事 B**：「L2 进入退出 slide 动画正常」 — PortraitForegroundPageCaptureHost 已修 active 路径；Preserver presented 跳过 gate 是否与「首次进入须走进场动画」冲突（非 remount 的首次 open 仍须动画）。
- **故事 A**：「列表不重排」 vs **故事 C**：「真实新增/删除条目仍应有 animateItem」 — D 机制 `remember { presented }` 锁定首帧；数据到达后须明确何时解除 skip，避免永久无动画。

### 待解决清单（可写入 PRD 遗留问题）

- [ ] **stop2-d-a1**：Preserver 与 ArticleHeavyContentGateMemory 委托后 L3 文章行为等价性 — 须 spec+单测锁
- [ ] **stop2-d-a2**：freeze 380ms+2帧 全 Tab 旋转回归无交互迟滞 — 须 manual-qa 项
- [ ] **stop2-d-a3**：播客 scroll namespace 统一方案（key 名 + 竖屏是否改读同一 saveable）— 须 design 写死
- [ ] **stop2-d-a4**：D 机制 LocalHomeFeedSkipInitialListAnimations 作用域 — 仅 L2/L3 子树 provides，禁止污染 Home Feed
- [ ] **stop2-d-s1**：其他 L2（非四页）本 change 接入范围 — 全量 D 还是仅四页 A–E
- [ ] **stop2-d-s2**：InferenceTaskDetail historyRecords bootstrap + presented — must-fix-before-propose 级
- [ ] **stop2-d-s3**：进程杀后 Preserver 状态清空 — accept-risk 或文档声明
- [ ] **stop2-d-s4**：横屏 L2 无 slide 动画 — out-of-scope 确认
- [ ] **stop2-d-s5**：L2 PortraitForegroundPageCaptureHost 动画修复是否纳入本 change commit — 与 v14707 已交付代码边界
- [ ] **stop2-d-p0**：change 粒度 — 单 change 14708 含五机制+L2+L3 是否过大（explore 建议 accept-risk 保持单 change）

### 记忆回归检查

| mem | 本需求是否可能再犯 | 建议 |
|-----|-------------------|------|
| mem-004 chip 边距 | E 机制误改 Tag 行 padding 腾 scroll | must-fix-before-propose：spec 禁改边距 |
| mem-042 无授权回滚 | 收编时 restore RemountMemory 整文件 | must-fix-before-propose |
| mem-056 TDD 同步 | gate/preserver 无单测 | must-fix-before-propose |
| mem-076 ANR 禁降视觉 | freeze 误用作降 blur 借口 | must-fix-before-propose：spec 明禁 |
| mem-083 UPGRADE 薄摘要 | 1.4.7.08 只写「修旋转」 | must-fix-before-propose |
| mem-086 Tag 按压回归 | D 机制误伤 Tag animateItem | must-fix-before-propose：单测+铁律 |
| mem-088 顶栏 blur | freeze 不够仍闪 — 禁止越界偷修 blur | must-fix-before-propose |
| mem-090/091 Feed 冷启动 | bootstrap lastValue 与 feed warmup 冲突 | accept-risk + Phase 5 单测 |
| mem-045 文章全屏 | L3 scroll namespace 改动 | defer-to-prd 若仅播客 Tab |
| mem-047 规则写文件 | 无 | 不适用 |
