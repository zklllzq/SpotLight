---
type: Review Report
title: Critic — v14802-unified-list-scroll-arch
description: Phase 2 需求挑战报告（req-to-deliver）。
tags: [req-to-deliver, critic, phase-2, list-scroll]
timestamp: 2026-08-26T06:42:33Z
change: v14802-unified-list-scroll-arch
---

# 需求挑战报告：v14802-unified-list-scroll-arch（全列表滑动架构）

## 核心假设（需验证）

- **「体感一顿一顿」主要由列表会话分裂 + Settings 缺 FastScrolling/卡池 + dead toolbar nestedScroll 写造成**：log 窗常无 `Skipped frames`/`Davey`，更像 Compose/玻璃亚帧问题；若主因其实是顶栏 `hazeSource`/方案 C 全精度采样（用户已锁 2B 不降），则本 change 做完后体感改善可能有限——价值依赖「列表侧可独立压负」是否成立，缺对照证据（同机改前改后 frame timeline / 重组计数）。
- **「统一 `ProvideUnifiedListScroll` 一定比三条分叉薄封装更能长期防回归」**：若统一入口参数膨胀（BackToTop Lite、卡池开关、非 Lazy 桥），可能变成新的上帝 API；假设「单一契约 = 更少误用」缺对「误用面是否真在分叉」的证据。
- **「去掉 `toolbarVisibleState` 写不会改变底栏行为」**：explore 称读后未驱动 `portraitBottomTabScrollVisible`，属 effectively dead；若存在隐式订阅方（调试、横屏、其它 CompositionLocal）未扫全，删写可能露出「以前碰巧正确」的副作用依赖。
- **「非 Lazy 设置子页挂滚动桥（STOP_1 accept-assumption）与 Lazy 主路径等价必要」**：用户已选纳入本 change；但 Column+`verticalScroll` 无 `LazyListState`，桥的正确性（起停判定、与 FastScrolling 语义对齐）是未验证假设——若不成立，可能引入假滚动态或漏态，反而伤玻璃/卡池调度。
- **「收编工作区 DirectDraw / 播客池 / 卸离屏 Home 进同一 diff 不会扩大验收盲区」**：这些已是会话内行为变更；与「统一入口」捆在一起时，回归失败时难以归因是会话 WIP 还是新 API。

## 缺失场景

- **方案 B vs 方案 C**：Settings 主列表「有 UnifiedCard → 开卡池」在方案 B（仅 Haze）下是否仍建池？短路策略未写清失败态。
- **横屏双栏 / Adaptive**：nestedScroll 与 pane 共存时，清 toolbar 写是否影响 navigation dismiss / menu host（近期刚修过菜单跨 pane）。
- **Fling 末尾 / 程序滚动 / overlay hold**：统一入口对 programmatic scroll、面板打开时列表 hold 的契约是否与现有 `ListUnderOverlayHold` 一致。
- **空列表 / 极少项 / 首进设置**：卡池首帧成本与「无卡可池」边界。
- **Release vs Debug**：DirectDraw / 性能路径是否仅 Debug 生效？验收若只装 debug，Release 滑动是否另一套。
- **非 Lazy 子页**：哪些设置子页是 Column+verticalScroll、哪些已是 Lazy；桥挂在哪一层（Scaffold vs 页内）；与子页已有 `ProvideFastScrolling` 并存时谁优先。
- **冷启动稳定窗**：资讯滚动会话改动是否与 mem-007 defer 全量替换窗口交互（误触 scroll session 清态）。

## 优先级疑问

- **Settings 主列表补 FastScrolling+卡池** 作为 P0：竖屏三 Tab 之一且确认裸 Lazy——理由充分。
- **统一 API 升格** 相对「先只给 Settings 接上现有 ProvideNews/Podcast 同款」：P0 理由是防分叉，还是工程洁癖？若体感主因在 Settings，最小闭环可能是 Settings-only，统一入口可第二刀——当前把 API 升格与缺口补齐绑成同一 P0，是否伪紧急打包？
- **非 Lazy 滚动桥**（已 accept-assumption）：相对 Lazy 主列表，用户感知频率更低；升为本 change 必做后，是否挤占「清 toolbar + Settings Lazy」的验收带宽？P0 充分性存疑。
- **清 toolbar nestedScroll**：若确 dead，收益是减重组；但若重组不是主因，此项 P0 证据弱于 Settings FastScrolling。
- **顶栏玻璃 2B 全精度** 已锁不做：与「滑动仍卡」的用户目标并存时，本 change **无法**承诺「滑起来一定不顿」——交付叙事是否仍写成「系统性解决三 Tab 卡顿」会过度承诺？

## 用户故事矛盾

- **故事 A**：「资讯/设置/播客都卡，要系统性架构优化，滑起来顺。」  
  **故事 B**：「顶栏玻璃滑动期必须全精度跟手（2B），禁止 hold/降采样。」  
  若亚帧成本主要在顶栏采样，A 的「顺」与 B 的「全精度」可能互斥；当前方案把「顺」全部押在列表/壳侧，未声明「玻璃侧成本接受为地板」。
- **故事 C**：「设置子页也要滚动桥，行为与 Lazy 一致。」（STOP_1 accept-assumption）  
  **故事 D**（plan 原文）：「若成本过高则本轮仅文档化非 Lazy 次优先，主攻 Lazy 主列表。」  
  C 已覆盖 D；需在 propose 明确：**非 Lazy 桥为 in-scope P0**，不再写「可 defer」。
- **故事 E**：「收编 DirectDraw 等 WIP。」 vs **故事 F**：「本 change 名是 unified-list-scroll-arch」——范围名与 WIP 收编是否让评审者以为只做滚动 API，漏测 snapshot/离屏层。

## 待解决清单（可写入 PRD 遗留问题）

- [ ] stop2-d-1：体感卡顿主因是否可能仍在顶栏全精度玻璃（2B 地板）→ 本 change 成功标准如何写才不虚高？
- [ ] stop2-d-2：统一 `ProvideUnifiedListScroll` 与「Settings 先接现有 FastScrolling」是否必须同 PR 绑定为 P0？
- [ ] stop2-d-3：删/停写 `toolbarVisibleState` 前是否必须全仓证明无订阅方？
- [ ] stop2-d-4：非 Lazy 滚动桥（已纳入）失败时的降级与验收范围（哪些子页必须测）？
- [ ] stop2-d-5：工作区 WIP（DirectDraw/播客池/离屏 Home）与统一入口同 diff 的归因/守卫是否足够？
- [ ] stop2-d-6：方案 B 下 Settings 卡池短路契约是否写进 spec？
- [ ] stop2-d-7：交付话术是否改为「列表会话对齐 + Settings 补齐；顶栏玻璃成本按 2B 保留」而非「消除卡顿」？

## 记忆回归检查

| mem-id | 本需求是否可能再犯 | 建议 disposition（Ask 用） |
|--------|-------------------|---------------------------|
| mem-076（ANR 禁降视觉/动效；rules 已覆盖） | 若以卡顿为由降玻璃/拆形变会再犯 | must-fix-before-propose |
| mem-101（uiPerformanceProtected 窗） | 若列表再打保护窗逼整树会再犯 | must-fix-before-propose |
| mem-067（底栏 haze） | 清 toolbar 时误改底栏 haze 架构 | must-fix-before-propose |
| mem-099 / mem-100（玻璃采样 / overlay capture） | 统一滚动误旁路 Policy 或双采 | must-fix-before-propose |
| mem-007（冷启 feed defer） | 资讯 scroll session 误伤冷启稳定窗 | accept-risk（本轮不改 refresh 路径则低） |
| mem-078（弹窗滚动按压解耦） | 非主路径 | defer-to-prd |
| mem-080（blur 不跨 pane） | 横屏 pane + 列表 backdrop 边界 | accept-risk（本轮不改 blur 边界则低） |
