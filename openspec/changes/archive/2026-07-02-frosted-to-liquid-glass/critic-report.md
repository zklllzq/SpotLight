---
type: Review Report
title: Critic — frosted-to-liquid-glass
description: Phase 2 需求挑战报告（req-to-deliver）。
tags: [req-to-deliver, critic, phase-2]
timestamp: 2026-07-02T01:40:00+08:00
change: frosted-to-liquid-glass
---

## 需求挑战报告：frosted-to-liquid-glass

### 核心假设（需验证）

- **[假设1] AGSL 单 pass shader 在不降级前提下不影响 LLM 推理**：挑战理由 — AGSL 在 GPU 合成，但 LightSpot 端侧 LLM 推理（llama.cpp 系）若启用 GPU 后端 offload 会与 shader 抢占同一 GPU 单元；plan 假设"LLM 推理 CPU/NPU 主导"未验证。需 Phase 3 前确认 OnDeviceLlmManager 当前推理后端（CPU only / GPU offload / NPU），若用 GPU 则"不降级不影响推理"假设不成立。
- **[假设2] Haze 1.6.10 多层 tint + rim light 能逼近液态玻璃**：挑战理由 — Haze 无 lensing（折射位移），方案 B 本质是"增强毛玻璃 + 边缘高光"，与 iOS 26 液态玻璃的"流动折射感"视觉差距可能仍大；用户在 stop1-d-2 选"以 iOS 26.5 效果为目标"暗示对视觉质感要求高，方案 B 默认路径（开关关）能否满足"液态玻璃升级"发版亮点？
- **[假设3] iOS 26.5 液态玻璃效果可在 Android AGSL 复刻**：挑战理由 — iOS 26.5 液态玻璃是系统级渲染（可能涉及 Metal 私有 API / MaterialX / 系统级折射算法），Android AGSL 能否复刻同等质感未验证；Phase 3 前需调研 iOS 26.5 视觉特征并评估 AGSL 复刻边界，否则"以 iOS 26.5 为目标"可能是空想。
- **[假设4] 抬 minSdk 31 不影响现有用户**：挑战理由 — 现有用户中 API 26-30 占比无数据；若切断这部分用户，是否需提前在 README/UPGRADE 迁移说明警示？distribution 渠道是否有 minSdk 约束？
- **[假设5] 液态玻璃开关默认关，用户主动开启**：挑战理由 — 默认关意味着大部分用户走方案 B（增强毛玻璃），"液态玻璃升级"作为 1.4.7.01 发版亮点在默认状态下用户感知不到 C 方案；是否应默认开（API 33+）？或发版后通过运营引导开启？

### 缺失场景

- **端侧推理期间页面可读性**：推理期间液态玻璃不降级 → blur 层持续渲染；若用户正在看推理结果（AI 速览/摘要卡），液态玻璃的折射/lensing 是否干扰结果文字可读性？plan 仅关注 GPU 占用，未评估视觉可读性。
- **低性能 GPU 设备（API 33+ 但 GPU 弱）**：如低端联发科/旧高通骁龙，AGSL shader 可能卡顿；plan"不降级"原则下无热/性能降级机制，是否会导致 UI 卡死或帧率暴跌？
- **热状态与电池**：持续 GPU shader 工作（多组件同屏 3 处 + 滚动期间）可能触发热降频；plan 明确"不引入热/电量降级"，但 Android 系统级 thermal throttling 会强制降频，AGSL shader 在 throttled GPU 上可能掉帧；用户感知是否可接受？
- **横屏 L 形 AGSL 拐角 lensing 失真**：拐角处 lensing 位移叠加可能导致内容"扭曲"或"撕裂"；plan 提"shader 边缘处理覆盖 L 形拐角"但未给出几何方案，是否需矩形 vs L 形分桶 shader？
- **「我的习惯」近期阅读可点击行为**：拆为 `UnifiedCard` 后，`UnifiedCard` 自带 onClick + 按压动效（整卡点击）；但近期阅读是列表内多项点击（每条 fact 独立打开文章），整卡 onClick 不适用 → 需用 `UnifiedCard(onClick = {})` 空点击 + 内部 Column.clickable，或保留 `UnifiedCardContainer`；stop1-d-1 选 opt-split 与近期阅读的列表点击交互存在张力。
- **配置导入导出跨 API 版本**：33+ 设备导出 `liquid_glass_enabled=true` → 导入 31-32 设备后 DataStore 值为 true 但开关 UI 不显示（API<33 整组不渲染）；用户无法关闭一个"看不见的开关"；是否导入时按目标设备 API 过滤？或 31-32 设备虽不显示开关但尊重 true 值走方案 B（无影响，因 31-32 本就走 B）？需澄清语义。
- **「我的习惯」页面 frosted 体系内液态玻璃覆盖**：该页经 SettingsSubpageLazyScaffold → TopBarFrostedBackdropHost 在 frosted 体系内，液态玻璃升级会自动覆盖其顶栏；但三组别卡片内容本身不模糊（非 frosted），用户要求"统一卡片组件"是 UI 规范化，与液态玻璃渲染无直接关联 — 需确认是否期望卡片本身也有液态玻璃质感（未来扩展）还是仅顶栏液态 + 卡片规范化。

### 优先级疑问

- **方案 C AGSL P0 还是 P1？** 用户要求 B+C 都做，但 C 默认关 → 大部分用户用 B；C 的开发成本（AGSL shader + RuntimeShader + 真机调参）是否与默认关的收益匹配？是否应 C 默认开（API 33+）以让发版亮点可感知？
- **「我的习惯」卡片重构 P0？** 与液态玻璃主线（顶栏/底栏/Rail 渲染）无直接技术关联，是搭车 UI 规范化需求；同 change 合并是否合理？若独立 change 可降低本 change 复杂度与 QA 范围。
- **minSdk 抬 31 与版本号 bump 1.4.7.01 P0？** 用户明示 → P0；但 minSdk 抬升是破坏性变更，UPGRADE 迁移说明须明确告知 API<31 用户无法升级。

### 用户故事矛盾

- **"液态玻璃升级"（视觉飞跃） vs "开关默认关"（大部分用户看不到 C）**：若液态玻璃是 1.4.7.01 核心卖点，默认关使大部分用户感知不到；矛盾点 — 默认关是为了稳妥（C 是高阶实验），还是疏漏？若稳妥，发版说明须明确引导用户开启。
- **"推理期间不降级" vs "功耗不暴增"**：不降级 = GPU 持续工作 = 功耗增加；plan 靠"静态不重算 + 单 pass + 降采样"控制，但滚动/动画期间仍持续 GPU；若用户长时间滚动 + 推理并行，功耗是否"暴增"需真机实测，plan 的"功耗不暴增"是无验证承诺。
- **"统一渲染入口 LiquidGlassBackgroundLayer" vs 「我的习惯」拆 UnifiedSectionLabel+UnifiedCard**：前者是液态玻璃渲染基础设施（frosted 体系），后者是普通卡片 UI 规范化（非 frosted）；两者技术栈正交，同 change 合并增加 QA 复杂度但无技术协同。

### 待解决清单（可写入 PRD 遗留问题）

- [ ] 确认 OnDeviceLlmManager 推理后端（CPU/GPU/NPU）— 决定"不降级不影响推理"假设是否成立
- [ ] Phase 3 前调研 iOS 26.5 液态玻璃视觉特征（折射强度/高光位置/边缘软化）并评估 AGSL 复刻边界
- [ ] 评估方案 C 默认开关值（关 vs 开）对发版亮点可感知性的影响
- [ ] 明确低性能 GPU 设备 + 热降频场景下 AGSL 是否需要"参数级优化"降级路径（非方案切换，但需预案）
- [ ] 「我的习惯」近期阅读列表项点击与 UnifiedCard 整卡 onClick 的兼容方案
- [ ] 配置导入导出跨 API 版本（33+ → 31-32）开关值语义澄清
- [ ] 「我的习惯」卡片是否需要液态玻璃质感（未来扩展）还是仅顶栏液态 + 卡片规范化
- [ ] minSdk 抬 31 的用户占比数据 / UPGRADE 迁移说明文案
- [ ] TopBarFrostedHorizontalPlate 死代码清理（已决策 opt-cleanup，列入 tasks）

### 记忆回归检查

| mem-id | scene | 本需求是否可能再犯 | 决策 |
|---|---|---|---|
| mem-001 | unified-dialog-fade | 不适用（本 change 不动 UnifiedDialog） | accept-risk |
| mem-002 | unified-image-crossfade | 不适用 | accept-risk |
| mem-003 | topbar-frosted-glass | **可能再犯** — 本 change 删除 API≤30 降级分支，若实现时残留半透明回退即违反 | must-fix-before-propose（Phase 3 design 须显式声明删除降级分支 + Phase 7 更新 memory） |
| mem-004 | chip-layout-margins | **可能再犯** — rim light Canvas 叠加若为腾空间改 chip 行 padding 即违反 | must-fix-before-propose（Phase 5 实现时自检） |
| mem-005 | image-cache-authoritative | 不适用 | accept-risk |
| mem-010 | llm-prompt-quality | **可能再犯** — 若 AGSL 影响推理导致缩短输入换性能，违反"禁止缩短 LLM 输入换 NPU 性能" | must-fix-before-propose（Phase 3 前确认推理后端 + 不降级路径） |
| mem-015 | unified-panel-gesture | 不适用（本 change 不动统一面板手势；未来扩展相关） | accept-risk |
| mem-018/029 | foreground-task-lease / capability-userstop | 不适用 | accept-risk |
| mem-020/021/033 | ai-insight / lazycolumn-key | 不适用 | accept-risk |
