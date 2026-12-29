---
type: Review Report
title: Critic — v14803-unified-glass-sampling-rss-hdr
description: Phase 2 需求挑战报告（req-to-deliver）。
tags: [req-to-deliver, critic, phase-2]
timestamp: 2026-08-27T01:11:00+08:00
change: v14803-unified-glass-sampling-rss-hdr
---

## 需求挑战报告：v14803 统一玻璃采样 + RSS HDR/实况

### 核心假设（需验证）

- **「每页双 Backdrop 是滑动掉帧主因」**：探索基于代码结构推断，缺帧率/profile 基线对比（改前 Systrace/Perfetto 或用户可感知掉帧场景复现数据）。若主因是 LazyColumn 重组或 HDR Surface，收敛采样收益可能低于预期。
- **「顶栏挪出 Scaffold 后竖屏/横屏/旋转仍等价」**：`KeyTopBar` portal 尚未接入生产；假设浮动 chrome 与现 `TopBarFrostedBackdropHost` 在筛选行 haze、HDR sibling、文章 overlay 前台捕获下行为一致——未验证。
- **「Menu 按触发点分流可稳定检测」**：假设 anchor 在 `UnifiedTopBar` 子树即可判定「顶栏触发」；SettingRow、Panel 内嵌顶栏样式 Row、横屏左栏内 pseudo-topbar 可能误判，缺显式 API 时维护成本高。
- **「播客/标签去采样后用户仍认可 B/C 质感」**：假设 tint/scrim/token + 未选中底色可替代 live blur；无视觉基准或 A/B，「保留质感」主观且易在 QA 被否。
- **「RSS P0 URL 洗净不会破图」**：假设策略表内 CDN 去参后仍返回可解码图；部分站点可能依赖 process 参数才给 200，需 HEAD/GET 回归但需求未列失败回退策略。
- **「9 源暂无 HEIC/HDR 正文图，P1–P3 可后置」**：基于 2026-08-26 调研；源站改版无自动告警时 P3 探测若晚于用户预期，预埋价值难感知。

### 缺失场景

- **方案 B（Haze）与方案 C（Backdrop）双路径**：需求写「统一 B/C 采样」，未说明 Session 生产化后 Haze 顶栏/Menu 链是否同步收敛，还是仅 C 侧重；仅改 C 可能 B 用户仍多源采样。
- **竖屏 foreground overlay**（文章/设置 L2）：Dialog/Panel 捕获优先级 foreground vs scaffold 全页源；顶栏 portal 后 foreground 与 A 源关系未在需求中写清。
- **PodcastFullScreen 独立 host 移除**：全屏播客横屏 `isEmbeddedInDoublePane`、触摸穿透与采样岛移除的交互回归未列验收。
- **Dead intercept 量化**：「Panel 低于顶栏」「Dialog/Menu 在左栏右侧」缺像素/比例定义；不同 DPI、动态顶栏高度（筛选行展开）、键盘 inset 下如何 clamp 未说明。
- **二级 UnifiedMenu**：顶栏一级 MenuSample、二级跟全页源（或反之）的组合在需求中仅一句「包括二级」；嵌套菜单跨 pane 边界时 dead zone 未展开。
- **关注主题 Tag 长按菜单**：Tag 去 frosted 后长按 `UnifiedMenu` 是否仍采样、是否算「非顶栏触发」未点名。
- **RSS P0 非预置源**：用户自建 RSS 域名不在策略表时行为（no-op vs 通用 WordPress 规则）未写。
- **Live+HDR 与正文图 P2**：`ArticleImageBlockHdrImage` 与去 CDN 参后的 gainmap 路径联调失败时的用户可见降级（需求禁静默关 HDR，但未写错误态）。

### 优先级疑问

- **三大主题同 change P0 并列**：采样架构（触达 Scaffold/所有 Screen）、局部停采样（Button/Tag 全站 profile）、RSS P0–P3（数据/parser/抓取/脚本）体量差异大；是否都应 blocking 1.4.8.03，还是 RSS P2/P3 可 defer？
- **「死拦截」相对性能 P0**：布局约束需改 Panel/Dialog/Menu 定位链，可能与现有 `UnifiedPanel` 对称动效、Dialog 居中策略冲突；未标 Must-fix vs Nice-to-have。
- **GlassSampleSession 生产接入**：explore 标为架构关键，但用户原话偏「体验结果」；若 Phase 5 时间紧，Session 全量迁移 vs 最小 diff 挪顶栏，优先级未锁定。

### 用户故事矛盾

- **「减少采样提升流畅」vs「顶栏 Menu 维持单独采样」**：顶栏/筛选 Menu 仍走 MenuSample，与「全页单一源」叙事部分矛盾；用户可能期望仅「非 chrome 重复源」减少，而非字面单一 Backdrop。
- **「不额外采源」vs「内层 glass-on-glass 允许独立源」**（已决策 accept-assumption）：产品表述上易误解为「所有 glass 同一源」；PRD 须区分「页级打开捕获」与「overlay 内嵌 chrome」。
- **「播客按钮不采样保留质感」vs ANR 铁律**：若误实现为 tint-only 关 blur（按压期），与 mem-076/087 冲突；需求「不采样」与「保留 B/C 质感」边界需 spec 写死（实色+scrim vs 关 live blur）。
- **RSS 预埋 vs 1.4.8.03 可感知价值**：用户下载 1.4.8.03 若仅感到「链接策略」无形改进，与版本叙事「HDR/实况扩展」标题可能错位。

### 待解决清单（可写入 PRD 遗留问题）

- [ ] **stop2-d-1** 改前/改后滑动帧率或 Systrace 基线是否必须在 Phase 3 前采集？
- [ ] **stop2-d-2** 方案 B（Haze）是否纳入本次 Session 收敛范围，还是仅方案 C？
- [ ] **stop2-d-3** Dead intercept 验收标准：固定 dp 低于 `measuredTopBarHeight` 是否足够？
- [ ] **stop2-d-4** RSS P2/P3 是否允许 defer 到后续 change，本版仅 P0+P1 Sidecar？
- [ ] **stop2-d-5** Menu 触发检测：是否 Phase 3 强制 `MenuSampleOrigin` 显式参数，避免启发式误判？
- [ ] **stop2-d-6** Tag 长按菜单在去 frosted 后采样策略是否写入 spec？

### 记忆回归检查

| mem-id | 本需求是否可能再犯 | 建议 |
|--------|-------------------|------|
| mem-076 / mem-087 | 高 — 为性能把 chrome 改 tint-only 或关形变 | **must-fix-before-propose** — spec 写清「停采样≠按压 tint-only」 |
| mem-118 | 高 — 为降负载改 DirtyGate/角色矩阵 | **must-fix-before-propose** — Session 接入须对照角色表单测 |
| mem-095 | 中 — Dialog 内源回落自采 | **must-fix-before-propose** — 与 locked 决策一致，proposal 显式写 |
| mem-003 | 中 — C 路径误走 Haze | **accept-risk** — 已有 Policy+单测，proposal 引用即可 |
| mem-004 / mem-079 | 中 — Tag 去采样时改边距或拆 Popup | **must-fix-before-propose** — QA 清单加 chip 边距回归 |
| mem-080 | 中 — 横屏 dead zone 用 blur 画过界 | **must-fix-before-propose** — dead intercept 用布局非 blur 遮 |
| mem-170 / mem-173 | 低 — RSS/HDR 静默降级 | **defer-to-prd** — P2 联调时对照 |
| mem-099 | 高 — Session 旁路未删旧 resolve | **must-fix-before-propose** — tasks 含迁移+等价单测 |
