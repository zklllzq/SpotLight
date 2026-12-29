---
type: Review Report
title: Critic — v14707-glass-pipeline-arch
description: Phase 2 需求挑战报告（req-to-deliver）。
tags: [req-to-deliver, critic, phase-2]
timestamp: 2026-07-11T17:32:00+08:00
change: v14707-glass-pipeline-arch
---

## 需求挑战报告：统一玻璃与交互 Chrome 架构收敛（v14707）

### 核心假设（需验证）

- **A1：1.4.7.06 视觉采样已正确** — 探索基于此假设认定「收敛不改矩阵语义」。挑战：无真机逐场景验收基线（顶栏上缘、MenuSample 含筛选行、glass-on-glass、Panel 跨 VRI、端侧推理并行）→ 收敛后无法证明「视觉等价」。若 A1 在某场景不成立，Session 薄委托会把**已有 bug 固化成契约**。

- **A2：散落 resolve* 是性能瓶颈主因** — plan 与 explore 把掉帧归因于「多消费者重复 resolve/订阅」。挑战：未提供帧时/Snapshot 重组计数证据；真实瓶颈可能在 Haze 库内部观察、Menu Subcompose、Panel snapshotFlow，而非 resolve 层。若 A2 不成立，Session 收敛对流畅度收益有限，纯属架构整洁度改善。

- **A3：扩 uiPerformanceProtected 不影响推理** — plan 假设「只让推理让路」即可减掉帧。挑战：浮层/横滑期间 PreVec 缩批/gap 已有；再扩窗可能让 PreVec 长期饥饿，影响收藏/搜索语义索引时效。未验证「保护窗时长 vs PreVec 赶进度」平衡点。

- **A4：GlassSampleSession 可薄委托现有 Local/resolve** — 假设包装不改变 resolve 顺序即等价。挑战：现有 resolve 依赖 CompositionLocal 读取时的**树位置语义**（Inside 标记、overlay host 标记）；Session 若在更高层解析，可能丢失「当前我在哪个源子树内」信息，sanitize 行为不等价。

### 缺失场景

- **S1：方案 B↔C 运行时切换** — 用户在设置切液态玻璃开关瞬间，hazeSource 已注册但 C 绘制路径激活/失活。未定义 Session 在切换帧的句柄迁移；可能瞬态 double sample 或漏 blur。
- **S2：Dialog 内再开 Dialog / Panel 内再开 Dialog** — 嵌套浮层的 OverlayCapture 二次捕获语义未在矩阵写清；当前 explore-notes 仅列单层 overlay。
- **S3：Panel 拖拽中 + 按压 Tag 同时** — mem-081 要求拖拽保玻璃、mem-078 要求按压可溢出内容框；两者叠加时 Session 角色与 z 带冲突未定义。
- **S4：端侧推理 NPU 同档 + 浮层打开** — 矩阵未覆盖「推理运行中打开 Dialog」时保护窗与 NPU 争用叠加；spec 只写「不降玻璃」，没写 PreVec 让路策略。
- **S5：Article 画廊独立 galleryChromeHaze** — explore 标为「特殊」，但矩阵 §B 未列；Session 收敛是否覆盖此源未定。
- **S6：配置导入在 API 31 打开液态玻璃** — explore 指出 DataStore 注释与 MainActivity 注入未钳制；本 change 是否修此分叉未明。

### 优先级疑问

- **P0 矩阵固化 vs Session 收敛**：plan 把两者绑同一 change；矩阵固化（契约文档+单测）风险低、Session 收敛（改 resolve 路径）风险高。是否应拆成两个 change，先锁矩阵再收敛？`l1-then-l4` 已分 task，但仍在同一 change 内交付。
- **L4 Host 另 task 是否本 change 必做**：`l1-then-l4` 把 Host 推到「另 task」，但 change 名 `glass-pipeline-arch` 暗示含 L4；若 Host 不在本 change，change 名是否误导？
- **版本 bump 到 1.4.7.07 的依据**：STOP_1 已授权 bump；但本 change 若只做 L1+矩阵（架构整洁度），用户侧无可见变化，bump 是否名实不符？须确认 1.4.7.07 是否还含其它用户可见项。

### 用户故事矛盾

- **故事 A（架构稳定性）**：固化矩阵让采样语义可测试、不再靠注释传承 → 偏「文档/契约」交付。
- **故事 B（观感更明显）**：plan 原话「效果更明显」→ 偏「视觉参数/采样修复」交付。
- 冲突：若只做 L1 Session 薄委托（不改参数、不改采样缺口），故事 B 无兑现；若动参数，触 mem-089/ScrimTest 地板。两者须明确本 change 兑现哪一个，或承认本 change 只兑现故事 A、B 另 change。

- **故事 C（更流畅）**：plan 说「减少界面变化时卡顿掉帧」→ 偏「性能」交付。
- 冲突：若 A2 不成立（瓶颈不在 resolve），Session 收敛对流程度收益不明；扩保护窗才是性能手段，但 A3 未验证。故事 C 兑现路径不清晰。

### 待解决清单（可写入 PRD 遗留问题）

- [ ] A1：建立 1.4.7.06 收敛前真机逐场景视觉/帧时基线（顶栏/底栏/Menu/Dialog/Panel/Tag 按压/推理并行）
- [ ] A2：提供 resolve 层是性能瓶颈的证据（Snapshot 重组计数 / Perfetto trace），否则 Session 收敛降级为「架构整洁度」而非「性能」change
- [ ] A3：定义 uiPerformanceProtected 扩窗上限与 PreVec 饥饿退让策略
- [ ] A4：Session 解析点 vs CompositionLocal 树位置语义的等价性验证方案
- [ ] S1：B↔C 运行时切换帧的 Session 句柄迁移定义
- [ ] S2：嵌套浮层（Dialog 内 Dialog / Panel 内 Dialog）OverlayCapture 语义
- [ ] S3：Panel 拖拽 + Tag 按压叠加的角色/z 冲突定义
- [ ] S4：推理 NPU 同档 + 浮层打开的保护窗策略
- [ ] S5：Article 画廊独立源是否纳入 Session
- [ ] S6：API 31 液态玻璃开关钳制是否本 change 修
- [ ] P0：矩阵固化与 Session 收敛是否拆两 change
- [ ] P0：change 名 `glass-pipeline-arch` 与 L4 Host 不在本 change 的名实一致性
- [ ] 版本：1.4.7.07 bump 是否需含用户可见项；若仅架构，是否名实不符
- [ ] 故事：本 change 兑现故事 A/B/C 中的哪个或哪几个

### 记忆回归检查

| mem | 本需求是否可能再犯 | 处置建议 |
|-----|--------------------|----------|
| mem-003 B/C 分派 | Session 收敛若误并 Haze/Backdrop 路径 → 可能再犯 | `must-fix-before-propose`：spec 须保留 B/C 分派铁律 |
| mem-004 chip 边距 | 收敛不涉边距 → 低风险 | `accept-risk` |
| mem-067 底栏 Haze | Session 角色须保留 BottomBar 优先链 → 可能再犯 | `must-fix-before-propose`：矩阵 §C 须锁 |
| mem-076 ANR 禁降视觉 | 扩保护窗若误降 blur → 再犯 | `must-fix-before-propose`：spec 明禁 |
| mem-079 Tag 禁 Popup | L4 Host 收敛若回 Popup → 再犯 | `must-fix-before-propose`：Host 接线禁 Popup |
| mem-086 Tag 按压回归 | Session/Host 收敛触按压路径 → 高风险再犯 | `must-fix-before-propose`：铁律四件套须先绿 |
| mem-087 ANR 视觉降级回归 | 性能手段若偷降 → 再犯 | `must-fix-before-propose` |
| mem-088 顶栏边缘 blur | 矩阵 §C 须锁顶栏上缘 → 可能再犯 | `must-fix-before-propose` |
| mem-089 C 细线禁关 lens | 若为流程度关 lens → 再犯 | `must-fix-before-propose` |
| mem-039 根注入开关 | Session 不得覆盖 `provides` → 低风险 | `accept-risk` |
| mem-092 BlurBackendPolicy | L2 保留，Session 不得旁路 → 可能再犯 | `must-fix-before-propose` |
| mem-093 Backdrop Locals | Session 包装角色须保留分离 → 可能再犯 | `must-fix-before-propose` |
| mem-051 overlay 单管线 | Session 须统一 overlay 采样 → 低风险 | `accept-risk` |
| mem-095 Dialog 自采环 | 矩阵须保留防环 → 可能再犯 | `must-fix-before-propose` |
| mem-056 TDD 同步 | 本 change 改行为须同步单测 → 流程 | `must-fix-before-propose` |
| mem-057 1.4.7.03 教训必读 | 本会话须读 mem-055 | `must-fix-before-propose` |
| mem-083 UPGRADE 全会话摘要 | bump 到 1.4.7.07 须覆盖本 change 全主题 | `must-fix-before-propose` |
| mem-084 按压 z 序遵循规则 | L4 Host 接线须遵循 → 可能再犯 | `must-fix-before-propose` |
