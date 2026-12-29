---
type: Review Report
title: Critic — info-card-cache-ui-glass-14620
description: Phase 2 需求挑战报告（req-to-deliver）。
tags: [req-to-deliver, critic, phase-2]
timestamp: 2026-06-27T12:00:00+08:00
change: info-card-cache-ui-glass-14620
---

## 需求挑战报告：info-card-cache-ui-glass-14620

> 对 v1.4.6.20 四条需求 + STOP_1 已锁定决策做四维挑战。**只提问题，不给方案。**

---

### 核心假设（需验证）

- **「所有入口已走同一 FeedCard 即等于统一数据源」**：FeedCard 复用 UI 组件，但封面仍走独立 AsyncImage 路径；假设「组件相同 = 缓存相同」是否忽略了 Coil 键、Coordinator 状态、ImageCacheMemory 懒读时序等差异？

- **「ImageCacheRepository 单例已保证全局复用」**：Repository 持久化是 URL 级，但 Coil 内存/磁盘键与 FeedCover 键、Article 键分离；假设「写进 DataStore 就等于所有入口立即可见」是否成立？导入后 Coordinator.failedUrls 是否仍阻断显示？

- **「可见 + 指数退避重试能平衡体验与流量」**：未定义首退避间隔、上限、最大重试次数；假设用户「愿意在 logo 兜底后等待 30s 再试」是否有依据？弱网场景下是否会造成列表滚动时批量重试？

- **「所有有图片的地方都需要 thumb→full alpha」**：Feed 封面当前仅 76dp 单档解码，无 thumb/full 两档；假设「存在闪变」是否成立？若仅网络→本地硬切，与 thumb→full 是否同一问题？

- **「UnifiedImage 抽 crossfade API 可覆盖 7 类入口」**：GIF（UnifiedAnimatedImage）、视频首帧解码、DirectStream 封面路径不同；假设统一 API 不会误伤动画帧率或视频首帧时序？

- **「TopBar 组件自身 BlurEffect = 毛玻璃材质」**：用户明确不要 backdrop blur；BlurEffect 作用在组件背景板时，下方内容仍可能透过半透明 scrim 可见——这是否仍符合「不是背景内容模糊」的语义？API 31+ 与 API<31 视觉分叉是否可接受（用户已选维持纯色）？

- **「配置导入导出后体验与未迁移一致」**：image_cache_data 流式 IO 已有 spec，但未验证 import 后 FeedCoverLoadCoordinator / Coil 键 / allowlist 清理的联合行为；假设「导出包内有的 URL 导入后必现封面」是否覆盖 partial import、键变体（`_noref`）？

---

### 缺失场景

- **封面失败 → logo → 退避重试 → 再次失败**：连续 N 次失败后是否永久 logo？用户是否需手动下拉刷新？与「除超时重试外不应重复缓存」的边界如何定义？

- **同一 FeedItem 在不同 Screen 同时可见**（如分屏 / 面板 + 列表）：Coordinator bump loadEpoch 是否导致另一处已加载封面闪烁重载？

- **配置导入覆盖本地缓存**：导入后旧 URL 被 allowlist 剔除；正在显示的卡片是否突然回退 logo？导入完成是否需要全局 invalidate？

- **离线模式**：Repository 有 data URI 但 Coil 未命中；重试策略在完全离线时是否空转耗电？

- **Dialog 内容刚好等于 scrollAreaMaxHeight 边界**：`maxValue==0` 与 `maxValue==1` 临界时渐隐是否闪烁？键盘弹出改变 scroll 高度时渐隐是否跳变？

- **Dialog 内嵌 LazyColumn**（若个别弹窗自定义 content）：仅外层 verticalScroll 包 fade 是否不够？

- **文章 ImageBlock 快速滚动**：HD 叠化进行中滚出视口再进入；alpha 动画是否重启导致闪变？

- **TopBar 在 HOME 主题色区 vs ARTICLE 浮层**：毛玻璃 scrim 色是否与 primaryContainer 品牌色冲突？播客页传入 `backgroundColor = surface` 的 override 是否仍走 glass？

- **低内存 / Coil 清缓存**：系统杀进程或 `CoilCacheCleaner` 后，DataStore 仍在但 Coil  miss；是否算「已缓存」需重下？与 req1「不应重复缓存」如何 reconcile？

- **新用户首装 vs 老用户升级**：Coil 键版本化若发生，升级后首次是否必然重下所有封面？

---

### 优先级疑问

- **req1 缓存统一 + 重试** 是否客观 P0？用户四条并列提出，但 explore 建议「缓存优先」——若工期紧，defer req4 TopBar 是否损害 v1.4.6.20 交付承诺？

- **req3「所有图片 alpha」** 范围极大（含视频封面、Feed、文章），是否应为 P0 还是 P1？Feed 单档封面可能无 thumb→full，纳入 P0 是否过度？

- **req2 Dialog fade** 用户限定「仅溢出滚动」——体验增益相对 TopBar glass 是否更低优先级？是否所有 Dialog 调用点都长内容？

- **req4 TopBar glass** API<31 维持现状 → 仅部分用户可见；是否仍值得与 req1 同版本 ship，还是应标为「API 31+ 增强」避免期望落差？

- **版本 1.4.6.20 四需求捆绑**：任一 req 回归是否阻塞发版？是否需 Phase 3 拆分 must-have / nice-to-have？

---

### 用户故事矛盾

- **故事 A**：「一处缓存，处处秒开」 vs **故事 B**：「封面超时 logo 兜底后，其它位置应重试」——重试期间其它位置是否仍显示 logo？若 A 要求立即读缓存，B 要求主动网络，二者在失败窗口内是否矛盾？

- **故事 C**：「导入导出后缓存一致」 vs **故事 D**：「超时重试除外、避免重复缓存」——导入后若网络仍失败，是否允许比未导入用户更多重试？

- **故事 E**：「所有图片 alpha 无闪变」 vs **故事 F**：「GIF 保持现状、不适用 thumb→full」——用户说「所有有图片的地方」，GIF 例外是否在 Phase 3 书面确认？

- **故事 G**：「TopBar 毛玻璃材质板」 vs **故事 H**：「API<31 维持当前纯色」——同一 App 内顶栏质感分裂，是否违背「统一顶部组件」的原始表述？

- **故事 I**：「Dialog 与 Panel 渐隐一致」 vs **故事 J**：「仅溢出才渐隐」——Panel 内 LazyColumn 与 Dialog 的 ScrollState 结构不同，「一致」指视觉还是行为？短 Dialog 无 fade 是否算不一致？

---

### 待解决清单（可写入 PRD 遗留问题）

- [ ] **C1** 退避重试参数（首间隔、倍率、上限、永久失败阈值）未定义
- [ ] **C2** Feed 封面无 thumb/full 两档时，req3 验收标准是什么（网络→本地 crossfade？还是仅文章 HD 路径？）
- [ ] **C3** 配置 import 后 Coordinator / Coil 全局 invalidate 策略未定义
- [ ] **C4** Coil 键统一是否导致升级用户大规模 cache miss（需 migration 或版本后缀策略）
- [ ] **C5** TopBar BlurEffect 半透明 scrim 色值与 primaryContainer 关系未定义；override backgroundColor 行为未定义
- [ ] **C6** API 31+ glass vs API<31 纯色 — 产品是否接受双轨视觉（用户已口头选 H，是否写入 spec 为非回归项）
- [ ] **C7** UnifiedAnimatedImage / 视频首帧是否明确排除在 req3 crossfade 之外
- [ ] **C8** Dialog 键盘弹起改变 scroll 高度时 fade 行为未定义
- [ ] **C9** 四需求是否全部 P0 进 1.4.6.20，或允许 Phase 3 拆分 scope
- [ ] **C10** 「标题等信息同一位置」— 除封面外，标题/摘要/标签是否也存在多数据源（FeedItem vs 本地 DB vs RSS 缓存）未探索

---

### 记忆回归检查

- `openspec/project-memory.md`：**不存在** — 无历史 memory 条目可回归；Phase 7 首次合并时须写入「Feed 封面双轨」「chip 边距铁律」「Unified 必用」等本项目约束。

---

**总结**：req1 技术债真实但「统一 FeedCard ≠ 统一缓存」需 Phase 3 design 拆层；req3 范围与 Feed 单档现实存在张力；req4 API 分叉与用户「统一 TopBar」表述需在 propose 阶段书面 reconcile。

---

## STOP_2 用户澄清与决策（revise-req）

| 议题 | 用户决策 |
|------|----------|
| 连续重试失败 | **永久 logo**，直至手动下拉刷新或 feed 刷新 bump |
| logo 期间 vs 一处缓存 | **不矛盾** — logo 展示时仍可在后台重试，成功则全局更新 |
| 四需求 scope | **全部 P0**，1.4.6.20 同版本 |
| req3/req4 API 31+ | **同版本 ship**；API&lt;31 维持现状 |
| Coil 清 vs DataStore 在 | **DataStore 为准 = 已缓存**；清 Coil 后从 DataStore 灌回，不重复联网 |
| C10 标题等 | **must-fix-before-propose** — 各入口统一 FeedItem |
| C2 Feed req3 验收 | **must-fix-before-propose** — 已写入 revised-requirements |
| C3 import invalidate | **must-fix-before-propose** — import 后刷新 Coordinator+Coil |
| C7 GIF 排除 | **待用户确认**（见 revised-requirements 大白话） |

### critic 项 disposition

| ID | disposition |
|----|-------------|
| C1 | defer-to-prd |
| C2 | must-fix-before-propose ✓ |
| C3 | must-fix-before-propose ✓ |
| C4 | defer-to-prd |
| C5 | defer-to-prd |
| C6 | accept-risk ✓ |
| C7 | **pending** |
| C8 | accept-risk ✓ |
| C9 | accept-risk ✓ |
| C10 | must-fix-before-propose ✓ |
| C11 Coil/DataStore | **pending** — 用户已口头确认 DataStore 权威，待 Ask 落盘 |
