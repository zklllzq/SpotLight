---
surface: android-native
req-deliver-change: v14713-liquid-fusion-edge-light
version-bump-authorized: true
visual-preview-enabled: false
---

# 设计 — 液态融球与邻域边缘光

## Context

统一交互体系当前的按压表现是**单体**的。`UnifiedInteractiveChrome` 已经具备完整的按压缩放、液态形变、位移跟手、光晕与 spring 回弹，但每个节点只知道自己：`UnifiedInteractiveChromeState` 里没有任何邻居信息，`fs_hdr_glow.frag` 用 `roundedRectSDF` 把光晕严格裁在自身轮廓内（注释明确写着消除边缘光环），`HdrGlowOverlayCoordinator` 虽然收集了多个 glow point 但它们之间互不影响。

已核过的定量现状（决定了本设计的可行性边界）：

| 量 | 现值 | 来源 |
|---|---|---|
| `UnifiedTagSize.Large` | radius 24dp / paddingH 16dp / paddingV 8dp，实际高约 **36dp** | `UnifiedTag.kt` |
| chip 间距 | **8dp**（`TopBarFilterChipSpacing`，边距铁律冻结） | `unified-components.mdc` |
| Capsule 位移上限 | `shortEdge × 0.26` ≈ **9.36dp** | `UnifiedInteractiveChromePhysics.kt` L174 |
| 按压缩放 | **1.058 → 1.138** | `UnifiedInteractiveChromePressedScaleMin/Max` |
| 形变饱和行程 | `1.75 × shortEdge` ≈ **63dp**，与屏幕向 0.34 取 min，单段 tanh | 同上 L109 / L142（mem-074） |

由此得到一个必须正面处理的结论：**一个 80dp 宽的 Large Tag，轻按（scale 1.058）左右各外扩约 2.3dp，8dp 间隙还剩 5.7dp；满力按压（1.138）仍剩约 2.5dp，连相切都达不到。** 只有叠加位移才可能侵入邻居，而位移要接近 9.36dp 满值需要拖出约 63dp。也就是说，如果只按"相交才融"实现，绝大多数真实交互（轻点、短拖）看不到任何融球。这是本设计的第一号问题。

其余约束来自项目记忆：边距冻结不可动（mem-004）、不得以关 Haze / tint-only / 拆形变换性能（mem-076 / mem-087）、玻璃采样矩阵与 DirtyGate 边界刚定不可推翻（mem-118 / mem-099 / mem-100）、主窗口维持 SDR 且不新增 HDR 绘制面（mem-117）、UnifiedMenu 全站单一管线（mem-049）、Tag 按压裁切是上百轮回归区（mem-086）。

## Goals / Non-Goals

**Goals:**

- 让"邻域"成为统一交互体系的一等概念：一处地基，四类视觉效果（融球、边缘光、菜单桥、柔化光晕）共用。
- 在**不改任何边距冻结值**的前提下，让轻点与中等拖拽都能看到融球形态。
- 邻域边缘光与"自身不外扩光环"的既有意图共存，而不是把后者推翻。
- 全部新增光效沿用既有单例 HDR overlay，HDR 开关关闭时有等价 SDR 路径，亮度不出现分层断裂。
- 性能靠架构预算控制（需求门 + 活跃节点 + 邻居上限 + 帧级合并），不靠降画质或降动效。

**Non-Goals:**

- 结构边界两侧的组件不融（用户 STOP_1 `exclude-structural-boundary`），判据见 D6。
- 不做视觉 mockup 审阅（STOP_1 `visual-preview-off`），验收走真机主观比对 + 单测锁下限。
- 不改形变饱和行程曲线（`ContentDeformReachOfShortEdge` 与单段 tanh 保持原样，守 mem-074），代价见 R1。
- 不引入新的外部依赖；Kyant backdrop 2.0.0 的 `runtimeShaderEffect` 是现有 API。
- 不做跨 Window 融球（不同 Activity / 不同 VRI 之间）。

## Decisions

以下 D1–D13 与 Phase 2 critic 报告的 L1–L13 一一对应，用户在 STOP_2 将全部 13 项标记为 `must-fix-before-propose`，故逐条在此关闭。

### D1 · 融球触发窗口：场吸引为主，位移上限上调为辅

**决策**（用户 Phase 3 选 `both`）：双手段并行，但分工明确。

1. **场吸引（主手段）**：融球不以"几何相交"为触发条件，而以**间距**为连续变量。当两个合格节点的最近间距 `d ≤ FusionReachDp`（取 **20dp**，覆盖 8dp chip 间距与轻按后剩余的 5.7dp，也覆盖 16dp 常见边距下的临近情形）时，两侧即开始互相拉出尖角与颈部雏形，融合强度 `t = smoothstep(FusionReachDp, 0, d)` 单调上升，`d = 0`（相切）时 `t` 达到中段，负间距（相交）时进入完全融合。这样轻点就能看到形态变化，符合 iOS 26 的"液体互相感知"观感。
2. **位移上限上调（辅手段 · 本轮授权）**：`maxTranslationOfShortEdge` 由 **0.26 → 0.34**（36dp 短边下 9.36dp → 12.24dp），使真拖拽时颈部更饱满、能真正侵入邻居。**只改上限系数，不改饱和行程与 tanh 曲线**（mem-074），因此"轻点可见"完全由场吸引负责，位移上调只影响大幅拖拽时的饱满度。

**为什么不只做相交才融**：上文定量已证明这会让多数交互不可见，等于交付一个用户几乎看不到的功能。**为什么不改饱和行程**：mem-074 明确禁止两段曲线拼接、要求跟手单段 tanh；缩短行程会改变全站既有跟手手感，超出本 change 授权范围。

**同步项**：`UnifiedInteractiveChromePhysics` 常量变更须同 task 更新 `LiquidGlassDeformTest`（mem-075 / mem-056）。

### D2 · 边缘光 ≠ 自身光环：受光带画在邻居身上

**决策**：明确区分两个概念，既有意图不变。

| | 自身外扩光环（**继续禁止**） | 邻域受光带（**本 change 新增**） |
|---|---|---|
| 绘制位置 | 自身轮廓**外侧** | **邻居**轮廓**内侧**窄带 |
| 几何 | 以自身 SDF 向外发散 | 以邻居 SDF 向内收，带宽 ≈ 邻居短边 × 0.25 |
| 强度 | — | ∝ `(1 - d / EdgeLightReachDp) × max(0, cos θ)`，θ 为邻居法向与两心连线夹角 |
| 归属层 | — | 邻居自身的绘制层（不越界） |

shader 侧由 `mask = selfShapeMask` 改为 `mask = max(selfShapeMask, neighborInnerBandMask)`，`fs_hdr_glow.frag` 中裁掉自身外部的逻辑**原样保留**。因此这不是把"消除光环"推翻，而是新增一个不同几何、不同归属的受光项。只有朝向发光源的那一侧被照亮，与需求原文"照亮对应侧边缘"一致。

### D3 · 交互场注册表：全窗口单表 + 需求门

**决策**（用户 Phase 3 选 `keep-global-with-budget`）：全窗口一张表，但用四道预算把开销压到"仅在有人正在交互时才产生"。

关键设计是**需求门（demand gate）**。注册表需要两类数据：活跃节点的每帧变换矩形，以及**静止邻居**的布局矩形（否则查不到邻居）。后者若无条件上报，列表滚动时每个可见 item 每帧都会写入 —— 这正是 critic 指出的主风险。解法：

- 注册表暴露 `hasActiveInteraction: State<Boolean>`（活跃节点数 > 0）。
- 静止节点在 `onGloballyPositioned` 回调内**先判门再写**：无人交互时直接 return，开销退化为一次布尔读取。滚动而不按压 → **零写入**。
- 活跃节点（按压 / 形变 / 拖拽 / 菜单展开中）每帧写入，但写入经 `InteractiveChromeDeformMinFrameIntervalMs`（≤16ms，一帧）合并，与既有形变写入节流同源。
- 邻居查询走 uniform grid 分桶（桶边 = `FusionReachDp` 量级），每节点邻居上限 **K = 3**。
- 上述四项（需求门、活跃集合、K=3、帧级合并）由 `InteractiveFieldRegistryTest` 死断言锁定。

**为什么不退回同容器**：跨容器场景确实少，但"同容器"本身需要容器身份传递，接线量与全局表相当，却把能力永久钉死；而需求门已把全局表的稳态开销降到接近零。

### D4 · 菜单融球桥：与菜单同层、复用 MenuSample 背板

**决策**：桥画在 `UnifiedMenuOverlayEntry` 所在的 Activity 级 overlay 层内，z 序位于菜单卡片**之下**、页面内容之上；不新建独立窗口或独立 overlay。

背板采样复用菜单已有的 `MenuSample` 角色（mem-099），桥与菜单卡片取同一 backdrop 源，不新起采样环（mem-093）。弹窗内菜单的嵌套情形沿用 `OverlayCaptureStack` 压栈规则，深度 > 2 时按既有约定降级 TintOnly（mem-100）—— 此处降级是既有架构行为，不是为本 change 新增的降质开关。

### D5 · HDR / SDR 接缝：亮度只在一层产生

**决策**：把"发亮"与"折射"彻底分工，从根上消除两层亮度断裂的可能。

- **所有亮度**（光晕、边缘受光带、融球颈部高光）一律注册为 glow point / uniform，只由单例 `HdrGlowGLSurfaceView` overlay 产生。融球颈部的高光因此天然获得与组件光晕同一条 tone 曲线。
- **所有折射与胶体**（颈部的背板扭曲、玻璃质感）由组件所在层的 backdrop effect 产生，本身不发光。

由于没有任何一个视觉量被两层分别产生，就不存在"HDR 峰值 vs SDR 峰值"的接缝。HDR 开关关闭时，overlay 走既有三态门控的 SDR 路径（mem-117 保持主窗口 SDR、不新增第二个 HDR 绘制面），两条路径的几何完全一致，仅峰值上限不同。**禁止**用降低 lens / 关 blur 的方式抹平接缝（mem-089）。

### D6 · 结构边界：四条可执行判据

**决策**：`isFusionEligible(a, b, dividers): Boolean` 纯函数，任一条成立即排除，配单测。

1. **容器域不同**：两节点 `containerScopeId` 不同（Window 根注入时分配，`UnifiedPanel` / `Dialog` / overlay 各自成域）。
2. **采样角色域不同**：两节点分属不同 `GlassSampleRole` 采样域（如 `TopBarList` vs `Page`）。
3. **中间存在结构分隔**：两节点连线穿过已登记的 `structuralDividerRects`（顶栏底缘、底栏上缘、侧栏边界）。这同时落实 mem-080「禁止用玻璃层跨父子级分割线偷修」的精神。
4. **z-band 不同**：按 `ui-component-layering` 的 interactive chrome z-band 契约，不同 band 不融。

三类分隔矩形由既有 chrome 组件在布局时登记，不需要各 Screen 手写特判。

### D7 · 菜单四象限对齐：全站唯一决策函数，不 override mem-049

**决策**（用户 Phase 3 选 `single-pipeline-no-override`）：新增

```
resolveMenuCornerAlignment(anchorRect, menuSize, windowSize, insets) -> MenuCornerAlignment
```

作为**全站唯一**的对齐来源，按菜单实际落点所在象限返回左上 / 右上 / 左下 / 右下，并同步推导 `TransformOrigin` 供融球桥与缩放共享。`UnifiedMenu` 的 `popupAlignment` 入参从公开 API 移除，call site 不再传值 —— 因此**不存在**按 Screen 分叉，mem-049 不被 override，反而被进一步收紧。

**接线代价**：需走查全部现有 `UnifiedMenu` call site 移除传参，改动清单在 tasks 中逐项列出并在实现时核对；若某处现有行为与自动象限结果不一致，按"自动结果为准"统一，不加例外分支。

### D8 · 融球颈部采样：沿用现有角色矩阵，不动 DirtyGate 结论

**决策**：颈部区域不新增 `GlassSampleRole` 枚举值，采样角色取融合双方中**更外层**的那个角色。颈部在语义上属于按钮 / 标签 / chip 级别的构件，按 mem-118 的结论「壳层之上的按钮/标签/chip/菜单算嵌套、不挂 DirtyGate」，因此颈部**不挂 Gate**，DirtyGate 仍严格限定在壳层（顶栏条 / 底栏 / Rail / 页级边渐隐主体）。v14710 刚确立的降耗结论不受本 change 影响。

### D9 · 融球 z-order：颈部寄生在按压层，不新建独立层

**决策**：颈部由**被按压的那个节点**在自己的绘制层内画出（该层已按 mem-084 / z-band 契约高于当前显示区内相邻组件），向邻居方向越界绘制；邻居侧的受光带由**邻居自身**在自己层内画（D2 已定其几何在邻居轮廓内侧，不越界）。

这样既不需要一个"介于两者之间"的新层级（那才会与 mem-084 冲突），也保证按压态始终在上。多指双向融合时由 `id` 较小者负责画颈部，避免双绘叠色（见 D12-1）。

### D10 · "更柔和"锁定为：羽化更丰富，强度不降

**决策**：柔和化 = 在既有包络之上**叠加**更宽的次级 halo 层 + 极角方向 fbm 扰动（使边缘非正圆）+ 沿运动方向的拉伸拖尾（绒毛感）。**不下调**任何既有 `peak` / `alpha` / `feather` / `scale` 下限，净效果是层次更多、边缘更软、整体视觉更强而非更弱。

反向解读（"更柔和"= 更淡更弱）直接撞 mem-076 / mem-087（禁以削弱视觉换取任何目标），故不在候选之内。单测 `InteractiveChromeGlowSoftnessRegressionTest` 锁死各下限不被下调。

### D11 · Tag 越界绘制：进入 mem-086 高危区的防线

**决策**：Tag 参与融球必然产生越界绘制，而 Tag 按压裁切 / 横滑被改坏是上百轮回归区。防线三层：

1. **手段白名单**：只允许 `clip = false` / elevate / 上层遮罩渐隐（与 `chip-press-architecture` 一致）；**禁止**改任何 padding / margin / contentPadding / 行高（mem-004）。
2. **源码锁死断言**：新增 `UnifiedTagFusionClipRegressionTest`，断言边距冻结常量原值、`clip = false` 存在、`pressedScaleMin/Max` 未被改到 ≈1、Tag 未回退 Popup 双体系（mem-079）。源码定位须含 `../app/src/...` 回退路径（mem-103）。
3. **既有 suite 同步**：触及 z-band / Glass session 矩阵时同步更新 mem-104 列出的既有回归 suite。

### D12 · 八项缺失场景的处置

| 场景 | 处置 |
|---|---|
| 1 · 多指双向融合 | 注册表支持多活跃节点；两者互为邻居时颈部只画一次，由 `id` 较小者负责 |
| 2 · 旋转 / 多窗口致 bounds 失效 | 窗口尺寸或 configuration 变化时全量 invalidate 注册表；**禁止**沿用旧坐标或旧画面顶闪（mem-105 / mem-112） |
| 3 · 禁用态组件 | `disabled` 节点不登记、不参与场，也不接受受光 |
| 4 · 无障碍关闭动画 | `ANIMATOR_DURATION_SCALE == 0` 时融球与边缘光取**静态终态**（保留视觉、去掉过渡动画）。这是系统级无障碍要求下的合法处置，不是为性能降视觉 |
| 5 · 浅色主题可见性 | 受光带在浅色主题下改用提高对比的 tint 而非单纯提亮，避免在亮底上不可见 |
| 6 · RTL | 全部几何基于窗口坐标计算，与 `layoutDirection` 无关，天然支持 |
| 7 · 无邻居退化 | 查询无命中时融球与边缘光完全不绘制，不产生额外 draw / uniform 写入 |
| 8 · 快速连击 | spring 状态按节点 id 复用，不因重复触发而重建，避免跳变 |

### D13 · 切分与阶段顺序

**决策**（用户 Phase 3 选 `reorder-glow-first`）：

1. 交互场地基（注册表 + 几何抽取 + 三处 Window 注入）
2. **光晕柔和化前移**（无依赖、受益面最大、可独立验收）
3. 邻域边缘光（依赖 1）
4. 液态融球（依赖 1 + 3 的 shader 改造）
5. 菜单四象限对齐（拆分自需求 3）—— **CEO 第 3 节修正**（用户选 `swap-align-first`）：原排在融球桥之后，但桥须消费本段推导的 `TransformOrigin`（见 D7），依赖方向要求对齐先行
6. 菜单融球桥（拆分自需求 3，消费 5 的 `TransformOrigin`；可在 5 之后单独回滚，反向不可）
7. 测试与验证
8. 版本号 + 文档

需求 5（HDR）不设独立阶段，作为 2–6 每一项的内建属性交付。

### D14 · 视觉量化参数：一律用相对比例，不写死 dp

**决策**（用户 Phase 4 选 `relative-ratios`）：所有新增视觉量以**参与组件短边或光晕半径的比例**表达，不用绝对 dp。

**理由**：参与融球的组件短边跨度大（Tag 36dp、胶囊按钮 40dp、圆形按钮 48dp、表单字段更高）。写死 dp 会在小组件上过粗、大组件上过细；比例天然自适应，且不触碰任何既有绝对常量，天然满足 `anr-no-degrade-visual-motion.mdc` 的"不下调既有下限"。

| 参数 | 取值 | 依据 |
|---|---|---|
| `FusionNeckMinWidthOfShortEdge` | **0.18**（刚相切，t≈0.5 时的颈宽） | 更细会呈"断丝"，更粗则相切瞬间即糊成一块 |
| `FusionNeckMaxWidthOfShortEdge` | **0.45**（完全融合） | 超过短边一半将无法辨认为两个组件 |
| `EdgeLightPeakAlphaOfSourceGlow` | **0.35 – 0.50**（相对**自身光晕峰值**的倍率） | 受光必须显著弱于光源本体，否则会被看成邻居自己在发光；用相对值可随 HDR/SDR 峰值自动缩放 |
| `GlowPolarPerturbationAmplitude` | **±0.06 – ±0.10**（相对光晕半径） | >0.10 边缘出现"破口"，<0.06 肉眼无法察觉非圆 |
| `GlowSecondaryHaloRadiusMultiplier` | **1.8×** 主层半径 | 提供外圈更柔的层次 |
| `GlowSecondaryHaloAlphaMultiplier` | **0.25×** 主层 alpha | 只加层次不抬整体峰值，避免变相提亮 |
| `GlowMotionTrailMaxLengthOfRadius` | **1.6×**（随瞬时速度线性趋近该上限） | 无上限时快速划动会拉成彗尾，失去"绒毛"语义 |

**验收方式**：单测锁**区间**（下限不得被下调、上限不得被突破），真机观察后允许在区间内微调而不需改测试。

### D15 · 四态 × 两效果矩阵

**决策**（用户 Phase 4 选 `edge-light-only` + `follow-spring`）：

| 交互态 | 融球 | 邻域边缘光 | 说明 |
|---|---|---|---|
| 按压（press） | 参与 | 参与 | 核心场景 |
| 长按（long press） | 参与 | 参与（峰值） | 位移已饱和，融球形态最明显 |
| 拖拽（drag） | 参与，颈部跟随拖拽方向 | 参与 | — |
| **预选中（`isPreviewed`，mem-073）** | **不参与** | **参与** | 预选中语义是"扫过"而非"停留"：底栏 TAB / Rail 快速划动时每态仅持续百余毫秒，融球形态需停留才可辨识，快速扫过会退化为一串闪烁颈部；边缘光是连续强度场，快速扫过反而形成沿底栏流动的流光 |
| 禁用（disabled） | 不参与 | 不参与（既不发光也不受光） | 见 spec `interactive-fusion-field` |
| **松手回弹期** | **跟随 spring 自然收回** | 随光晕一同衰减 | 颈宽继续由实时间距驱动，随 `animateInteractiveChromeDeform` 回弹变细至自然断开；spring 自带过冲与振荡，视觉上已接近液体断裂 |

**回弹期的已授权备选**（用户 Phase 4 明确）：先落地"跟随 spring 收回"；**真机装机验证后若观感不佳，授权改为"断裂回缩"方案**——颈宽细至临界宽度时触发断裂，两端各自回缩并轻微反弹。改为该方案时须补断裂时刻与回缩幅度的状态机，并同步更新 spec 与单测。

### D16 · 多邻居同时命中：只与"被位移推近"的最近邻居融球

**决策**（用户 Phase 4 选 `nearest-approaching-only`）：K=3 命中集合中，只对**因本次位移而间距减小**的邻居子集取最近的**一个**生成颈部；其余命中邻居**仅**接收边缘光。

**理由（物理正确性优先于性能）**：按压位移是单方向的，只有位移方向上的邻居真被推近，其余邻居间距不变甚至变远——让未被推近的邻居也长出颈部，会呈现"两个没靠近的组件突然融了"的违和感。

**附带解决的稳定性问题**：横滑行中 chip 左右邻居常近似等距，若纯按距离排序，位移朝下时会在两个等距邻居间反复跳选，导致颈部闪烁。按"被推近程度"排序天然只选中位移方向那一侧，无跳选。

**排序键**：`approachDelta = 位移前间距 − 位移后间距`，仅取 `approachDelta > 0` 的邻居，按 `approachDelta` 降序取首个；全为 ≤0 时不生成颈部（仅边缘光）。

## 设计评审结论（Phase 4 · 2B-a）

**范围**（用户选 `focus-three-gaps`）：聚焦视觉量化参数、四态矩阵、多邻居形态三项；未跑信息架构 / 用户旅程 / AI 味风险三维——本 change 无新页面、无新布局、非营销页，这三维对纯动效增强的判别力低。

**评分**：设计完整度 **6/10 → 9/10**。剩余 1 分缺口为浅色主题受光带的具体 theme token 与对比度量化，留待实现期真机取值（见 Open Questions）。

**NOT in scope（明确不做）**：

- 修既有 8 个 lint error（历史基线，另开 change）
- 断裂回缩状态机（已授权为真机验证后的备选，非首版）
- 信息架构 / 用户旅程 / AI 味三维评审（对本 change 判别力低）
- 视觉 mockup 定稿（用户两次确认关闭）

**What already exists（本 change 复用而非重造）**：`UnifiedInteractiveChrome` 同源内联 chrome、`UnifiedInteractiveChromePhysics` spring 与形变体系、`GlassSampleSession` / `GlassSampleRole` 角色矩阵、`HdrGlowOverlayCoordinator` 单例 overlay、`UnifiedMenu` 弹出管线、`.cursor/rules/unified-components.mdc` 等规则文件（实际充当 DESIGN.md 的角色）。

## 工程评审结论（Phase 4 · 3 eng-review）

五项发现全部由用户在 Phase 4 逐条决策，均已并入 tasks 与 specs。

### D17 · 几何计算下沉到 layout 阶段（发现 1，P1）

**问题**（confidence 9/10）：`UnifiedInteractiveChrome.kt:1148` 的 `if (glowCoordinator != null && shouldHdrGlow && …)` 块内包含 `shape.createOutline`、四次 `localToWindow`（L1244–1247）与直写 `SnapshotStateMap` 的 `glowCoordinator.register`（L1277），且**全部在 composable 函数体内**执行——每次重组跑一遍。若按 tasks 2.6 字面把门去掉，滚动含数十个 chip 的列表时每个 chip 每次重组都要付一次 createOutline + 四次矩阵变换，把原本仅按压瞬间的开销变成全组件常态开销。同时与 D3 需求门自相矛盾：几何先算完再判断是否写入，门省下的只是一次 map 赋值。

**决策**（用户选 `sink-to-layout`）：几何**只在 `onGloballyPositioned` 回调内**计算（该回调本身处于 layout 阶段，不参与重组）；composition 内 SHALL NOT 出现任何矩阵变换；需求门在回调入口即 return，连 `localToWindow` 都不调用。

**CEO 第 4 节修正**（用户选 `hold-coords-ref`）：本条与 D20 原文冲突（门在入口 return ⇒ 拿不到矩形 ⇒ 无法"始终记录坐标"）。解法为**引用而非数值**：回调内唯一无条件动作是把 `LayoutCoordinates` **引用**写入注册表的普通字段（一次赋值，无矩阵运算、无 Snapshot 失效）；`boundsInWindow()` / `localToWindow` / `createOutline` 全部延到门开后的查询时刻执行。故 D17 的"不调 `localToWindow`"与 D20 的"坐标不过期"同时成立。

### D18 · fragment pass 预算：颈部并入光点 + quad 缩到影响范围（发现 2，P2）

**问题**（confidence 9/10）：`HdrGlowGLRenderer.kt:173–186` 对每个 glow point 逐点设 uniform 后调用 `drawQuad(transform, width, height)` —— **每个光点一次全屏 quad**；`fs_hdr_glow.frag` 为单点结构（`uCenter` / `uRadius` 为单值而非数组）。本 change 从两侧同时加压：颈部高光原计划新增独立光点（多一个全屏 pass），而 fragment shader 又新增三组邻居 SDF + 极角 fbm + 次级 halo + 拖尾（单 pass 成本上升）。双指按压带颈部即 3 个全屏 pass 跑加重 shader。

**决策**（用户选 `merge-and-local-quad`）：

1. 颈部高光 SHALL NOT 注册为独立 glow point，而作为**被按压节点光点的附加 uniform** 一并计算（颈部本就落在该光点 quad 覆盖范围内）；不违反 D5「亮度只来自 overlay」，仅不新增 pass。
2. `drawQuad` SHALL 由全屏改为覆盖该光点**影响范围**的局部矩形（或加 scissor）。影响范围计算 SHALL 抽为纯函数以便单测（见 D21）。

### D19 · GlowPointParams 拆可空子对象（发现 3，P2）

**问题**（confidence 8/10）：`GlowPointParams` 现有 12 字段且每帧新建实例（`UnifiedInteractiveChrome.kt:1263–1275`）。若把 3 组邻居矩形、运动向量、颈部高光平铺进去，字段将涨至二十余个，按住移动时每帧构造一个二十余字段对象；而绝大多数按压组件周围 20dp 内并无合格邻居，这些字段多数为空。

**决策**（用户选 `nullable-subobject`）：邻居 / 运动 / 颈部三组信息 SHALL 收纳进可空 `GlowNeighborhood?`；无邻居时为 `null`（复用同一空引用，零额外分配），常见路径分配量与改造前一致。**排除**对象池方案：`glowPoints` 为 `SnapshotStateMap`，可变对象改字段不触发 Snapshot 失效，overlay 会读到旧值不重绘。

### D20 · 需求门只门控查询与 Snapshot 写入，坐标始终记录（发现 5，P1）

**问题**（confidence 8/10）：D3 只规定「无活跃交互时零写入」，未规定门**打开瞬间**邻居坐标来源。推演：用户滚动 chip 列表（门关，静止节点不上报）→ 滚完按下某 chip（门开）→ 此刻邻居坐标仍是上次门开时的旧值（滚动前位置）；而 Compose 无法主动触发他人 layout 回调，只能等下次布局，且下次布局不保证发生（无布局变化即不重新 measure）。结果：滚动后首次按压会用过期坐标命中邻居，颈部画错位置或漏命中。

**决策**（用户选 `always-record-gate-query`，CEO 第 4 节细化为 `hold-coords-ref`）：需求门门控的对象 SHALL 为**邻居查询与 Snapshot 写入**，而 SHALL NOT 包含「节点登记」本身。静止节点每次布局 SHALL 将 `LayoutCoordinates` **引用**写入注册表的**非 Snapshot 普通字段**（一次赋值，不触发重组、不做矩阵运算）；窗口矩形 SHALL 在**查询时刻**由该引用现算（`boundsInWindow()`），查询前 SHALL 检查 `isAttached`，detached 节点跳过并从活跃集合剔除。

**为何不在布局时算好数值**：滚动含数十个 chip 的列表时每帧每节点都会触发布局回调，而绝大多数帧无人按压，算出的矩形无人读取。存引用把这部分开销降为零，且查询拿到的是**当刻真值**而非"最近一次记录值"——"坐标新鲜度"从需要维护的约束变成不存在的问题。

### D21 · 七项测试缺口全补（发现 4）

**覆盖图**：新增 17 条代码路径中 10 条已有测试（59%），7 项缺口。**决策**（用户选 `fill-all-seven`）全部补齐：

| 缺口 | 补法 |
|---|---|
| quad 影响范围计算（**高风险**，GL 代码不可直测） | 抽为纯函数（输入中心 / 半径 / 羽化倍率 / 拖尾长度，输出应覆盖矩形），单测断言包住全部可见像素并留余量；GL 侧只消费该矩形 |
| `approachDelta` 邻居排序（D16） | 纯函数单测：位移方向侧被选中、等距不跳选、全非推近时返回空 |
| 回弹期颈宽单调收细（D15） | 纯函数单测：给定递增间距序列，颈宽单调递减至 0 |
| 方案 B / C 共用同一 smooth-min 曲线 | 断言两路径调用同一函数，形态趋同 |
| `GlowNeighborhood` 无邻居零分配（D19） | 断言无邻居时为同一 `null` 引用，未构造新对象 |
| 注册表 configuration 变化全量 invalidate | 单测：模拟窗口尺寸变化后旧矩形不可再被查询命中 |
| 菜单融球桥 | 无自动化，仍靠真机 QA（已在 tasks 6.5） |

## 代码健康基线（Phase 4 · 0B）

分支 `main`，2026-08-12 实测，工具为项目自有（只读，未修任何问题）：

| 维度 | 命令 | 分数 | 状态 | 耗时 | 明细 |
|---|---|---|---|---|---|
| 类型检查 | `:app:compileReleaseKotlin` | 10/10 | CLEAN | 14s | exit 0 |
| Lint | `:app:lintRelease` | 0/10 | CRITICAL | 119s | exit 1；**8 errors / 76 warnings / 5 hints**，未设 lint baseline |
| 测试 | `:app:testReleaseUnitTest` | 10/10 | CLEAN | 14s | 433 suites / **2120 tests 全过**，0 失败 0 跳过 |
| 死代码 | 无对应工具 | — | SKIPPED | — | 权重重分配 |
| Shell lint | shellcheck 未安装（有 27 个 `scripts/*.sh`） | — | SKIPPED | — | 权重重分配 |
| GBrain | `gbrain doctor --json` | 7/10 | WARNING | <1s | status=warnings（health_score 80，pgvector 检查未通过）；queue/push 未启用 |

**综合 7.3 / 10**（权重重分配后：类型检查 28.21%、Lint 23.08%、测试 35.90%、GBrain 12.82%）。首次记录，无历史趋势可比。

### 与本 change 直接相关的既有 lint error

8 个 error 中有 6 个落在本 change 要动的代码区域，属**既有**问题（本 change 尚未写代码），但会影响实现时的判断：

| 文件 | 问题 | 与本 change 的关系 |
|---|---|---|
| `ArticleScreen.kt:596`、`HdrImageDetector.kt:33`、`HdrVerificationGallery.kt:163`、`HdrVerificationScreen.kt:113` | 4 处 `NewApi`：`Bitmap#hasGainmap` 需 API 34 / `ColorSpace#getDataSpace` 需 API 33，而 `minSdk` 为 31 | 本 change 要改 HDR overlay 与 shader，**新增代码必须做版本门控**，不得沿用这种未门控写法 |
| `UltraHdrGLSurfaceView.kt:145,162` | 2 处 `WrongThread`：`getContext` 在 worker thread 调用 | 与本 change 要改的 HDR GL 渲染路径同一区域，新增 uniform 传参时须避免同类线程越界 |
| `UnifiedPanel.kt:716` | `SuspiciousIndentation` | tasks §2.7 要在此文件注入场注册表，改动时顺带留意该行 |
| `HomeScreen.kt:785` | `StateFlowValueCalledInComposition` | 与场注册表的 Compose 读取纪律相关：注册表状态读取须走 `State`/`collectAsState`，不得在 composition 内裸读 `.value` |

**处置立场**：这 8 个 error 是历史基线，修它们**不在本 change 范围内**（避免扩大改动面）。但本 change 新增代码 SHALL NOT 引入同类问题；实现完成后重跑 `:app:lintRelease`，error 数不得超过基线 8 个。

### 三条建议（按影响排序）

1. **[HIGH]** Lint 0 分是综合分的唯一大缺口（权重 23.08%，缺口 2.31）。建议**另开** change 处理：或加 `lint-baseline.xml` 锁定历史 8 个 error 只看新增，或逐条修（4 处 NewApi 加版本门控最直接）。本 change 不做。
2. **[MED]** GBrain `pgvector` 检查未通过导致 status=warnings（缺口 0.385）。属本地知识库环境问题，与本仓库代码无关。
3. **[LOW]** shellcheck 未安装导致 27 个 `scripts/*.sh` 无 lint 覆盖。装上即可补齐一个维度，与本 change 无关。

## Risks / Trade-offs

- **[R1 · 主要风险] 不改饱和行程 → 中等拖拽的颈部仍不够饱满** → 场吸引（D1-1）承担"可见性"，位移上调（D1-2）承担"饱满度"。若真机主观验收仍嫌不足，唯一后续手段是调整 `ContentDeformReachOfShortEdge`，而这改变全站跟手手感并触及 mem-074，须用户再次书面授权，不在本 change 内自行推进。
- **[R2] 场吸引意味着"未接触即形变"，可能被感知为组件抖动或误触反馈** → 强度用 `smoothstep` 从 0 起、且只在存在活跃交互时才产生（静止界面绝不自发形变）；真机验收时若观感不佳，可只收窄 `FusionReachDp` 而不推翻架构。
- **[R3] Tag 越界绘制落在 mem-086 上百轮回归区** → D11 三层防线；这是本 change 最可能引入回归的位置。
- **[R4] 场注册表是新增基建，写入频率是性能主风险** → D3 需求门把稳态开销降到布尔判断量级；上限由单测锁定；不以降 blur / 关形变兜底（mem-076 / mem-087 / mem-101）。
- **[R5] 方案 B / API 31–32 的 Path 近似与方案 C 的 shader 观感不完全一致** → 用户 STOP_1 已选 `approximate-shared-curve`（共享同一 smooth-min 曲线做近似），接受近似差异，双路径共用同一几何纯函数以保证形态趋同。
- **[R7 · Phase 4 新增] D18 的局部 quad 可能裁掉光晕边缘** → GL 代码不可直测，是本 change 唯一「错了但可能测不出来、真机上表现为光晕被切一刀」的位置。防线为 D21 抽出的影响范围纯函数 + `HdrGlowQuadBoundsTest` 极端组合断言（最大羽化 × 最长拖尾）+ 3.7 的量化亮度采样。若真机出现硬边，唯一正确处置是放大影响范围，**不得**用缩小羽化或降拖尾长度来"贴合" quad。
- **[R8 · Phase 4 新增] `LayoutCoordinates` 引用在查询时可能已 detached** → CEO 第 4 节改为存引用后引入的新失效路径（离屏回收、节点销毁）。防线为查询前 `isAttached` 检查 + 从活跃集合剔除 + `InteractiveFieldRegistryTest` 断言；漏检的后果是抛异常而非静默画错，属"响亮失败"，可接受。
- **[R6] `popupAlignment` 从公开 API 移除是 API 收窄** → 影响面限于本仓库内部 call site，走查清单在 tasks 中逐项核对；收窄方向与 mem-049 一致，不引入分叉。

## Migration Plan

1. 从 `main` 拉 `feature/v14713-liquid-fusion-glow`，`versionCode 14713` / `versionName 1.4.7.13`。
2. 按 D13 的八段顺序推进，每段独立可编译、可真机观察。
3. 阶段 2（光晕柔化）与其余部分解耦，可单独回滚而不破坏地基。菜单两段为**单向依赖**（融球桥 → 四象限对齐）：桥可在对齐之后单独回滚，对齐不可在桥存在时单独回滚（CEO 第 3 节修正，原"两段解耦"表述不成立）。
4. 回滚策略：本 change 全程在独立分支，最小回滚粒度为单个 task 的提交；**任何回滚须用户本轮书面授权**（mem-042 / `no-rollback-without-permission`）。
5. 验收：`assembleDebug` + `installDebug` 到真机，按 `com.xmankevin.lightspot.debug` 包名核对安装证据（mem-043 / mem-048）；HDR 开关 × 液态玻璃开关四种组合各走一遍；六项既有铁律回归单测须全绿。

## Open Questions

无阻塞项。STOP_2 的 13 项 must-fix 已由 D1–D13 逐条关闭。

唯一预留：R1 提到的形变饱和行程调整，若真机验收后需要，须用户单独授权后另行处理。

## 项目记忆合规

本设计触达的 `confidence: high` 条目及遵守方式（与 proposal 同表，此处补充 design 层落点）：

| 条目 | 设计落点 |
|---|---|
| mem-004 边距铁律 | D1 用场吸引替代"改边距腾空间"；D11 源码锁断言冻结值原值 |
| mem-074 单段 tanh 跟手 | D1 明确**不改**饱和行程与曲线形状 |
| mem-075 形变常量同步单测 | D1 同步项写入 tasks |
| mem-076 / mem-087 禁降视觉动效 | D10 只增羽化不降下限；D3 靠需求门而非降画质控开销；D12-4 无障碍静态终态保留视觉 |
| mem-079 Tag 统一 chrome | D11 断言未回退 Popup 双体系 |
| mem-080 禁跨父子级边界偷修 | D6-3 结构分隔矩形作为**排除**判据，不作为绘制手段 |
| mem-084 按压态层级 | D9 颈部寄生按压层，不新建中间层 |
| mem-086 Tag 回归区 | D11 三层防线 |
| mem-089 禁关 lens 修接缝 | D5 明确禁止以降 lens / 关 blur 抹平接缝 |
| mem-092 / mem-093 / mem-099 / mem-100 | D4 复用 MenuSample 与 OverlayCaptureStack，不新起采样环 |
| mem-101 保护窗与 chrome 解耦 | D3 注册表不订阅端侧推理状态，不新增全局保护窗 |
| mem-103 / mem-104 / mem-098 | D11 源码锁含 `../app/` 回退；死断言；同步既有 suite |
| mem-105 / mem-112 旋转禁旧画面 | D12-2 全量 invalidate，不沿用旧坐标 |
| mem-117 主窗口 SDR | D5 全部亮度走既有单例 overlay，不新增 HDR 绘制面 |
| mem-118 glass-on-glass 矩阵 | D8 不新增 role、不动 DirtyGate 壳层边界 |
| mem-049 UnifiedMenu 单一管线 | D7 全站唯一决策函数并移除 call site 传参，收紧而非 override |
| mem-042 禁擅自回滚 | Migration Plan 第 4 条 |
| mem-043 / mem-048 安装证据 | Migration Plan 第 5 条 |
| mem-056 开发与单测同 task | D1 / D10 / D11 均把单测同步写入同一 task |

**override 声明**：无。

## 统一审计报告

> 分支：`main`（`feature/v14713-liquid-fusion-glow` 尚未创建，属 tasks §1.1） | 更新：2026-08-12T16:13:15Z

### 一句话结论

五项需求的范围、顺序、验收判据与风险登记均已闭合，审计过程改掉了两处会在实现期卡住的设计缺陷（菜单两段顺序倒置、D17 与 D20 互相矛盾），可实施。

### 阶段状态

| 阶段 | 状态 | 产出落点 |
|---|---|---|
| 0A office-hours | SKIPPED | 问题与方案在 STOP_1/STOP_3 已澄清 |
| 0B health | DONE | `## 代码健康基线`（7.3/10，lint 8 error 基线） |
| 1 CEO（四节子集） | DONE | 本节 + tasks 2.11 / 3.7 / §6 §7 互换 + R7 / R8 |
| 2A design-consultation | SKIPPED | `.cursor/rules/*.mdc` 实际充当 DESIGN.md |
| 2B-a plan-design-review | DONE | `## 设计评审结论`（6→9 分，D14–D16） |
| 2B-b 视觉定稿 | SKIPPED | `visual_preview.enabled = false`（用户两次确认） |
| 3 eng-review | DONE | `## 工程评审结论`（D17–D21） |
| 4 investigate | SKIPPED | 非 bug 类需求，无根因待查 |

### 你已确认的决定

| 决策点 | 选择 |
|---|---|
| Phase 4 阶段范围 | 只跑 CEO 四节子集，跳过 stage 4 |
| 审阅姿态 | HOLD SCOPE（锁定原始五项，不增不减） |
| 验收关卡 | 2.11 与 3.7 双量化硬门 |
| 菜单两段顺序 | 互换，四象限对齐先行 |
| D17/D20 冲突 | 存 `LayoutCoordinates` 引用，查询时现算 |

### 待你决定

无。CEO 四节已逐节收敛。

### 专业修改摘要

1. **复杂度挑战结论**：新增源文件精确为 5 个（`LocalInteractiveFieldRegistry` 并入 Registry），逐个挑战后无冗余——`FieldNeighborIndex` 是可替换实现点，合并会焊死 uniform grid → 四叉树的升级路径。
2. **验收硬门量化**：`tasks 2.11` 改为改造前后 `dumpsys gfxinfo` 的 jank 帧数与 P95 对比，超基线不得进第 3 段；`tasks 3.7` 改为同机位同组件按压峰值帧的中心与三环像素亮度采样对比，峰值不得低于改造前。两项数据均记入 `manual-qa.md`。
3. **顺序缺陷修正**：D13 原把菜单融球桥排在四象限对齐之前并声称两段解耦，但桥须消费 D7 推导的 `TransformOrigin`。已互换为 §6 对齐 → §7 桥，并把 Migration Plan 的"两段解耦"改为"单向依赖"。
4. **D17/D20 矛盾消解**：原文一处要求门在回调入口 return（不调 `localToWindow`），另一处要求每次布局记录窗口矩形，二者不可兼得。改为登记 `LayoutCoordinates` **引用**、查询时现算矩形并先查 `isAttached`；spec 同步新增「节点已 detached 时跳过」场景，并把"全量 invalidate 矩形"改为"清空重建分桶索引"。
5. **风险登记补两条**：R7（局部 quad 裁掉光晕边缘，本 change 唯一可能测不出的错，且明确禁止用缩羽化贴合 quad）、R8（引用在查询时 detached，属响亮失败可接受）。

### 明确不做（NOT in scope）

- 缩范围或分两轮交付五项需求（HOLD SCOPE）
- 把交互场注册表扩展为通用空间关系基建（拖拽排序 / 吸附对齐 / 热区避让）
- 修既有 8 个 lint error（历史基线，另开 change）
- 信息架构 / 用户旅程 / AI 味三维评审、视觉 mockup 定稿
- stage 1 CEO 的商业维度七节与 stage 4 根因调查

**Memory 合规：PASS**（无 override；本轮 CEO 四节新增改动均未触碰 mem-004 冻结边距、mem-074 跟手曲线、mem-076 / mem-087 视觉下限；2.11 / 3.7 两个硬门显式写入"禁以降 blur / 关形变 / 缩羽化兜底"）

**VERDICT:** 可实施
