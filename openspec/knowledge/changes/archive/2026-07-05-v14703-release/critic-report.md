---
type: Review Report
title: Critic — v14703-release
description: Phase 2 需求挑战报告（req-to-deliver）。
tags: [req-to-deliver, critic, phase-2]
timestamp: 2026-07-04T16:13:00+08:00
change: v14703-release
---

## 需求挑战报告：v14703-release（13 项改造）

### 核心假设（需验证）

- **[视频根因假设未验证]**：explore-notes 假设「ArticleContentParser 抽取的是 player URL 非 .mp4 直链，需建 DiantvPlayInfoResolver 网络解析」。但 Phase 1 未 logcat 复现，若实际根因是 `VideoSourceResolver` 正则被某 edge case 绕过（如 URL 编码、大小写、多 query 顺序），或 `<video>` src 已是直链但 `parseVideoElement` 未读 `data-src`，则整个网络解析器路线白做。**为什么是问题**：DiantvPlayInfoResolver 涉及网络请求 + HTML/JS 正则，实现成本高且易被站点改版打破，未验证根因就投入可能浪费。
- **[Haze 在独立 VRI 内能生效]**：决策 `remove-both` 移除窗口 `FLAG_BLUR_BEHIND` 后，背板毛玻璃完全靠③Haze。但 UnifiedPanel（M3 ModalBottomSheet 独立 VRI）与 UnifiedDialog（`androidx.compose.ui.window.Dialog` 独立窗口）的背板在独立 VRI 内，Haze 采样需同 VRI 内容源，独立 VRI 内没有「面板背后的页面内容」可采样。**为什么是问题**：mem-040 明确「Haze 采样+外层 AGSL 在 1.6.10/2.0 均冲突；方案 C 须等官方 `haze-liquidglass` Maven」。若 Haze 在独立 VRI 不生效，移除②后背板毛玻璃完全失效，与「修复背板毛玻璃不生效」目标矛盾。
- **[16dp 显隐阈值合适]**：阶段 D1 假设「内容上划 16dp 后底板出现」阈值合适。但 16dp 是 chip 边距冻结值（mem-004），复用同值可能混淆语义；且 16dp 极小，用户轻微滚动即触发，可能不如 1.4.7.02 恒显设计稳定。**为什么是问题**：1.4.7.02 刻意移除显隐改恒显，本次恢复显隐是回退设计决策，需确认 16dp 阈值经真机体验验证。
- **[12 能力×5 行=60 卡片可滚动]**：阶段 G 假设 60 行卡片列表可滚动且用户查找效率可接受。但 12 能力各 5 行连体卡片组，组间 16dp+组标签，总高度远超一屏，用户找某能力需大量滚动。**为什么是问题**：当前 12 张独立卡 + `Spacer(12.dp)` 同样长，但连体卡片组视觉更重，可能加剧滚动疲劳；未评估分组折叠或搜索。
- **[OEM Doze 不杀]**：阶段 E2 假设「锁屏息屏切 RUNNING_FULL + FGS + WakeLock」后任务能真运行。但 mem 提到 ColorOS/Doze 需电池白名单，1px overlay 无悬浮窗权限时直接 return。**为什么是问题**：FGS + WakeLock 不等于 OEM 后台白名单，息屏 5 分钟后仍可能被系统冻结，「真正执行」目标在部分设备上不可达。
- **[handoff 顺序固化能杜绝补批次]**：阶段 F 假设把 handoff 顺序抽成不可重排序函数即可杜绝补批次。但 mem-020/021/024 显示 merge/worker 陷阱多（skip 幽灵、worker launch 前未 claim、queueEmpty retain），单一顺序固化可能只堵了 1 个漏洞。**为什么是问题**：补批次根因可能是 worker stale generation + bump 代际竞态，顺序固化未必覆盖。

### 缺失场景

- **[diantv token 过期]**：URL 含 `e=1783135582`（时间戳）+ token，enrich 后直链也已过期则无法播放。缺 token 刷新机制（重新请求 player 页获取新 token URL）。**为什么是问题**：用户点开文章时视频可能已过期，DiantvPlayInfoResolver 一次性 enrich 不够。
- **[API ≤30 背板毛玻璃降级]**：minSdk 31 已删 API≤30 降级分支（mem-003），但移除窗口 blurBehind 后，API 31 设备若 Haze 不生效，背板毛玻璃无任何 fallback。**为什么是问题**：API 31 是 minSdk，最老设备可能完全无毛玻璃。
- **[横屏双栏下顶栏 16dp 显隐]**：阶段 D1 未定义横屏双栏（左列表+右文章）下 16dp 显隐行为 — 左列表滚动 vs 右文章滚动，哪个驱动顶栏底板？或两栏都驱动？**为什么是问题**：横屏下顶栏横跨双栏，单侧滚动触发显隐会造成视觉割裂。
- **[AI 能力开关 DISABLED 切回的默认 choice]**：阶段 G 开关 `checked = currentChoice != DISABLED`，`onCheckedChange` 映射 `DISABLED` ↔ 默认 choice。但「默认 choice」是什么未定 — CLOUD_ONLY? 上次值? AiCapability 默认? **为什么是问题**：用户关再开后运行方式不一致体验。
- **[后台任务电池白名单申请 UI]**：阶段 E2 缺电池白名单申请流程。**为什么是问题**：无白名单时息屏任务仍可能被杀，需引导用户授权。
- **[AI 分流 bump 抑制 5s 内新候选持续]**：阶段 F 「bump 代际短期抑制 5s」若 5s 内新候选持续到来，抑制会否导致速览永远不跑。**为什么是问题**：抑制窗口过长则速览饥饿，过短则补批次复发。
- **[图片 hero 顶栏遮挡 open 项]**：mem-045 「顶栏部分遮挡时 hero 宽度对齐仍 open」，阶段 B 是否解决未明。**为什么是问题**：若不解决，GIF 圆角过渡修复后顶栏遮挡场景仍有视觉缺陷。
- **[统一面板短内容 min height]**：阶段 C4 修复「未撑满拉到 max」，但短内容（1 项 HiddenTags）高度是否需 min height 防止过矮。**为什么是问题**：仅去 max 不设 min 可能导致 1 项面板高度过小不美观。
- **[输入框对齐 UnifiedButton 后与按钮边界]**：阶段 D2 输入框底板对齐 UnifiedButton scrim 0.62/0.45，但按钮也在顶栏，同色后输入框与相邻按钮视觉边界模糊。**为什么是问题**：输入框与按钮需可区分，否则用户难辨可点 vs 可输入。

### 优先级疑问

- **[13 项全 P0?]**：阶段 C/D 视觉调整 vs 阶段 E/F 后台任务修复 — 后者影响功能可用性（息屏预向量化不跑），前者影响观感（毛玻璃/底板色），是否同优先级？**为什么是问题**：若资源有限，视觉调整可能挤占功能修复时间。
- **[diantv 单站点视频适配 P0?]**：DiantvPlayInfoResolver 涉及网络解析 + 站点改版维护成本，若 diantv 仅偶现于一两篇文章，投入是否过重。**为什么是问题**：单站点适配 ROI 可能低于通用直链识别增强。
- **[横屏侧栏改主题色蓝 P0?]**：D4 横屏侧栏改色，横屏使用频率是否值得。**为什么是问题**：横屏是次要形态，改色是纯视觉，优先级可能低于 E/F。
- **[AI 能力管理设置页视觉重构 P0?]**：G 阶段视觉重构（卡片组+开关），功能不变，是否比后台任务修复紧急。**为什么是问题**：设置页用户访问频率低，重构投入与收益比。

### 用户故事矛盾

- **[移除背后遮罩 blur vs 修复背板毛玻璃]**：用户要求「移除背后遮罩 blur 只保留暗色遮罩」+「修复背板毛玻璃不生效」。但窗口 `FLAG_BLUR_BEHIND`（②）当前是独立 VRI 内背板毛玻璃的唯一可靠手段，移除②后靠③Haze — mem-040 明确 Haze 在独立 VRI 不可用。**冲突**：移除②与修复背板毛玻璃在独立 VRI 内 mutually exclusive。
- **[顶栏底板色=页面背景色 vs 保留透明度+毛玻璃]**：页面背景色 `#F0F1F2`/`#000000` 是不透明色，frosted tint 用此色 + scrim alpha 后，透过的仍是页面背景色本身，毛玻璃模糊的是页面背景色内容 — 视觉上与「不透明页面背景」几乎无差别。**冲突**：保留毛玻璃的意义在独立 VRI/弹窗内（背后有不同内容），顶栏背后就是页面背景，模糊页面背景 = 看不出毛玻璃。
- **[输入框对齐 UnifiedButton vs 与嵌入背板有区分]**：决策要求「底板色与嵌入背板有区分」+「对齐顶栏内 UnifiedButton 颜色透明度」。但顶栏内按钮 scrim 0.62/0.45 与顶栏背板 frostedChromeBarColor scrim 0.50/0.35 接近，输入框对齐按钮后与顶栏背板区分度有限。**冲突**：「与背板有区分」和「对齐按钮」可能无法同时满足。
- **[后台任务息屏真运行 vs NPU 后台受限]**：阶段 E2 要求「锁屏息屏真正执行」，但 mem-034 NPU 后台 gate（`OnDeviceNpuBackgroundGate.shouldDeferBackgroundNpuWork`）在息屏时可能仍 defer NPU 工作。**冲突**：NPU 后端预向量化在息屏时仍受限，「真正执行」仅对 CPU/OpenCL 后端成立。

### 待解决清单（可写入 PRD 遗留问题）

- [ ] **stop2-d-video-root-cause**：阶段 A1 视频根因未 logcat 验证，DiantvPlayInfoResolver 路线基于假设
- [ ] **stop2-d-haze-vri-feasibility**：阶段 C2 `remove-both` 决策假设 Haze 在独立 VRI 内能生效，与 mem-040 冲突
- [ ] **stop2-d-topbar-16dp-threshold**：阶段 D1 16dp 显隐阈值未真机体验验证，且 1.4.7.02 恒显设计是刻意决策
- [ ] **stop2-d-ai-cap-60-rows-ux**：阶段 G 60 行卡片列表滚动疲劳，未评估分组折叠/搜索
- [ ] **stop2-d-oem-doze-whitelist**：阶段 E2 OEM Doze 电池白名单未覆盖，息屏真运行在部分设备不可达
- [ ] **stop2-d-handoff-order-sufficiency**：阶段 F handoff 顺序固化能否覆盖 mem-020/021/024 全部陷阱
- [ ] **stop2-d-diantv-token-expiry**：阶段 A1 diantv token 过期无刷新机制
- [ ] **stop2-d-api31-haze-fallback**：阶段 C2 移除窗口 blur 后 API 31 最老设备毛玻璃 fallback
- [ ] **stop2-d-landscape-topbar-reveal**：阶段 D1 横屏双栏下顶栏 16dp 显隐行为未定义
- [ ] **stop2-d-ai-cap-disable-default-choice**：阶段 G 开关 DISABLED 切回的默认 choice 未定
- [ ] **stop2-d-bump-suppression-starvation**：阶段 F bump 代际抑制 5s 窗口可能致速览饥饿
- [ ] **stop2-d-hero-topbar-occlusion**：阶段 B 是否解决 mem-045 顶栏遮挡 hero 宽度对齐 open 项
- [ ] **stop2-d-panel-min-height**：阶段 C4 短内容面板是否需 min height
- [ ] **stop2-d-input-button-boundary**：阶段 D2 输入框对齐 UnifiedButton 后与按钮视觉边界
- [ ] **stop2-d-npu-background-defer**：阶段 E2 NPU 后端息屏仍受限，与「真正执行」矛盾
- [ ] **stop2-d-priority-visual-vs-functional**：13 项是否同优先级，视觉 vs 功能修复排序

### 记忆回归检查

| mem id | 教训 | 本需求是否可能再犯 | 决策建议 |
|--------|------|------------------|---------|
| mem-040 | Haze 采样+外层 AGSL 冲突；方案 C 须等官方 haze-liquidglass Maven，禁自研 AGSL | **可能再犯** — 阶段 C2 `remove-both` 靠 Haze 实现独立 VRI 背板毛玻璃，若 Haze 不可用而引入自研 AGSL 则触犯 | `must-fix-before-propose` — 立项前须验证 Haze 在独立 VRI 可行性，不可行则改回 `remove-1-keep-2` |
| mem-044 | UnifiedCircleButton 禁止擅自换 shadow 方案；CircleShape platform shadow 易八边形化 | **可能再犯** — 阶段 D3 改按钮置灰若顺手调整 shadow | `must-fix-before-propose` — D3 仅改 alpha，禁动 shadow |
| mem-049 | UnifiedMenu 禁止按 Screen 分叉 overlay/anchor；全站同一管线 | **可能再犯** — 阶段 G 改菜单锚点从胶囊 Box 到卡片 Box | `must-fix-before-propose` — 须用 UnifiedMenuSettingRow 标准管线，禁分叉 |
| mem-051 | Dialog/Panel blur/透明度对齐须改 UnifiedGlassSurface 等单点，禁 Screen 局部 patch | **核心约束** — 阶段 C 全程 | `must-fix-before-propose` — 所有 blur/透明度改动集中在 UnifiedGlassSurface/FrostedChrome |
| mem-053 | 全屏 hero 须容器四角插值形变，禁 graphicsLayer scale/pivot 替代 | **核心约束** — 阶段 B | `must-fix-before-propose` — GIF 圆角动态化须沿用 computeHeroDisplayRect/computeHeroCornerMorphProgress |
| mem-045 | 全屏看图顶栏部分遮挡时 hero 宽度对齐仍 open | **可能再犯** — 阶段 B 若不解决顶栏遮挡 | `accept-risk` 或 `defer-to-prd` — 本次可只修 GIF 圆角，顶栏遮挡 open 项另立 |
| mem-004 | chip 边距铁律，禁改 padding/margin/行高凑 overflow | **不适用** — 阶段 D 不涉 chip 按压 | `accept-risk` — 不涉 |
| mem-020 | AI 速览 merge：skip 桶仅 prune existingPending；候选不得被 skip 过滤 | **可能再犯** — 阶段 F 改 skip 同步 | `must-fix-before-propose` — 严守 |
| mem-021 | worker 须 launch 前同步置 batchJob 并原子 claim workQueue | **可能再犯** — 阶段 F worker stale generation 恢复 | `must-fix-before-propose` — 严守 |
| mem-024 | merge preserve 禁 skip/processed 幽灵；queueEmpty 禁 retain；dismiss 仅当 newPending 为空 | **可能再犯** — 阶段 F | `must-fix-before-propose` — 严守 |
| mem-022 | 修 AI 速览须先拉 logcat 再改；禁 pending/phase 补丁式双入口 | **可能再犯** — 阶段 F | `must-fix-before-propose` — 须先 logcat 复现 |
| mem-029 | 用户列表取消设 `userStopRequested`；能力 disable 不设 | **可能再犯** — 阶段 G 开关映射 DISABLED | `must-fix-before-propose` — 严守 |
| mem-032 | worker 空退/无成果 requeue 后须立即 `backgroundWorkStateNotifier` 触发 `resumeSchedule` | **可能再犯** — 阶段 E2/F | `must-fix-before-propose` — 严守 |
| mem-036 | `suspend fun` 不自动切 IO 线程；重过滤与 I/O 须 `withContext(Dispatchers.IO)` | **可能再犯** — 阶段 F | `must-fix-before-propose` — 严守 |
| mem-034 | NPU 争用判定单一来源 `PreVecWorkBlockers.isBlockedByMainLlmModelLoad()`；CPU/OpenCL embedding 不受主 LLM 加载阻塞 | **可能再犯** — 阶段 E2 改后台任务执行 | `must-fix-before-propose` — 不得旁路 Policy |
| mem-039 | 液态玻璃开关 `LocalLiquidGlassEnabled` 须应用根顶层注入；子树禁 provides | **可能再犯** — 阶段 C/D 改毛玻璃 | `must-fix-before-propose` — 不得在子树 provides |
| mem-041 | 我的习惯全组须 `UnifiedSectionLabel`+`UnifiedCard` | **参考** — 阶段 G 对齐此规范 | `must-fix-before-propose` — 严守 |
| mem-046 | 文章回顶 overlay/正文层与 postScrollMotionSuppressMs 反复改错；禁止对齐 HEAD 修回顶动效 | **不适用** — 本需求不涉回顶 | `accept-risk` — 不涉 |
| mem-050 | 可选中 UnifiedTag 按压左上角闪影 open；修须走 InteractiveChipPressPopup 时序/anchor | **不适用** — 本需求不涉 chip | `accept-risk` — 不涉 |
| mem-054 | PhotoView hero 阶段 addon=1；最大放大屏宽×3 | **可能再犯** — 阶段 B 须保留此行为 | `must-fix-before-propose` — 保留 |
