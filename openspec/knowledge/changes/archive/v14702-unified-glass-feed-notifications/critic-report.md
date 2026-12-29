---
type: Review Report
title: Critic — v14702-unified-glass-feed-notifications
description: Phase 2 需求挑战报告（req-to-deliver · 1.4.7.02）。
tags: [req-to-deliver, critic, phase-2]
timestamp: 2026-07-02T18:00:00+08:00
change: v14702-unified-glass-feed-notifications
---

## 需求挑战报告：v14702-unified-glass-feed-notifications

**版本**：1.4.7.02  
**Surface**：mobile-native  
**已决（STOP_1）**：开关开/关均方案 B；未来开=C 关=B；AI 画像受 per-cap 档位；顶栏渐隐与背板同步；mobile-native

---

### 核心假设（需验证）

- **[假设] 1.4.7.02 开关开/关视觉无差异仍值得接线** — 用户明确开/关均为方案 B，仅架构预留 C。挑战：若视觉完全相同，QA 如何验收「开关已接线」？是否需 debug/日志或内部 flag 验证分派路径，而非肉眼？
- **[假设] 统一组件全部接 glass 不会与 mem-004 冲突** — Tag/Chip 按压 Popup 架构与 glass 背景层叠加是否引入裁切/闪烁回归？历史多次因 overflow 改边距被否决。
- **[假设] 顶栏背板 scroll 隐藏 + 渐隐 mask 同步** — 用户已选 sync-fade-with-backplate。挑战：内容未滚入顶栏时 chip 行渐隐是否仍需要？隐藏背板后 chip 可读性是否下降？
- **[假设] 文章页 one-shot scrollToItem 可根治 offset** — 探索建议放弃 scrollBy 分帧。挑战：是否与 saved scroll state / WebView 混合页 / 深位 loadedCount 仍有竞态？需真机长文+全元信息区回归。
- **[假设] Feed 稳定 key 去掉 filterKey 安全** — 同 link 不应跨 section 重复，但若数据源有 duplicate link 会 Lazy key crash（mem-033 先例）。
- **[假设] 手动刷新绕过稳定窗不影响 mem-007 冷启动体验** — 冷启动 defer 是为防列表闪跳；手动刷新立即替换是否在大列表上引发 jank？
- **[假设] IMPORTANCE_LOW 即满足「移除横幅」** — OEM 对 FGS 通知仍可能 peek；用户期望是零打扰还是仅无 heads-up？
- **[假设] per-capability 云端档位覆盖 AI 画像 trigger 逻辑** — 用户已选 respect-per-cap-setting。挑战：全量 Pro / 增量 Flash 的 trigger 语义与用户手动选档冲突时以谁为准？需 proposal 写清优先级。

---

### 缺失场景

- **液态玻璃开关 OFF（方案 B）vs ON（方案 B）** — 1.4.7.02 无视觉差异；设置页副标题仍写「暂未生效」是否需更新文案为「当前均为增强毛玻璃，后续升级液态玻璃」？
- **API 33 以下 / 无 POST_NOTIFICATIONS** — 推理 FGS 在 Android 13- 行为；静默 channel 与权限拒绝组合。
- **Dialog / UnifiedPanel 内 UnifiedTag/Button** — glass 需 hazeSource 祖先；无上下文时降级 scrim 是否与页面内 glass 不一致？
- **横屏 L 形 chrome** — ~~需求 8 顶栏背板显隐须同步 `FrostedLShapeChrome`~~ — **已决（用户 STOP_2）**：**1.4.7.02 移除 L 形定义**，回归**独立**统一顶部组件 + 侧边栏组件；**页面背景模糊采样保持与现网相同**（hazeSource 链不变，仅 chrome 形态解耦）。
- **Feed 筛选 + 刷新并发** — 刷新进行中切换筛选，motion policy 与 pending flush 交互未定义。
- **配置导入：非法 cloud model id** — 用户选 Flash 后导入 Pro 字符串 typo；coerce 策略未定义。
- **分组 capability 行** — 多子能力默认档不同，批量设置云端档位的 UX（混合配置提示）未在需求中描述。
- **推理任务列表 vs Feed 动效对齐** — 「一致」是否指时长/曲线完全相同，还是仅「有动效」？验收到什么粒度？

---

### 优先级疑问

- **P0 集群（8 项同版本）** — 用户一次性提交 8 项，无显式排序。glass 扩展（1+8）与 bug 修复（3/4/5/6）与行为变更（2/7）耦合度低，是否允许分 phase 交付？若必须同版，Phase 5 task 顺序应 bug 优先还是 glass 优先？
- **需求 1 范围** — 「统一按钮/标签/输入/提示/回到顶部」是否包含 Dialog/Panel 内实例，还是仅顶栏/Feed 浮层？范围不清易导致 scope creep 或漏改。
- **需求 8 与需求 1 顶栏 refactor** — 8 依赖 UnifiedTopBar 显隐；1 建议 refactor 消除 duplicate。是否同一 task 块？拆分可能导致 double touch UnifiedTopBar。
- **需求 7 导入导出不 bump 版本** — 合理，但是否需要在 UPGRADE.md 说明新字段 optional？
- **视觉审阅** — 多项 UI 变更，Phase 3 visual-preview 是否开启？未在需求中明示。

---

### 用户故事矛盾

- **故事 A**：「开关控制 glass，为方案 C 预留」 vs **故事 B**：「1.4.7.02 开/关视觉相同」— 不矛盾但导致**用户感知价值为零**；设置页开关意义需文案解释，否则用户认为开关无效。
- **故事 A**：「推理通知仅通知中心/锁屏静默」 vs **故事 B**：「FGS 必须显示 ongoing 通知」— Android 无法完全隐藏 FGS 通知，只能降低打扰；与「移除横幅」一致但与「无通知」预期可能冲突。
- **故事 A**：「点击回到顶部一次到真顶」 vs **故事 B**：「contentPadding.top = topBarHeight」— 真顶是 index=0 offset=0 还是「标题对齐顶栏下沿」？产品语义需统一。
- **故事 A**：「Feed 筛选动效对齐推理列表」 vs **故事 B**：「Feed 有日期分组 section header」— 推理列表扁平，Feed 嵌套 section；动效「一致」在结构上不完全对等。

---

### 待解决清单（可写入 PRD 遗留问题）

- [ ] **stop2-d-1** 开关开/关均为 B 时，设置页文案与 QA 验收标准（视觉无差如何证明已接线）
- [ ] **stop2-d-2** 统一 glass 范围：是否含 Dialog/Panel/全屏 overlay 内组件
- [ ] **stop2-d-3** AI 画像 per-cap 档位 vs trigger 逻辑冲突时的优先级规则
- [ ] **stop2-d-4** FGS 静默通知：用户期望是「无 heads-up」还是「尽量不可见」（OEM 限制说明）
- [ ] **stop2-d-5** 回到顶部「真顶」定义：scroll offset 0 还是标题对齐顶栏
- [ ] **stop2-d-6** Phase 3 是否开启 visual-preview（多项 UI 变更）
- [ ] **stop2-d-7** Feed 筛选动效与推理列表对齐的验收粒度（时长/曲线 vs 仅有动效）

---

### 记忆回归检查

| ID | 场景 | 判定 |
|----|------|------|
| mem-003 | topbar-frosted-glass | **must-fix-before-propose** — 需求 1/8 直接扩展；proposal 须引用 LiquidGlassBackgroundLayer 路径，禁止 duplicate |
| mem-004 | chip-layout-margins | **must-fix-before-propose** — glass 扩展 Tag 时 tasks 须显式禁止改边距 |
| mem-039 | liquid-glass-global-switch | **must-fix-before-propose** — 须接线 LocalLiquidGlassEnabled；分派 ON/OFF→B，预留 C |
| mem-040 | liquid-glass-c3-deferred | **accept-risk** — 1.4.7.02 不引入 C/AGSL |
| mem-013 | feed-pending-flush | **must-fix-before-propose** — 需求 5 须写手动刷新 bypass + flush 策略 |
| mem-011 | home-feed-sections-cache | **must-fix-before-propose** — 需求 6 筛选仍须同步 computeSections |
| mem-033 | lazycolumn-key-dedup | **accept-risk** — Feed 改 stable key 须防 duplicate link |
| mem-015 | unified-panel-gesture | **defer-to-prd** — 本 change 不主改 Panel 手势 |
| mem-010 | llm-prompt-quality | **defer-to-prd** — 需求 7 仅档位选择，不改 prompt |
