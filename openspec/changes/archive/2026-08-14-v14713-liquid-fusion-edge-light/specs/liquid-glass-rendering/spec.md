## ADDED Requirements

### Requirement: 融球颈部采样沿用现有角色矩阵

融球颈部区域的背板采样 SHALL 沿用既有 `GlassSampleSession` / `GlassSampleRole` 矩阵，MUST NOT 新增 role 枚举值。颈部角色 SHALL 取融合双方中更外层的那个角色。颈部在语义上属于按钮 / 标签 / chip 级构件，按既有结论属壳层之上的嵌套层，SHALL NOT 挂 DirtyGate；DirtyGate 适用范围 SHALL 仍严格限定为壳层（顶栏条 / 底栏 / Rail / 页级边渐隐主体）（mem-118）。

#### Scenario: 颈部不新增采样角色

- **WHEN** 检查融球实现
- **THEN** `GlassSampleRole` 枚举 SHALL 与本 change 之前一致，MUST NOT 新增成员

#### Scenario: 颈部取更外层角色

- **WHEN** 一个顶栏 chip 与另一个顶栏 chip 融合
- **THEN** 颈部 SHALL 使用两者中更外层节点的采样角色，MUST NOT 各自采样后叠加

#### Scenario: 颈部不挂 DirtyGate

- **WHEN** 颈部渲染发生在壳层之上的 chip / 按钮 / 标签之间
- **THEN** 颈部 SHALL NOT 挂 DirtyGate
- **AND** DirtyGate 的壳层适用边界 SHALL 保持不变

### Requirement: 方案 C 融球经 runtimeShaderEffect 挂载

液态玻璃开启（方案 C）且 API 33+ 时，融球颈部 SHALL 通过在 `liquidGlassBackdropEffect` 的 effects 链末尾条件挂载 metaball `runtimeShaderEffect` 实现。所需 padding SHALL 与既有 blur padding 取最大值，MUST NOT 相加导致采样区膨胀。方案 C 的融球 blur MUST NOT 回落 Haze（mem-003 / mem-092）。

#### Scenario: 方案 C 挂载 metaball 效果

- **WHEN** 液态玻璃开关开、API 33+ 且两节点进入融合
- **THEN** 系统 SHALL 在 backdrop effects 链末尾挂载 metaball `runtimeShaderEffect`

#### Scenario: padding 取最大值

- **WHEN** metaball 效果与既有 blur 同时需要 padding
- **THEN** 最终 padding SHALL 为两者的最大值，MUST NOT 为两者之和

#### Scenario: 方案 C 不回落 Haze

- **WHEN** 方案 C 下渲染融球
- **THEN** blur MUST NOT 走 `hazeEffect` 或回落 Haze 实现

### Requirement: 方案 B 与 API 31-32 融球近似路径

液态玻璃关闭（方案 B）或 API 31–32 时，融球 SHALL 走 Compose `Path` 近似路径（双圆外公切线构造颈部），并与方案 C 共用同一 smooth-min 曲线纯函数以保证形态趋同。该路径 SHALL 保留既有页 Haze，MUST NOT 为实现融球而移除或短路方案 B 的 Haze（mem-076 / `liquid-glass-anr-no-strip-haze`）。

#### Scenario: 方案 B 走 Path 近似

- **WHEN** 液态玻璃开关关且两节点进入融合
- **THEN** 系统 SHALL 用 Compose `Path` 近似构造颈部
- **AND** 形态 SHALL 由与方案 C 相同的 smooth-min 纯函数驱动

#### Scenario: API 31-32 降级近似

- **WHEN** 设备 API 为 31 或 32
- **THEN** 融球 SHALL 走 Path 近似路径，MUST NOT 依赖 AGSL runtime shader

#### Scenario: 不移除方案 B Haze

- **WHEN** 方案 B 下融球实现完成
- **THEN** 既有页 Screen Haze SHALL 保持，MUST NOT 被短路或强制置空

### Requirement: 融球不引入新采样环

融球与桥的采样 SHALL 复用既有 Page / TopBar / MenuSample / Overlay / Card Backdrop CompositionLocal 分离约定，MUST NOT 自采样（读取自身所在层的输出作为输入），MUST NOT 合并 Page 与 Overlay 采样源（mem-093 / mem-095 / mem-099）。

#### Scenario: 无自采样环

- **WHEN** 检查融球采样实现
- **THEN** MUST NOT 出现节点读取自身输出层作为 backdrop 输入的路径

#### Scenario: Page 与 Overlay 源不合并

- **WHEN** 融球发生在 overlay 内组件之间
- **THEN** 采样 SHALL 取 overlay 源，MUST NOT 回落或合并到 page 背后 backdrop
