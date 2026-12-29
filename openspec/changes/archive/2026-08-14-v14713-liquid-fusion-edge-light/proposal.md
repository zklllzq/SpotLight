# v14713 液态融球与邻域边缘光

## Why

统一交互组件（[UnifiedTag] / [UnifiedCapsuleButton] / [UnifiedCircleButton] / FormField 等）目前的按压表现是**孤立**的：每个组件各自缩放、形变、发光，彼此之间没有任何视觉关系。当两个标签在横滑行里被拖到几乎贴在一起时，它们仍是两个互不相干的硬边矩形；一个组件的光晕也不会在邻居身上留下任何痕迹。这让「液态玻璃」体系止步于单体质感，缺少 iOS 26 那种**组件之间彼此感知**的整体液态感。

本 change 把「邻域」变成统一交互体系的一等概念：组件互相知道对方在屏幕上的位置，于是可以相融（融球）、可以互相照亮（边缘光）、按钮与它弹出的菜单可以是同一团液体的两个形态。同时把光晕自身的边缘从「正圆硬边」改造为「柔和非圆的绒毛感」，并让全部新增光效沿用既有单例 HDR overlay，不新增第二个 HDR 绘制面。

## What Changes

阶段顺序按用户 Phase 3 决策 `reorder-glow-first` 排定（光晕柔化前移、需求 3 拆两组、HDR 为横切属性）。

- **交互场地基（新）**：新增全窗口唯一的交互场注册表，可按压组件在按压/形变/拖拽期把自身变换后的窗口矩形登记进去，供邻居查询。范围为**全窗口一张表**，但用硬预算约束开销：只登记处于活跃交互的节点、每节点邻居上限 3、滚动期坐标上报按帧合并，上限由单测锁死（用户决策 `keep-global-with-budget`）。
- **光晕柔和化（需求 4 · 前移）**：光晕包络由单一正圆高斯改为「宽 halo 叠加 + 极角扰动」，使边缘非正圆、更液体；指尖移动时沿运动方向拉伸出绒毛状拖尾。**只增羽化与层次，不下调任何既有 peak / alpha / feather / scale 下限**（mem-076 / mem-087）。HDR 与 SDR 两条路径同步。
- **邻域边缘光（需求 2）**：组件光晕照亮相邻同类组件的**朝向侧边缘**——限制在邻居轮廓内侧的窄带，按距离与朝向衰减。这与既有 shader 中「消除自身外扩光环」的意图不冲突：前者是邻居身上的受光带，后者是自身向外的漏光。
- **液态融球（需求 1）**：两组件接近时以 smooth-min 融合场生成颈部。触发窗口用**场吸引 + 上调位移上限**双手段打开（用户决策 `both`）：正间距未相切时两侧即互相拉出尖角与颈部雏形；同时本轮授权上调 [UnifiedInteractiveChromePhysics] 的位移上限常量。**禁止**为腾出融球空间修改任何 padding / margin / contentPadding / 行高（mem-004 边距铁律）。渲染分方案 C（Backdrop runtimeShaderEffect）与方案 B / API 31–32（Path 近似）两路。
- **菜单融球桥（需求 3-a）**：[UnifiedButton] 弹出 / 收起 [UnifiedMenu] 时，按钮与菜单之间生成融球颈部桥，与出入场进度共享同一驱动；出入场由 tween 改为与 chrome 同源的 spring。
- **菜单四象限对齐（需求 3-b）**：按钮与菜单按菜单所处屏幕象限做左上/右上/左下/右下角对齐。实现为**全站唯一的对齐决策函数**，call site 不再传 `popupAlignment` 覆盖（用户决策 `single-pipeline-no-override`）——因此**不 override** mem-049，仍是单一管线。
- **HDR 横切属性（需求 5）**：上述全部光效受设置页 HDR 显示开关控制，开时走既有单例 [HdrGlowGLSurfaceView] overlay（新增邻居矩形与融球高光作为该 overlay 的额外 glow point / uniform），关时走 SDR Canvas 等价路径。**不新增第二个 HDR 绘制面**，主窗口维持 SDR（mem-117）。
- **版本号**：`versionCode 14712 → 14713`，`versionName 1.4.7.12 → 1.4.7.13`（用户 INIT 轮授权）。
- **文档**：README + UPGRADE 新增 1.4.7.13 版本块。

**非目标**：结构边界两侧的组件不参与融球（用户 STOP_1 决策 `exclude-structural-boundary`，判据在 design 中给出可执行定义）。本 change 不做视觉 mockup 审阅（STOP_1 `visual-preview-off`），验收走真机主观比对 + 单测锁下限。

## Capabilities

### New Capabilities

- `interactive-fusion-field`：交互场注册表与邻域判定（全窗口单表 + 活跃节点 + K=3 + 帧级合并预算）、融球几何（场吸引、smooth-min 颈部、结构边界排除判据）、邻域边缘光几何（受光窄带、朝向与距离衰减）、方案 B / C 双渲染路径归属与 API 31–32 降级。
- `unified-menu-metaball-transition`：按钮↔菜单融球桥（与出入场进度同源、spring 驱动）、四象限对齐的全站唯一决策函数（禁 call site 覆盖，落实 mem-049）。

### Modified Capabilities

- `hdr-display`：既有「按压光晕局部 HDR 三态门控」「全局按压光晕 overlay 单例」「按压光晕 coordinator 窗口坐标注册」「多光晕 GL 渲染 premultiplied blend」需扩展 —— 光晕包络柔化（非正圆 + 运动向绒毛拖尾，HDR/SDR 双路径）、邻居矩形作为定长 uniform 传入以绘制边缘光、融球颈部高光注册为该单例 overlay 的 glow point。新增光效**不得**新增第二个 HDR surface。
- `liquid-glass-rendering`：既有「Backdrop CompositionLocal sampling isolation」「Glass sample session roles and consumer matrix」需扩展 —— 融球颈部区域的背板采样角色定位（对齐现有 `GlassSampleSession` / `GlassSampleRole` 矩阵与 DirtyGate 边界，**不推翻** mem-118 结论）、方案 C 下 metaball runtimeShaderEffect 在 effects 链中的挂载位置与 padding 取值。
- `ui-component-layering`：既有「Interactive chrome z-band contract」「L4 UnifiedInteractiveChromeHost adoption」需扩展 —— 新增交互场层（`ui/unified/field/`）在三层 taxonomy 中的归属（unified 层、禁 `data.*` import）、融球颈部与边缘光的绘制层归属及其与「按压态层级高于相邻组件」（mem-084）的共存方式。

## Impact

**新增**：`ui/unified/field/`（场节点、注册表、邻居索引、CompositionLocal）、`InteractiveFusionGeometry.kt`（纯函数几何）、`InteractiveFusionOverlay`（方案 B 路径）、`menuCornerAlignment` 决策函数、metaball AGSL shader。

**修改**：`UnifiedInteractiveChrome.kt`（窗口几何计算抽为可复用且无条件执行、双消费者分发）、`UnifiedInteractiveChromePhysics.kt`（位移上限常量上调 —— 本轮授权）、`assets/shaders/fs_hdr_glow.frag`（柔化包络 + 邻居边缘光 uniform）、`HdrGlowOverlayCoordinator` / `HdrGlowGLRenderer`（邻居矩形与融球高光）、`LiquidGlassBackdrop.kt`（方案 C 挂载点）、`UnifiedMenu.kt`（对齐管线、spring、融球桥）、三处 Window 根（MainActivity / VideoPlayerActivity / UnifiedPanel）注入注册表。

**走查面**：全部现有 `UnifiedMenu` call site（移除 `popupAlignment` 传参）、九类可按压组件 profile 的场注册接入。

**风险面**：`UnifiedInteractiveChromePhysics` 常量变更须同步 `LiquidGlassDeformTest`（mem-075）；Tag 越界绘制叠加 mem-086 高频回归区，须新增死断言单测（mem-098）；场注册表写入频率是本 change 的主性能风险源（mem-076 / mem-087 / mem-101）。

**依赖**：无新增外部依赖（Kyant backdrop 2.0.0 已在用，其 `runtimeShaderEffect` 为现有 API）。

## 项目记忆合规

| 触达条目 | 约束 | 本 change 如何遵守 |
|---|---|---|
| **mem-004** chip 边距铁律 | 禁改 padding/margin/行高腾空间 | 融球触发窗口用「场吸引 + 位移上限上调」打开，**不动**任何边距冻结值；越界绘制靠 `clip = false` / elevate |
| **mem-076 / mem-087** ANR 禁降视觉动效 | 禁关 Haze、禁 tint-only、禁拆形变 | 光晕柔化**只增羽化不降强度**；性能靠场注册表预算（活跃节点 / K=3 / 帧级合并）而非降画质 |
| **mem-049** UnifiedMenu 单一管线 | 禁按 Screen 分叉 anchor | 四象限对齐为全站唯一决策函数，call site 不传 alignment；**不 override** |
| **mem-084** 按压态层级 | 按压态须高于相邻组件 | 融球颈部层归属在 `ui-component-layering` delta 中与 z-band 契约一并定义，不各自为政 |
| **mem-086** Tag 按压裁切回归 | 上百轮回归区 | 新增死断言单测覆盖越界绘制与横滑不被改坏 |
| **mem-089** 方案 C 禁关 lens 修细线 | 保留玻璃质感 | 融球颈部不以关 lens / 降 blur 方式消除接缝 |
| **mem-092 / mem-093 / mem-099 / mem-100 / mem-118** 玻璃管线与采样矩阵 | 单一策略、角色分离、DirtyGate 仅壳层 | 融球采样经既有 `GlassSampleSession` 角色定位，不新起采样环、不推翻 DirtyGate 结论 |
| **mem-101** 保护窗 bounded | 玻璃参数不变、chrome 禁订阅推理状态 | 场注册表不订阅端侧推理状态；不引入新的全局保护窗 |
| **mem-117** 主窗口 SDR | 整窗 colorMode=hdr 禁用于 MainActivity | 新增光效复用既有单例 overlay，不新增 HDR surface、不改主窗口 colorMode |
| **mem-070 / mem-074 / mem-075** chrome 物理内核 | 单一内核；常量变更须同步单测 | 位移上限上调在 `UnifiedInteractiveChromePhysics` 内改（不 duplicate 内核），同步 `LiquidGlassDeformTest` |
| **mem-098 / mem-103 / mem-104** 回归测纪律 | 须死断言；源码锁须含 `../app/` 回退 | 新增 4 类单测均按此规范；触及 Glass/z-band 矩阵时同步既有 suite |
| **mem-116** 禁未授权视觉手段 | 仅用户书面要求才加 | 本 change 全部视觉改动均为用户本轮明确要求的五项 |

**override 声明**：本 change **无** memory override。用户在 Phase 3 就 mem-049 明确选择「单一管线、取消任意覆盖」，因此不构成冲突。
