## ADDED Requirements

### Requirement: 交互场注册表全窗口单表

系统 SHALL 提供全窗口唯一的交互场注册表 `InteractiveFieldRegistry` 及 `LocalInteractiveFieldRegistry`（CompositionLocal），在每个持有按压光晕的 Window 根注入（`MainActivity` / `VideoPlayerActivity` / `UnifiedPanel` 体系）。注册表 SHALL 记录每个参与节点的 `LayoutCoordinates` 引用（窗口矩形由其现算，见需求门一节）、圆角、短边、容器域 id、采样角色域与 z-band，供融球与邻域边缘光查询邻居。注册表 SHALL NOT 跨 Window 共享，SHALL NOT 订阅端侧推理状态（mem-101）。

#### Scenario: Window 根注入注册表

- **WHEN** `MainActivity` / `VideoPlayerActivity` / `UnifiedPanel` 体系的 Composable 树建立
- **THEN** 系统 SHALL 在该 Window 根注入唯一 `InteractiveFieldRegistry` 实例
- **AND** 同一 Window 内所有可按压组件 SHALL 读到同一实例

#### Scenario: 跨 Window 不共享

- **WHEN** `MainActivity` 与 `VideoPlayerActivity` 同时存在各自的注册表
- **THEN** 两个注册表 SHALL 互相独立，任一方的节点 MUST NOT 成为另一方的邻居候选

### Requirement: 注册表需求门与开销预算

注册表 SHALL 实现需求门（demand gate）：暴露 `hasActiveInteraction` 状态。需求门门控的对象 SHALL 为**邻居查询与 Snapshot 写入**，而 SHALL NOT 包含「节点登记」本身——静止节点每次布局 SHALL 将 `LayoutCoordinates` **引用**写入注册表的**非 Snapshot 普通字段**（一次赋值，不触发重组、不做矩阵运算）。窗口矩形 SHALL 在**查询时刻**由该引用现算（`boundsInWindow()` / `localToWindow`），查询前 SHALL 检查 `isAttached`，detached 节点 SHALL 被跳过并从活跃集合剔除；注册表 MUST NOT 缓存矩形数值字段。几何 SHALL NOT 在 composition 内计算，composition 内 MUST NOT 执行矩阵变换。活跃节点（按压 / 形变 / 拖拽 / 菜单展开中）的每帧 Snapshot 写入 SHALL 经不超过一帧（`InteractiveChromeDeformMinFrameIntervalMs` ≤ 16ms）的合并节流。邻居查询 SHALL 走 uniform grid 分桶，每节点邻居数 SHALL NOT 超过 3。上述预算 SHALL 由单测死断言锁定。

#### Scenario: 无活跃交互时零 Snapshot 写入与零查询

- **WHEN** 用户滚动含可按压组件的列表且当前无任何按压 / 拖拽 / 菜单展开
- **THEN** 系统 SHALL NOT 执行任何邻居查询，SHALL NOT 产生任何 Snapshot 写入或重组
- **AND** 静止节点的开销 SHALL 仅为 layout 回调内一次引用赋值，SHALL NOT 包含任何矩阵变换

#### Scenario: 滚动后首次按压坐标新鲜

- **WHEN** 用户先滚动列表使邻居位置改变，随后按下某个组件使需求门打开
- **THEN** 邻居查询 SHALL 由已登记的 `LayoutCoordinates` 引用现算矩形，得到**查询当刻**的真实坐标
- **AND** MUST NOT 使用滚动前的过期坐标绘制颈部或受光带
- **AND** MUST NOT 因等待下一次布局回调而漏掉首帧融球

#### Scenario: 节点已 detached 时跳过

- **WHEN** 某已登记节点的 `LayoutCoordinates.isAttached` 为 false（节点已离屏回收）
- **THEN** 查询 SHALL 跳过该节点，MUST NOT 对其调用 `boundsInWindow()`
- **AND** 该节点 SHALL 被从活跃集合剔除

#### Scenario: composition 内不做几何

- **WHEN** 检查交互场几何上报实现
- **THEN** 矩阵变换 SHALL 只出现在 `onGloballyPositioned` 回调内
- **AND** composable 函数体内 MUST NOT 出现 `localToWindow` / `createOutline` 调用

#### Scenario: 邻居数量上限

- **WHEN** 某节点周围有超过 3 个候选邻居
- **THEN** 查询 SHALL 只返回最近的 3 个
- **AND** 单测 SHALL 断言该上限不被放宽

#### Scenario: 活跃节点写入帧级合并

- **WHEN** 活跃节点在同一帧内多次产生变换更新
- **THEN** 注册表写入 SHALL 合并为不超过一次，间隔 SHALL NOT 超过 16ms 的节流上限

### Requirement: 融球触发以间距为连续变量

融球 SHALL NOT 以几何相交为触发条件，而 SHALL 以两节点最近间距 `d` 为连续变量：当 `d ≤ FusionReachDp`（20dp）时融合强度 `t = smoothstep(FusionReachDp, 0, d)` 单调上升，`d = 0`（相切）时处于中段，`d < 0`（相交）时进入完全融合。颈部几何 SHALL 由 polynomial smooth-min 纯函数生成，方案 B 与方案 C 双路径 SHALL 共用同一曲线函数以保证形态趋同。

**NOT**：SHALL NOT 通过修改任何 padding / margin / contentPadding / 行高 / Spacer 为融球腾出空间（mem-004 边距铁律）。

#### Scenario: 轻按即出现融球雏形

- **WHEN** 两个间距 8dp 的 Large `UnifiedTag` 中一个被轻按（缩放 1.058，未拖拽）
- **THEN** 两侧 SHALL 出现互相拉出的尖角与颈部雏形
- **AND** 融合强度 SHALL 对应 `d ≈ 5.7dp` 处的 `smoothstep` 取值

#### Scenario: 相交时完全融合

- **WHEN** 被按压节点因位移侵入邻居轮廓（`d < 0`）
- **THEN** 两节点 SHALL 呈完全融合形态，颈部 SHALL 由 smooth-min 曲线连续过渡

#### Scenario: 超出触发范围不融

- **WHEN** 两节点最近间距大于 20dp
- **THEN** 系统 SHALL NOT 绘制任何颈部几何，且 SHALL NOT 产生额外 draw 或 uniform 写入

#### Scenario: 边距常量不被改动

- **WHEN** 融球实现完成
- **THEN** 单测 SHALL 断言 `TopBarFilterChipSpacing`(8dp)、`TopBarChipRowContentPaddingHorizontal`(16dp)、`TopBarFilterRowTopPadding`(6dp)、`TopBarInnerBottomPadding`(10dp) 等冻结值保持原值

### Requirement: 位移上限上调且不改跟手曲线

`UnifiedInteractiveChromePhysics` 的位移上限系数 SHALL 由 `shortEdge × 0.26` 上调为 `shortEdge × 0.34`（本轮用户授权）。形变饱和行程 `ContentDeformReachOfShortEdge`（1.75 × 短边）与单段 tanh 曲线 SHALL 保持原样，MUST NOT 拆为两段或改变行程（mem-074）。常量变更 SHALL 在同一 task 内同步更新 `LiquidGlassDeformTest`（mem-075）。

#### Scenario: 满位移量提升

- **WHEN** 短边 36dp 的节点被拖至位移饱和
- **THEN** 位移上限 SHALL 为约 12.24dp（原约 9.36dp）

#### Scenario: 跟手曲线不变

- **WHEN** 检查形变物理实现
- **THEN** 饱和行程 SHALL 仍为 `min(短边 × 1.75, 屏幕向 × 0.34)` 的单段 tanh
- **AND** 单测 SHALL 断言未引入第二段曲线

### Requirement: 邻域边缘光绘制在邻居轮廓内侧

发光节点 SHALL 照亮相邻合格节点的朝向侧边缘：受光带 SHALL 绘制在**邻居**轮廓**内侧**，带宽约为邻居短边 × 0.25，强度 SHALL 正比于 `(1 - d / EdgeLightReachDp) × max(0, cos θ)`（θ 为邻居法向与两心连线夹角），并由邻居自身的绘制层承担，MUST NOT 越出邻居轮廓。既有「自身光晕不向轮廓外扩散光环」的裁切逻辑 SHALL 保持不变。

#### Scenario: 朝向侧被照亮

- **WHEN** 一个节点被按压且其右侧 12dp 处存在合格邻居
- **THEN** 该邻居的**左**侧内缘 SHALL 出现受光窄带
- **AND** 邻居的右侧内缘 SHALL NOT 出现受光

#### Scenario: 自身不外扩光环

- **WHEN** 邻域边缘光实现完成
- **THEN** 发光节点自身 SHALL 仍将光晕裁在自身轮廓内，MUST NOT 向轮廓外产生发散光环

#### Scenario: 距离衰减

- **WHEN** 邻居与发光节点的间距增大至 `EdgeLightReachDp`
- **THEN** 受光带强度 SHALL 单调衰减至 0

#### Scenario: 浅色主题可见性

- **WHEN** 应用处于浅色主题
- **THEN** 受光带 SHALL 采用提高对比的 tint 而非单纯提亮，以保证在亮底上可见

### Requirement: 结构边界排除判据

系统 SHALL 提供纯函数 `isFusionEligible(a, b, dividers)` 判定两节点是否可融合，下列任一条成立时 SHALL 排除：容器域 id 不同；`GlassSampleRole` 采样域不同；两节点连线穿过已登记的结构分隔矩形（顶栏底缘 / 底栏上缘 / 侧栏边界）；z-band 不同。结构分隔矩形 SHALL 由既有 chrome 组件在布局时登记，MUST NOT 要求各 Screen 手写特判。

#### Scenario: 跨面板边界不融

- **WHEN** 一个节点在 `UnifiedPanel` 内、另一个在页面内容层，且几何上间距小于 20dp
- **THEN** `isFusionEligible` SHALL 返回 false，系统 SHALL NOT 绘制颈部

#### Scenario: 穿过顶栏底缘不融

- **WHEN** 顶栏内的 chip 与顶栏下方页面内容中的 chip 间距小于 20dp
- **THEN** 两者连线穿过顶栏底缘分隔矩形，`isFusionEligible` SHALL 返回 false

#### Scenario: 同一 chip 行内可融

- **WHEN** 同一横滑 chip 行内两个相邻 Large Tag 间距 8dp
- **THEN** 容器域、采样角色域与 z-band 均相同且无分隔穿越，`isFusionEligible` SHALL 返回 true

### Requirement: 禁用态与无邻居退化

`disabled` 节点 SHALL NOT 登记进注册表、SHALL NOT 参与融球、SHALL NOT 接受受光。邻居查询无命中时融球与边缘光 SHALL 完全不绘制。

#### Scenario: 禁用组件不参与

- **WHEN** 一个 disabled 的 `UnifiedButton` 紧邻一个被按压的组件
- **THEN** 系统 SHALL NOT 在两者之间绘制颈部，且该 disabled 组件 SHALL NOT 出现受光带

#### Scenario: 无邻居零成本

- **WHEN** 被按压节点周围 20dp 内无合格邻居
- **THEN** 系统 SHALL NOT 产生颈部 draw、SHALL NOT 写入邻居 uniform

### Requirement: 多指与坐标失效处置

注册表 SHALL 支持多个活跃节点并发。两节点互为邻居时颈部 SHALL 只绘制一次，由 id 较小者负责，避免双绘叠色。窗口尺寸或 configuration 变化时注册表 SHALL 全量 invalidate（清空分桶索引并重建），MUST NOT 沿用旋转前的旧分桶命中结果（mem-105 / mem-112）。无障碍设置关闭动画（`ANIMATOR_DURATION_SCALE == 0`）时融球与边缘光 SHALL 取静态终态，保留视觉而仅去除过渡动画。

#### Scenario: 双指互为邻居只画一次颈部

- **WHEN** 用户双指同时按压互为邻居的两个节点
- **THEN** 系统 SHALL 只绘制一条颈部，由 id 较小的节点负责
- **AND** 颈部 SHALL NOT 因双方各画一次而出现叠色加深

#### Scenario: 旋转后坐标全量失效

- **WHEN** 设备旋转导致窗口尺寸变化
- **THEN** 注册表 SHALL 清空并重建分桶索引
- **AND** MUST NOT 用旋转前的分桶命中结果绘制颈部或受光带

#### Scenario: 关闭动画时取静态终态

- **WHEN** 系统 `ANIMATOR_DURATION_SCALE` 为 0
- **THEN** 融球与边缘光 SHALL 直接呈现终态形态，SHALL NOT 播放过渡动画
- **AND** 视觉效果本身 SHALL NOT 被关闭

#### Scenario: 快速连击状态复用

- **WHEN** 用户对同一节点快速连续按压
- **THEN** spring 状态 SHALL 按节点 id 复用，MUST NOT 重建导致形态跳变

### Requirement: 场层包归属与 RTL

交互场代码 SHALL 位于 `ui/unified/field/`，属 unified 层，MUST NOT import `data.*`（三层 taxonomy）。全部几何 SHALL 基于窗口坐标计算，与 `layoutDirection` 无关，从而天然支持 RTL。

#### Scenario: 场层不依赖 data 层

- **WHEN** 检查 `ui/unified/field/` 下的源文件
- **THEN** MUST NOT 出现 `com.xmankevin.lightspot.data.*` 的 import

#### Scenario: RTL 下几何一致

- **WHEN** 应用切换为 RTL 布局方向
- **THEN** 融球与边缘光的几何 SHALL 仍按窗口坐标正确命中左右邻居

### Requirement: 视觉量化参数一律相对比例并锁区间

融球与边缘光的全部新增视觉量 SHALL 以参与组件**短边**或**光晕峰值**的比例表达，MUST NOT 写死绝对 dp 或绝对 alpha。颈宽 SHALL 落在 `[短边 × 0.18, 短边 × 0.45]`（前者对应刚相切 `t ≈ 0.5`，后者对应完全融合）。受光带峰值 SHALL 为**发光节点自身光晕峰值**的 `0.35 – 0.50` 倍。上述区间 SHALL 由单测断言：下限不得下调、上限不得突破。

#### Scenario: 颈宽随组件尺寸自适应

- **WHEN** 短边 36dp 的 Tag 与短边 48dp 的圆形按钮分别参与融球
- **THEN** 两者颈宽 SHALL 各按自身短边比例计算，而 SHALL NOT 使用同一绝对 dp

#### Scenario: 受光弱于光源

- **WHEN** 受光带渲染完成
- **THEN** 其峰值 SHALL NOT 超过发光节点自身光晕峰值的 0.50 倍
- **AND** SHALL NOT 低于 0.35 倍（否则在亮底上不可见）

#### Scenario: 参数区间由单测锁定

- **WHEN** 检查融球与边缘光的视觉常量
- **THEN** 单测 SHALL 断言颈宽比例区间与受光倍率区间未被改出范围

### Requirement: 交互态参与矩阵

系统 SHALL 按下列矩阵决定各交互态参与哪些效果：按压 / 长按 / 拖拽 SHALL 同时参与融球与邻域边缘光；**预选中态（`isPreviewed`，mem-073）SHALL 只参与邻域边缘光，MUST NOT 参与融球**；禁用态两者皆不参与。松手回弹期颈宽 SHALL 继续由实时间距驱动，随 `animateInteractiveChromeDeform` 的 spring 回弹单调收细至自然断开，MUST NOT 在松手瞬间硬切断。

#### Scenario: 预选中只发边缘光不长颈部

- **WHEN** 用户在底栏 TAB / Rail 上滑动，某 TAB 进入 `isPreviewed` 预高亮
- **THEN** 其左右邻居的朝向侧内缘 SHALL 出现受光带
- **AND** 系统 SHALL NOT 在预选中 TAB 与邻居之间绘制任何颈部几何

#### Scenario: 快速划动不产生颈部闪烁

- **WHEN** 用户在底栏快速划过多个 TAB，每个预选中态仅持续百余毫秒
- **THEN** 全过程 SHALL NOT 出现颈部生成与消失的闪烁
- **AND** 受光带 SHALL 呈沿底栏连续流动的强度变化

#### Scenario: 回弹期颈部随 spring 收回

- **WHEN** 用户松手，节点位移由饱和经 spring 回弹归零
- **THEN** 颈宽 SHALL 随实时间距单调收细直至自然断开
- **AND** MUST NOT 在松手帧直接移除颈部造成硬断

#### Scenario: 长按位移饱和时融球最明显

- **WHEN** 节点处于长按且位移已饱和
- **THEN** 融合强度 SHALL 达该间距下的最大值，受光带 SHALL 达峰值

### Requirement: 多邻居命中时融球只取被推近的最近邻居

邻居查询返回的至多 3 个候选 SHALL 全部用于邻域边缘光，但融球颈部 SHALL 只对其中**因本次位移而间距减小**的子集取排序首位的**一个**邻居生成。排序键 SHALL 为 `approachDelta = 位移前间距 − 位移后间距`，仅取 `approachDelta > 0` 者按降序排列；若全部 `approachDelta ≤ 0`，则 SHALL NOT 生成任何颈部而仅保留边缘光。

#### Scenario: 只与位移方向侧邻居融合

- **WHEN** 某 chip 左右各有一个 8dp 间距的邻居，用户按压使其向右位移
- **THEN** 系统 SHALL 只在该 chip 与**右**侧邻居之间生成颈部
- **AND** 左侧邻居 SHALL 只接收边缘光，MUST NOT 出现颈部

#### Scenario: 等距邻居不跳选

- **WHEN** 左右邻居距离近似相等而位移方向为下
- **THEN** 系统 SHALL 依 `approachDelta` 稳定选出被推近侧
- **AND** MUST NOT 在两个近似等距邻居间反复切换导致颈部闪烁

#### Scenario: 未推近任何邻居时不融

- **WHEN** 位移方向使全部候选邻居的间距均未减小
- **THEN** 系统 SHALL NOT 生成颈部
- **AND** 候选邻居 SHALL 仍按距离与朝向接收边缘光

#### Scenario: 密集 chip 行不连成一片

- **WHEN** 横滑行内 3 个以上 8dp 间距的 Large Tag 中一个被按压
- **THEN** 全场 SHALL 只存在一条颈部
