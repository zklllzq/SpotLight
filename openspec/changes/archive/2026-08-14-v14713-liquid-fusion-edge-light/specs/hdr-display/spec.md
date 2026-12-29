## MODIFIED Requirements

### Requirement: 按压光晕 coordinator 窗口坐标注册

系统 SHALL 提供 `HdrGlowOverlayCoordinator` + `LocalHdrGlowOverlayCoordinator`（CompositionLocal），API：`register(id, params)` / `update(id, params)` / `unregister(id)`，`params` 含 color(RGBA)/centerX-Y(窗口坐标)/radiusPx/peak/featherMul/cornerRadiusPx，并 SHALL 通过**可空子对象** `GlowNeighborhood?` 承载邻域信息：定长 3 组邻居矩形（窗口坐标 + 圆角 + 朝向权重，来源为 `InteractiveFieldRegistry` 查询结果）、运动方向向量（用于柔化拖尾）、融球颈部高光的中心与强度。无邻居时该字段 SHALL 为 `null` 且 SHALL NOT 构造新对象，使常见路径的每帧分配量与扩展前一致；MUST NOT 将这些字段平铺进 `GlowPointParams` 使其膨胀至二十余个字段。MUST NOT 改用可变对象池复用 `GlowPointParams`——`glowPoints` 为 `SnapshotStateMap`，可变对象改字段不触发 Snapshot 失效会导致 overlay 读旧值不重绘。

几何与坐标 SHALL 在 `Modifier.onGloballyPositioned` 回调内（layout 阶段）计算并更新，composition 内 MUST NOT 执行 `localToWindow` 等矩阵变换或 `shape.createOutline`；组件离开 composition 时 SHALL 由 `DisposableEffect` onDispose unregister。

#### Scenario: 按压注册与注销

- **WHEN** 用户按压组件
- **THEN** 组件 SHALL `coordinator.register(id, params)` 注册按压点；松手或组件离开 composition SHALL `coordinator.unregister(id)`

#### Scenario: 窗口坐标实时更新

- **WHEN** 组件位置变化（滚动/动画/旋转）
- **THEN** `onGloballyPositioned` SHALL 回调新 `positionInWindow()`，coordinator.update 更新坐标，光晕跟手

#### Scenario: 邻居矩形随查询结果更新

- **WHEN** 活跃按压节点经 `InteractiveFieldRegistry` 查得至多 3 个合格邻居
- **THEN** `params` SHALL 携带这些邻居的窗口矩形与朝向权重
- **AND** 邻居数不足 3 时空位 SHALL 以强度 0 填充，渲染结果 SHALL 与无邻居时一致

#### Scenario: 无邻域信息时行为等价

- **WHEN** `GlowNeighborhood` 为 `null`
- **THEN** 光晕渲染结果 SHALL 与本 change 之前的既有行为等价
- **AND** 每帧分配量 SHALL 与扩展前一致（不构造邻域对象）

#### Scenario: composition 内无矩阵变换

- **WHEN** 检查按压组件的几何上报实现
- **THEN** `localToWindow` / `createOutline` SHALL 只出现在 `onGloballyPositioned` 回调内
- **AND** composable 函数体内 MUST NOT 直接执行矩阵变换或直写 `SnapshotStateMap`

## ADDED Requirements

### Requirement: 光晕包络柔化且不下调既有下限

按压光晕的包络 SHALL 在既有基础上叠加更宽的次级 halo 层、极角方向扰动（使边缘非正圆）与沿运动方向的拉伸拖尾（绒毛感）。系统 MUST NOT 下调任何既有 `peak` / `alpha` / `feather` / `scale` 下限值。HDR 与 SDR 两条路径 SHALL 同步实现同一包络几何，仅峰值上限不同。

三项柔化量 SHALL 以**相对比例**表达并落在下列区间（单测断言不得越界）：极角扰动幅度 `±0.06 – ±0.10`（相对光晕半径）；次级 halo 半径 `1.8×` 主层半径且其 alpha `0.25×` 主层 alpha；运动拖尾长度随瞬时速度线性趋近上限 `1.6×` 光晕半径。次级 halo 的 alpha 倍率 SHALL 保证叠加后整体峰值不高于既有峰值，即柔化 MUST NOT 变相提亮。

**NOT**：MUST NOT 以「更柔和」为由降低光晕强度、缩小半径或减弱可见度（mem-076 / mem-087）。

#### Scenario: 边缘非正圆

- **WHEN** 用户按压组件产生光晕
- **THEN** 光晕边缘 SHALL 呈非正圆的液态轮廓，MUST NOT 为单一正圆硬边
- **AND** 扰动幅度 SHALL 落在半径的 ±0.06 – ±0.10 区间内（低于下限肉眼不可辨，高于上限边缘出现破口）

#### Scenario: 移动时绒毛拖尾

- **WHEN** 用户按住并移动指尖
- **THEN** 光晕 SHALL 沿运动方向拉伸出边缘柔和的拖尾
- **AND** 拖尾长度 SHALL NOT 超过光晕半径的 1.6 倍（否则呈彗尾而非绒毛）

#### Scenario: 柔化不变相提亮

- **WHEN** 次级 halo 与主层叠加完成
- **THEN** 叠加后整体峰值 SHALL NOT 高于既有峰值
- **AND** 次级 halo alpha SHALL 为主层的 0.25 倍

#### Scenario: 既有下限不被下调

- **WHEN** 柔化实现完成
- **THEN** 单测 SHALL 断言 peak / alpha / feather / scale 各下限常量保持原值或更高

#### Scenario: HDR 与 SDR 几何一致

- **WHEN** 分别在 HDR 开关开与关的状态下按压同一组件
- **THEN** 两者的光晕包络几何 SHALL 一致，仅峰值上限不同

### Requirement: 邻域边缘光走单例 overlay 渲染

邻域边缘光的亮度 SHALL 由既有全局单例 `HdrGlowOverlayRoot` / `HdrGlowGLSurfaceView` 产生，`fs_hdr_glow.frag` 的遮罩 SHALL 由自身形状遮罩改为「自身形状遮罩」与「邻居轮廓内侧窄带遮罩」二者取最大值。既有将光晕裁在自身轮廓内、不向外发散光环的逻辑 SHALL 保持。系统 MUST NOT 为邻域边缘光新增第二个 HDR 绘制面或改变主窗口 colorMode（mem-117）。

#### Scenario: 边缘光由单例 overlay 产生

- **WHEN** HDR capable 设备且 HDR 开关开且发生带邻居的按压
- **THEN** 邻居受光带 SHALL 由既有单例 overlay 渲染
- **AND** 系统 SHALL NOT 新增额外 SurfaceView 或改主窗口 colorMode

#### Scenario: shader 遮罩取并集

- **WHEN** 渲染带邻居的光晕
- **THEN** 片元遮罩 SHALL 为 `max(自身形状遮罩, 邻居内侧窄带遮罩)`
- **AND** 自身轮廓外 SHALL 仍无发散光环

#### Scenario: HDR 关闭时 SDR 等价路径

- **WHEN** HDR 开关关或设备不 capable
- **THEN** 邻域边缘光 SHALL 走 SDR 路径（peak=1）呈现同一几何

### Requirement: 融球颈部高光并入被按压节点光点且 quad 缩至影响范围

融球颈部的高光 SHALL 由既有单例 overlay 产生并与组件光晕共用同一 tone 曲线，但 SHALL NOT 注册为**独立** glow point——而 SHALL 作为**被按压节点光点的附加 uniform** 一并计算（颈部本就落在该光点 quad 的覆盖范围内），以避免新增一个全屏 fragment pass。同时 `HdrGlowGLRenderer` 的 `drawQuad` SHALL 由全屏改为覆盖该光点**影响范围**的局部矩形（或等效 scissor）；影响范围 SHALL 由纯函数计算（输入中心、半径、羽化倍率、拖尾长度，输出应覆盖矩形）并由单测断言其包住全部可见像素并留有余量。颈部的折射与胶体质感 SHALL 由组件所在层的 backdrop effect 产生且本身不发光。系统 SHALL NOT 让同一视觉亮度量同时由 overlay 与组件层分别产生。

#### Scenario: 颈部高光不新增 pass

- **WHEN** 两节点进入融合且 HDR 开关开
- **THEN** 颈部高光 SHALL 由被按压节点的既有光点一并渲染
- **AND** overlay 的 glow point 数量 SHALL NOT 因颈部而增加
- **AND** 颈部与组件之间 SHALL NOT 出现亮度断层

#### Scenario: quad 缩至影响范围且不裁切可见像素

- **WHEN** 渲染任一 glow point
- **THEN** `drawQuad` 覆盖矩形 SHALL 由纯函数依中心 / 半径 / 羽化倍率 / 拖尾长度算出
- **AND** 单测 SHALL 断言该矩形包住全部可见像素并留余量，MUST NOT 裁掉光晕边缘

#### Scenario: 亮度与折射分工

- **WHEN** 检查颈部渲染实现
- **THEN** 亮度 SHALL 仅来自 overlay，折射与胶体 SHALL 仅来自组件层 backdrop effect

#### Scenario: 不以降 lens 抹平接缝

- **WHEN** 颈部与组件交界出现接缝
- **THEN** 修复手段 MUST NOT 为关闭 lens、降低 blur 或以纯 tint 冒充玻璃（mem-089）
