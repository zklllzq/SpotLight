---
type: Explore Notes
title: Explore — v14713-liquid-fusion-edge-light
description: Phase 1 探索结论（req-to-deliver）。路径 analyst；界面视觉美化五项需求的需求分析与历史记忆核对。
tags: [req-to-deliver, explore, phase-1, ui, liquid-glass, hdr]
timestamp: 2026-08-12T01:12:00+08:00
change: v14713-liquid-fusion-edge-light
---

# Phase 1 探索 — v14713 液态融球与边缘光

## 元信息

- `graphify_bootstrap: exists` — `graphify-out/graph.json` 已存在（18.0M），跳过 bootstrap，直接两轮 query。命中链路收敛：光晕/HDR 侧为 `HdrGlowOverlayCoordinator`(community 181) → `HdrGlowGLSurfaceView`(292) → `UnifiedInteractiveChromePressGlow`(34)；菜单/背板侧为 `UnifiedMenu` / `UnifiedMenuOverlayHost` / `UnifiedMenuOverlaySurface`(124/161/46) → `UnifiedOverlayGlassBackground` → `LiquidGlassBackgroundLayer` → `LiquidGlassBackdrop`(51)。
- `investigator: skipped` — 本轮 INIT 选定 `analyst` 路径，结论以需求分析为主；且改动面路径清单已由会话前序三路探索定位并写入 plan，无需再跑定位型 subagent。
- 需求输入：用户 plan `~/.cursor/plans/液态融球与边缘光_3c0498fd.plan.md`（已确认），五项需求 + 三项架构决策（混合融球载体 / 全局窗口级相邻判定 / 自动象限对齐为默认）。
- 版本：`version_bump` 已由用户明确 → 14712/1.4.7.12 → 14713/1.4.7.13。
- 文档：README + UPGRADE 刷新按铁律纳入 Phase 3 tasks。

## 历史记忆核对

对照 `openspec/project-memory.md` §边界与禁区、§架构锚点、§流程偏好（106 条中与本需求相关者）。

### 已核对（本需求必须遵守，且当前方案不触犯）

- **mem-003** 液态玻璃 C=Kyant Backdrop / B=Haze 经 `LiquidGlassDispatch` — 已核对。融球采「混合载体」：C+API33+ 走 Kyant `runtimeShaderEffect`，B 走独立覆盖层近似，不用 Haze 冒充 C。
- **mem-004** chip 按压裁切禁改 padding/margin/contentPadding/行高 — 已核对。融球颈部靠 Kyant `BackdropEffectScope.padding`（绘制区外扩，非布局边距）与上层覆盖层实现，冻结 dp 值一个不动。
- **mem-076** ANR 禁去 Haze / 禁拆 Tag 形变回弹 / 禁按压期 tint-only — 已核对。本需求为「增光效」，性能纪律走空间索引 + active 过滤 + 静止态不挂 shader，不以降视觉顶开销。
- **mem-077** UnifiedDialog 禁默认拉满全宽 — 已核对。本需求不改弹窗宽度体系。
- **mem-078** 弹窗/面板滚动硬裁与按压溢出解耦 — 已核对。融球/边缘光属按压溢出侧，不改滚动裁切。
- **mem-079** 可交互 UnifiedTag 必接 `UnifiedInteractiveChrome`，禁 Popup 双图层 — 已核对。新几何采集正是挂在该内核统一入口，不新增旁路。
- **mem-081** 面板拖把手全程不得降级液态玻璃 — 已核对。融球 shader 在 effect 链末尾追加，不关 lens。
- **mem-070** 按压物理唯一内核 `UnifiedInteractiveChromePhysics` + `UnifiedInteractiveChromeState` — 已核对。融球所需形变量复用 `currentAnimatedPressScale` / `currentAnimatedDeform`，不复活 duplicate 内核。
- **mem-092** 独立 VRI 背板后端唯一策略 `LiquidGlassBlurBackendPolicy` — 已核对。融球载体分派沿用该策略结果（Backdrop vs Haze vs TintOnly），不新造第二套判定。
- **mem-093** Page/TopBar/MenuSample/Overlay/Card Backdrop CompositionLocal 分离禁自采样环 — 已核对。菜单融球桥在 overlay 层绘制，沿用 `entry.chromeBackdrop` 已捕获快照，不新增采样源。
- **mem-099** L1 采样收敛 `GlassSampleSession` + `GlassSampleRole` — 已核对。若融球需要采样必经该 session，不旁路。
- **mem-100** 嵌套 Dialog/Panel 走 `OverlayCaptureStack`，深度>2 降 TintOnly — 已核对。菜单在弹窗内时融球跟随该降级链。
- **mem-101** `uiPerformanceProtected` 仅让 PreVec 错峰，玻璃参数不变，chrome 禁订阅端侧推理状态 — 已核对。新注册表不引入端侧状态订阅。
- **mem-117** 主窗口保持 SDR，HDR 仅局部，MainActivity 禁整窗 colorMode=hdr — 已核对。这是需求 5 的硬边界：光走单例 GL overlay 真 HDR，融球胶体在 Compose 层为 SDR。
- **mem-039** `LocalLiquidGlassEnabled` 根层注入、子树禁覆盖 — 已核对。新 `LocalInteractiveFieldRegistry` 同样只在三处 Window 根注入。
- **mem-073** 预选中须 `isPreviewed` + 统一 haptic，禁自建振动分支 — 已核对。本需求不新增振动。
- **mem-071** morph 滑入态 clip 策略 — 已核对。融球需要父级不裁切，沿用既有 `clip = false` / ClipEscape 机制，不改 morph 阶段 clip 判据。
- **mem-042** 回退只动一笔、禁私自对照 HEAD 还原 — 已核对（流程约束）。

### 不适用（与本需求无交集）

Feed/封面/冷启动类（mem-006、mem-007、mem-013、mem-094）；AI 推理与队列类（mem-017、mem-020、mem-021、mem-023、mem-026、mem-033、mem-034、mem-035）；文案 DCS（mem-058）；底栏业务组合（mem-067、mem-068、mem-069）；旋转状态保持（mem-105、mem-106、mem-109）；跨栏 blur 边界（mem-080）。

### 待确认

- **W1** 全局窗口级相邻判定（用户已选）与 mem-080「禁止用玻璃层画过父子级/侧栏边界」的边界关系：跨容器融球在极端布局下可能出现「颈部跨过分割线或侧栏边界」的观感。需在 Phase 2 critic 明确是否对「跨 pane / 跨侧栏边界」设硬排除，还是允许并由几何阈值自然抑制。
- **W2** §流程偏好 当前为空，无既有偏好可核对；本轮若产生流程类教训需入 candidates。

## 需求分析报告：1.4.7.13 界面视觉美化

### 1. 问题定义

**核心问题**：当前统一交互组件的视觉反馈是「各自为政」的——每个组件独立按压、独立发光、独立形变，光晕还被 shader 硬裁在自身背板内（`fs_hdr_glow.frag` 的 `a *= shapeMask`）。结果是界面在交互时呈现为一组互不相干的独立元素，而非一个连续的、有物理感的整体表面。

**来源**：用户对界面视觉质感的主动升级诉求，参照 iOS 26 的液态玻璃语言。非缺陷驱动，属体验竞争力驱动。

**紧迫性**：中。功能完备性不受影响，但这是产品「高级感」与差异化的核心资产；且当前基建（统一 chrome 内核、单例 HDR overlay、Kyant 背板）刚好都已就位，是做这件事的最低成本窗口——再堆叠更多组件后改造成本会上升。

**需求本质拆解**：五项需求实际是同一件事的五个面——把「单组件视觉」升级为「组件间视觉场」。需求 1（融球）是形体的连续，需求 2（边缘光）是光的连续，需求 3（菜单融球）是状态转换的连续，需求 4（柔和绒毛）是质感的连续，需求 5（HDR）是亮度维度的连续。共同前提是系统必须先知道「组件之间的相对位置与光场状态」，这是当前架构完全缺失的一层。

### 2. 利益相关方

| 相关方 | 诉求 | 痛点 | 本需求影响 |
|---|---|---|---|
| 终端用户（主） | 界面精致、跟手、有物理真实感 | 交互反馈碎片化，缺少高端机型该有的质感 | 直接正向；但若性能劣化则强负向 |
| 终端用户（低端/旧机） | 流畅不卡 | 视觉升级常伴随掉帧 | 需 API/能力分级保底，不能一刀切 |
| 用户本人（产品与开发） | 系统性统一接入，非逐组件打补丁 | 历史上多次出现「某组件单独实现」导致的分叉 | 必须落成统一注册表 + 统一入口，禁止 Screen 层各写一份 |
| 后续维护者 | 改动可预测、有回归守卫 | 视觉铁律多（边距/ANR/HDR/玻璃），易误触 | 需新增死断言单测把新铁律锁住 |

### 3. 约束

**业务约束**：仅视觉美化，不得改变任何交互语义（点击目标、命中区、菜单落点语义）；不得为视觉牺牲可读性与命中精度。

**平台与技术约束（硬）**：主窗口必须 SDR（mem-117）；每 Window 单一 HDR 绘制面，禁新增 SurfaceView；HDR 光晕仅 API 34+；Kyant AGSL 仅 API 33+，而 minSdk 为 31；液态玻璃关（方案 B/Haze）时无 shader 能力。

**规范约束（铁律）**：不得改横滑筛选/标签区冻结边距值；不得以关 Haze、降 blur、按压 tint-only、拆形变回弹的方式换性能；不得默认拉满弹窗宽度。

**资源与流程约束**：单人开发；全项目 TDD（RED→GREEN→BUILD）；仅 installDebug + 人工 QA，禁 androidTest；分支独立开发（`feature/v14713-liquid-fusion-edge-light`）。

**范围约束（本轮判定）**：五项需求彼此强依赖同一层地基，不宜拆成多个 change 分批交付——地基被分批会导致中间态出现两套几何来源。故按 1 需求 = 1 change 处理，内部分阶段。

### 4. 风险

| 风险 | 可能性 | 影响 | 应对思路 |
|---|---|---|---|
| 全局窗口级相邻判定引入每帧多对多计算，触发掉帧/ANR | 中 | 高（直接踩 mem-076，且 ANR 铁律禁止靠降视觉回退） | 空间网格分桶 + 仅 active 节点参与 + 邻居数硬上限 + 静止态完全不挂 shader；性能不达标时向架构方向修，不砍效果 |
| 跨容器融球产生观感怪异（颈部跨越分割线、跨侧栏、跨顶栏与内容区） | 中高 | 中 | Phase 2 明确是否对跨 pane/侧栏边界设硬排除（待确认项 W1）；几何阈值 + 同层级判定兜底 |
| 能力分级导致「同一设备两种观感」（C+API33 有真融球，B/低 API 只有近似） | 高 | 中 | 近似路径的融合曲线与阈值与 shader 路径共用同一纯函数，保证形态一致、仅质感差异；单测锁两路径同参 |
| 菜单动画由 tween 改 spring 后，现有页面菜单手感回归 | 中 | 中 | spring 参数对齐既有 chrome press/release 体系；保留 scale 与阴影联动；逐页面人工 QA |
| 自动象限对齐改为默认后，现有菜单落点位移 | 高 | 中 | `popupAlignment` 保持可显式覆盖；逐 call site 走查并出改动清单交用户确认，不整体替换 |
| 光晕柔和化被误做成「变淡/变小」，实质降视觉 | 中 | 高（踩 ANR 铁律与用户明确怒斥项） | 只允许加层与加扰动；单测锁 peak(4.0)/alpha 峰值/feather 系数(1.72)/pressedScale(1.058/1.138) 为下限 |
| 融球胶体只能 SDR 而光是 HDR，接缝处出现亮度断层 | 中 | 中 | 融球区高光作为独立 glow point 注册进 GL overlay，让 HDR 光跨过接缝；Phase 6 真机双档位实拍比对 |
| 新几何采集从 HDR 分支提为无条件执行，可能拖慢非 HDR 设备 | 中 | 中 | 采集本身仅在按压/形变/光晕活跃时更新；静止态只维护 bucket 不做查询 |

### 5. 建议方向

**方向 A：一次性系统性落地（全部五项，单 change 分六阶段）**
先建统一交互场注册表这一层地基，再按「边缘光 → 融球 → 柔和化 → 菜单融球」顺序叠加，每阶段独立可验。
优：地基只建一次，五项需求共享，杜绝几何来源分叉；一次交付即达成用户要的「系统性统一设计交互组件」。
劣：单 change 体量大，Phase 5 TDD 周期长；中途若性能不达标，回退面较宽。

**方向 B：先地基 + 边缘光试点，融球与菜单另立 change**
本轮只做注册表 + 需求 2 + 需求 4，验证性能与观感后再开第二个 change 做需求 1、3。
优：风险前置暴露，单 change 可控；性能问题在小范围内先暴露。
劣：用户本轮明确要五项齐上且要求「统一接入」，分批交付会出现「光相融但形不相融」的半成品观感；且违背用户已确认的 plan。

**方向 C：视觉优先、能力分级最小化（只服务 C+API33+ 高端路径）**
低 API 与方案 B 完全不启用融球与边缘光。
优：实现最简，性能风险最低。
劣：minSdk 31 与关闭液态玻璃的用户完全看不到本次升级，「系统性统一」名不副实；与用户已选的「混合载体」决策不符。

**倾向**：方向 A。理由是用户已在 plan 阶段确认五项齐上与三项架构决策，且地基分批会制造中间态分叉；风险主要落在性能与观感，两者都可用阶段内验收点前置控制，不必以牺牲范围来换。最终取舍留给 STOP_1 决策。

### 6. 待确认问题

- **Q1**（对应 W1）跨容器融球是否对「跨 pane 分割线 / 跨侧栏边界 / 跨顶栏与内容区」设硬排除？
- **Q2** 需求 4「绒毛感」的验收标准如何定？纯主观真机比对，还是需要 Phase 3 视觉审阅 mockup 作为定稿依据？
- **Q3** 方案 B(Haze) 与 API 31-32 的近似融球，视觉差异到什么程度算可接受？是否需要在这些路径上直接不做而非做近似（与用户已选的混合载体存在细化空间）？
- **Q4** 需求 3 的自动象限对齐，逐 call site 改动清单是在 Phase 3 tasks 内产出并逐条确认，还是 Phase 5 实现时再确认？
