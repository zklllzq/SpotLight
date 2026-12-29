## ADDED Requirements

### Requirement: 交互场层归属三层 taxonomy

交互场（`InteractiveFieldNode` / `InteractiveFieldRegistry` / `FieldNeighborIndex` / `InteractiveFusionGeometry` / `LocalInteractiveFieldRegistry`）SHALL 位于 `com.xmankevin.lightspot.ui.unified.field`，属 unified 层，MUST NOT import `com.xmankevin.lightspot.data.*`。场的注入 SHALL 由 Window 根（Activity 级 Composable 与 `UnifiedPanel` 体系）负责，业务层与 Screen 层 MUST NOT 自建第二份注册表实例。

#### Scenario: 场层不依赖 data 层

- **WHEN** 检查 `ui/unified/field/` 下全部源文件
- **THEN** MUST NOT 出现 `com.xmankevin.lightspot.data.*` import

#### Scenario: 注册表仅由 Window 根注入

- **WHEN** 检查注册表实例化位置
- **THEN** 实例化 SHALL 仅出现在 Window 根注入点
- **AND** Screen 层与 business 层 MUST NOT 自建实例

### Requirement: 融球颈部寄生按压层不新建 z-band

融球颈部 SHALL 由被按压节点在其自身绘制层内向邻居方向越界绘制，该层已按既有 z-band 契约处于 `UnifiedInteractiveChromeElevatedZIndex=95`。邻居侧的受光带 SHALL 由邻居自身在其自身层内绘制且不越界。系统 MUST NOT 为融球新增介于两节点之间的中间 z-band，MUST NOT 修改既有 z-band 数值序列。

#### Scenario: 颈部随按压层抬升

- **WHEN** 一个 `UnifiedTag` 被按压并与邻居融合
- **THEN** 颈部 SHALL 渲染于该 Tag 的抬升层（z=95），高于当前显示区内相邻组件（mem-084）

#### Scenario: 不新增中间层级

- **WHEN** 检查 z-band 契约
- **THEN** 既有序列（content 0 → … → menu 94 → press-elevate 95 → dialog 96 → orientation-freeze 100）SHALL 保持不变
- **AND** MUST NOT 出现为融球新增的中间 band

#### Scenario: 受光带不越界

- **WHEN** 邻居接受来自被按压节点的边缘光
- **THEN** 受光带 SHALL 完全位于邻居自身轮廓内，MUST NOT 越出其绘制层

### Requirement: 越界绘制手段白名单

融球与边缘光造成的越界绘制 SHALL 仅通过 `clip = false`、z 抬升（elevate）、上层遮罩渐隐三类手段实现。系统 MUST NOT 通过修改 padding / margin / contentPadding / 行高 / `Spacer` / `heightIn` 为越界腾出空间（mem-004），MUST NOT 让可交互 `UnifiedTag` 回退到 `InteractiveChipPressPopup` 双图层体系（mem-079）。

#### Scenario: 仅用白名单手段

- **WHEN** 横滑 chip 行内的 Tag 融球产生越界绘制
- **THEN** 实现 SHALL 使用 `clip = false` 与 z 抬升
- **AND** MUST NOT 调整该行的任何内边距或行高

#### Scenario: Tag 不回退 Popup

- **WHEN** 检查可交互 `UnifiedTag` 的实现路径
- **THEN** SHALL 仍走 `UnifiedInteractiveChromeHost` 统一 chrome
- **AND** MUST NOT 挂载 `InteractiveChipPressPopup`

#### Scenario: 边距冻结值断言

- **WHEN** 融球与边缘光实现完成
- **THEN** 单测 SHALL 断言边距铁律冻结常量（16dp / 8dp / 6dp / 40dp / 10dp 等）保持原值
