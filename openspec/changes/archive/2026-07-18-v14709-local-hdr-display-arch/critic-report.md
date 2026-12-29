---
type: Review Report
title: Critic — v14709-local-hdr-display-arch
description: Phase 2 需求挑战报告（req-to-deliver）。
tags: [req-to-deliver, critic, phase-2]
timestamp: 2026-07-17T16:40:00+08:00
change: v14709-local-hdr-display-arch
---

## 需求挑战报告：局部 HDR 架构改造

### 核心假设（需验证）

- **假设"主窗口回 SDR 即解决功耗/发热"**：局部 HDR overlay 仍会触发该 layer 的 HDR 合成，SurfaceFlinger 的 SDR dimming 机制在局部 HDR 出现时是否仍对整窗 SDR 生效？若局部 HDR 触发整屏亮度策略变化，功耗收益是否被抵消？需验证 per-layer HDR 是否真的"只让那块 HDR、其余 SDR 不被 dim"。
- **假设"SurfaceView overlay 能精确同步按压形变/跟手动画"**：跨 Surface 的坐标/动画同步在 Compose 里无现成机制，光晕跟手延迟/割裂风险高。UnifiedInteractiveChromeState 在 Compose 侧，SurfaceView 自渲染在另一线程，状态传递与帧对齐是未解难题。
- **假设"AGSL gainmap 合成能正确还原 Ultra HDR"**：官方 gainmap 公式有多个变体（min/max ratio、epsilon、displayRatioForFullHdr），不同 OEM 实现可能差异，自渲染结果可能与系统 ImageView 渲染不一致，导致 HDR 图片在不同设备显示不一致。
- **假设"用户能感知光晕 HDR vs SDR 的差异"**：按压光晕是瞬时交互（<300ms），超白 vs SDR 白在暗色主题下视觉差异是否值得 SurfaceView overlay 的复杂度与 ANR 风险？这是全屏高频效果，overlay 成本最高。
- **假设"per-layer API 34/35 覆盖足够用户"**：API 34（Android 14）/35（Android 15）设备占比？低版本降级 SDR 是否让用户感觉"HDR 开关无效"？Gainmap 也是 API 34+，低版本完全无 HDR 图片。
- **假设"HDR 开关默认开"**：用户核心诉求是"降低功耗发热"，但开关默认开意味着 HDR 仍生效（局部），功耗仍高于纯 SDR。若用户首要诉求是功耗，默认关是否更贴切？默认开与"降功耗"诉求存在张力。

### 缺失场景

- **HDR 图片全屏画廊混合 HDR/SDR**：用户在全屏画廊快速滑动多张混合 HDR/SDR 图片，每张切一次 window.colorMode 是否闪烁？切回 SDR 时机？plan 只说"进入切 HDR、退出切回"，未覆盖画廊内多图切换。
- **内联 HDR 视频在嵌套块无 listState**：plan 说"嵌套块（Quote/Collapsible）无 listState 的内联场景需评估 SurfaceView 是否可用"，未定论。若不可用，嵌套块内 HDR 视频是否退化为封面点击全屏？
- **HDR 图片正文内联滚动出视口回收**：gainmap 解码耗时，SurfaceView 在 LazyColumn 滚动时复用/回收，是否卡顿？Coil 缓存 gainmap 解码结果还是每次重新解码？
- **HDR 开关切换瞬间**：正在播放的 HDR 视频/显示的 HDR 图片如何平滑降级到 SDR？是否需要重建 Surface？切换瞬间是否闪烁/黑屏？
- **截图亮度**：HDR 内容截图仍变 SDR（官方限制），README 说明是否足够？用户截图分享 HDR 图片变暗是否会被当 bug 反馈？
- **非 HDR 设备开关可见性**：plan 说 Phase 0 始终显示开关，Phase 4 加 capable 门控。Phase 0 到 Phase 4 交付间隔内，非 HDR 设备用户看到"无效开关"（开了也无 HDR），是否误导？
- **HDR 视频全屏 Activity 快速进出**：退出切回 SDR，若用户快速进出是否闪烁？colorMode 切换的帧延迟。
- **WebView 嵌入视频 HDR**：plan 说 YouTube/B站"基本无法做应用级局部 HDR"，但 HDR 开关开时用户看 YouTube HDR 视频，实际走 Chromium，开关对 WebView 无控制，是否误导用户以为 WebView 视频 HDR 受控？
- **HDR 图片全屏切窗口 colorMode 与 hero 形变交互**：mem-053 要求 hero 容器四角插值形变，切 colorMode 是否影响 hero 渲染管线？两者时序？
- **HDR 视频内联 SurfaceView 与液态玻璃方案 C Backdrop 叠层**：方案 C 用 Kyant Backdrop，内联视频 SurfaceView 打洞是否破坏 Backdrop 合成？z-order 冲突？
EOF
echo "part1 written"
### 优先级疑问

- **Phase 5 光晕 overlay HDR 是否 P0**？光晕是瞬时交互（<300ms），HDR 收益 vs SurfaceView overlay 成本/ANR 风险比是否合理？全屏高频效果 overlay 成本最高，是否应降优先级或砍掉，仅保留 SDR 光晕 + HDR 图片/视频？
- **Phase 4 正文内联 HDR 图片（最难）是否 P0**？Phase 3 全屏 HDR 图片已覆盖主要看图场景，正文内联 HDR 图片（缩略尺寸）的 HDR 收益是否值得 AGSL 自渲染 SurfaceView 的工程量与列表性能风险？是否可 defer 到后续版本？
- **Phase 2B 内联 HDR 视频叠层重构是否 P0**？Phase 2A 全屏 HDR 视频已覆盖主要观看场景，内联叠层重构风险高（mem-098 ANR 死断言），是否先只做 2A，2B defer？

### 用户故事矛盾

- **"降低功耗发热" vs "光晕/HDR 图片/HDR 视频都要局部 HDR"**：局部 HDR 仍触发 HDR 合成功耗，只是范围缩小。若用户核心诉求是功耗，HDR 开关默认开与"降功耗"诉求存在张力——默认关是否更贴切？或开关默认开但光晕这种高频瞬时效果不接 HDR（只 HDR 图片/视频接）？
- **"截图亮度正常" vs "HDR 内容正确显示 HDR"**：HDR 内容截图仍变 SDR（官方限制），两者无法同时满足。用户"截图亮度正常"诉求针对的是当前整窗 HDR 导致 SDR 截图变暗，改造后主窗口 SDR 截图恢复正常；但 HDR 图片/视频截图仍变 SDR。README 说明是否够？用户预期管理？
- **"局部 HDR" vs "SurfaceView 打洞破坏 Compose 叠层"**：局部 HDR 的载体（SurfaceView）天然打洞，与现有 Compose 叠层（封面 crossfade/缓冲蒙层/液态玻璃 Backdrop）冲突。用户要"局部 HDR"但现有视觉架构依赖 Compose 同层叠合，两者存在载体冲突。

### 待解决清单（可写入 PRD 遗留问题）

- [ ] 验证 per-layer HDR 是否真的"只让那块 HDR、其余 SDR 不被 dim"，还是仍触发整屏 dimming
- [ ] 光晕 SurfaceView overlay 与按压形变/跟手动画跨 Surface 同步方案（POC）
- [ ] AGSL gainmap 合成公式与系统 ImageView 渲染一致性验证（多设备）
- [ ] HDR 图片全屏画廊混合 HDR/SDR 切 colorMode 策略
- [ ] 内联 HDR 视频在嵌套块无 listState 场景定论
- [ ] HDR 图片正文内联滚动 gainmap 解码性能（Coil 缓存策略）
- [ ] HDR 开关切换瞬间平滑降级（重建 Surface？闪烁？）
- [ ] 非 HDR 设备开关可见性策略（Phase 0 vs Phase 4 门控时机）
- [ ] WebView 嵌入视频 HDR 受控预期管理（开关对 WebView 无效）
- [ ] HDR 视频内联 SurfaceView 与方案 C Backdrop z-order 冲突
- [ ] HDR 开关默认值与"降功耗"诉求的张力（默认开 vs 默认关）
- [ ] Phase 5 光晕 overlay HDR 是否保留（P0 vs 砍/降级）
- [ ] Phase 4 正文内联 HDR 图片是否 defer
- [ ] Phase 2B 内联 HDR 视频是否 defer

### 记忆回归检查

| mem | 条目 | 本需求是否可能再犯 | 处置 |
|---|---|---|---|
| mem-076 | ANR 禁止降视觉/动效 | 可能：Phase 5 光晕 overlay 引入 SurfaceView 可能 ANR，不能为 ANR 降光晕形变；须架构修 | must-fix-before-propose |
| mem-070 | UnifiedInteractiveChromePhysics | 可能：Phase 5 overlay 须复用 state/physics，不得旁路 | must-fix-before-propose |
| mem-031 | ArticleImageBlockContent 统一入口 | 可能：Phase 4 须在入口内分支，不分叉 | must-fix-before-propose |
| mem-053 | 全屏 hero 容器四角插值 | 可能：Phase 3 切 colorMode 不得破坏 hero 形变 | must-fix-before-propose |
| mem-004 | chip 边距铁律 | 不适用：本次不动 chip 边距 | accept-risk |
| mem-039 | 液态玻璃开关顶层注入 | 已遵循：LocalHdrDisplayEnabled 同范式 | accept-risk |
| mem-083 | UPGRADE/README 覆盖全部主题 | 已纳入 doc_refresh | accept-risk |
| mem-056 | TDD 同步单测 | Phase 5 须 RED→GREEN→BUILD | must-fix-before-propose |
| mem-098 | RegressionTest 死断言 | 新增 HDR 测试，不动现有 | accept-risk |
| mem-043 | installDebug 验证 debug 包名 | QA 阶段用 com.xmankevin.lightspot.debug | accept-risk |
| mem-005 | 图片缓存以 Repository 为准 | HDR 图片缓存仍走 Repository，原字节保留 gainmap | accept-risk |
| mem-079 | UnifiedTag 接 UnifiedInteractiveChrome | Tag 光晕走同 chrome，Phase 5 不得分叉 | must-fix-before-propose |
