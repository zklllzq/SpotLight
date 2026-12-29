# interactive-chrome-glow

## Purpose

统一可交互 chrome 的按压光晕：淡入生命感、导航离场消散时序、HDR/SDR 同源包络。不得为卡顿降 blur/形变。

## Requirements

### Requirement: Press glow rises with vitality without raising peak

按压光晕 MUST 保持改前淡入观感（`1-(1-t)^2.2` + FastOutSlowIn，320ms）。MUST NOT 为修切 TAB 改淡入包络或首次手势改走 SDR。系统 MUST NOT 抬峰值、摊宽核 sigma、或关闭按住呼吸（mem-121/123）。HDR 与 SDR MUST 共用同一淡入曲线。改动 MUST 经 `UnifiedInteractiveChrome` / `GlowSoftness` 单内核，MUST NOT 旁路（mem-070）。

#### Scenario: Press-in duration unchanged

- **WHEN** 用户按下可交互 chrome
- **THEN** 淡入时长 MUST 仍为 320ms
- **AND** 光晕强度 MUST 从约 0 沿包络升到既有峰值，不得高于既有峰值

#### Scenario: Breath remains while held

- **WHEN** 用户按住不放
- **THEN** 呼吸（瓣心距脉冲 + 柔球慢旋）MUST 仍在
- **AND** 系统 MUST NOT 为「生命感」关呼吸或摊核

### Requirement: Navigation waits until glow usually finished

进入下一级页面的点击 MUST 在源 chrome 消散通常结束后再开始页面进入动画。**仅**该离场 chrome 的消散时长 MUST 缩短到通常短于页面进入动画（源按钮/菜单在下级页不存在）。普通点击/按压 MUST 仍用默认 `UnifiedInteractiveChromeGlowReleaseMs`（640），MUST NOT 全局缩短。全部下级导航（设置 L2/L3、ChildPane、文章等）MUST 适用短消散。超时仅作卡死安全网，MUST NOT 作为常规「光晕未散完也进页」路径。系统 MUST NOT 为等光晕关闭 blur/形变（mem-076）。

#### Scenario: Subpage enter after release fade

- **WHEN** 用户点击会进入下级页的 chrome 并松手
- **THEN** 页面进入动画 MUST 在消散通常结束后才开始
- **AND** 消散时长 MUST 短于该路径典型进入动画

#### Scenario: Timeout is safety only

- **WHEN** 消散动画异常未结束超过安全上限
- **THEN** 系统 MAY 仍导航以防卡死
- **AND** 该路径 MUST 视为降级，不得作为默认体验

### Requirement: Island glow updates without Snapshot storm

Island HDR glow MUST register one point on the existing overlay coordinator. Position updates while dragging MUST use `onPointsChanged` and MUST NOT write Snapshot every frame to recompose AndroidView.

#### Scenario: Drag island glow follows finger

- **WHEN** the user drags the island with HDR glow active
- **THEN** the glow MUST track the island without per-frame glowPoints Snapshot recomposition of the overlay view

### Requirement: Capsule and circle press stay on unified chrome

`UnifiedCapsuleButton` and `UnifiedCircleButton` MUST keep the existing unified click/press/drag deform and translation (`unifiedInteractiveChromeOuterTransform`, `AnimateInteractiveChromeDeform`, unified haptic/overlays) in both Solution B and Solution C. Solution C MUST NOT replace that stack with Catalog `LiquidButton` `InteractiveHighlight`. Visible press MUST NOT be stripped or fall back to tint-only.

#### Scenario: Solution C capsule still uses unified press physics

- **WHEN** liquid glass is enabled and the user presses a `UnifiedCapsuleButton`
- **THEN** scale, translation, spring release, and haptic MUST match the existing unified interactive chrome, not Catalog InteractiveHighlight

### Requirement: Light-mode press glow uses the lighter theme blue

In light mode, the HDR/SDR press glow color MUST be the theme tertiary `#4080FF`. Dark mode MUST keep the existing white glow. Edge light, bottom-bar rim, and frosted bar white MUST stay unchanged. Press-in duration MUST stay 320ms and ordinary release MUST stay 640ms. The system MUST NOT strip the glow, blur, or press transform to make the color visible.

#### Scenario: Light press is theme tertiary

- **WHEN** the user presses interactive chrome in light mode
- **THEN** the press glow MUST use `#4080FF`
- **AND** dark mode MUST still use white

#### Scenario: Timing unchanged

- **WHEN** the glow color changes in light mode
- **THEN** press-in MUST still be 320ms
- **AND** ordinary release MUST still be 640ms

### Requirement: Window glow uses the coordinate chain

A glow drawn outside the component tree, and an HDR glass sample slot, MUST map the component into window or root coordinates by walking the layout chain, including each layer transform. They MUST NOT use the cached offset-to-root. A list or pager that places its content at a negative offset to extend under the side rail MUST NOT shift the glow by that rail width.

#### Scenario: Landscape parent cards

- **WHEN** the user presses a control on a podcast card or an AI summary card in the landscape parent pane
- **THEN** the glow sits on that control
- **AND** the same control in portrait, and in the child pane, stays aligned as before

### Requirement: Press motion does not recompose the component

Scale, deform, shadow height, and a host's fade alpha MUST be read in the layer or draw phase. A press, a drag, a menu open, or a dialog open MUST NOT recompose the component's content on every animation frame. Springs, scale floors, deform curves, and glass parameters MUST stay as they are.

#### Scenario: Drag a large control

- **WHEN** the user presses and drags a large unified control
- **THEN** the control deforms and moves with the finger
- **AND** its content is not recomposed on every frame of that motion

### Requirement: 选中描边已撤回

可交互标签 MUST NOT 为这次焕新另加选中描边或选中光环。按下和松手 MUST NOT 额外出现光环。现有按压光晕的淡入、峰值和形变 MUST 保持不变。系统 MUST NOT 新增点击光环或松手光环。

#### Scenario: 选中后

- **WHEN** 标签处于选中
- **THEN** 外观 MUST 与这次焕新之前的选中态相同
- **AND** 用户松手后 MUST NOT 再播放一次点击光环或松手光环

#### Scenario: 按压

- **WHEN** 用户按下或松开标签
- **THEN** 按压形变 MUST 与改动前相同

### Requirement: Dismiss buttons release glow faster and still show it

点弹窗上的按钮让弹窗消失、点面板上的按钮让面板收起时，该按钮的光晕 MUST 使用现成的离开更快一档，并且在收起过程中仍能看见它散完。按钮 MUST NOT 在光晕还没开始散时就被拆掉。关弹窗和收面板 MUST NOT 为了等光晕散完而推迟。点子页返回时，返回按钮的光晕 MUST 仍按平时的 640 毫秒消散，并沉在父栏下面，MUST NOT 被压到大约 220 毫秒。平时随便点一下、并不因此收起页面的光晕，时长 MUST 保持原样。系统 MUST NOT 为了加快而关掉模糊或按压形变。

#### Scenario: Back glow stays the ordinary duration and sits under the parent

- **WHEN** 用户点子页返回按钮，子页开始收起
- **THEN** 返回按钮的光晕 MUST 仍按 640 毫秒消散
- **AND** 这团光晕 MUST 沉在父栏下面

#### Scenario: Dialog dismiss glow is faster

- **WHEN** 用户点弹窗上的按钮，弹窗因此消失
- **THEN** 该按钮的光晕 MUST 比平时点击更快散完
- **AND** 弹窗开始消失时这团光晕 MUST 仍能看见

#### Scenario: Panel dismiss glow is faster

- **WHEN** 用户点面板上的按钮，面板因此收起
- **THEN** 该按钮的光晕 MUST 比平时点击更快散完
- **AND** 面板开始收起时这团光晕 MUST 仍能看见

#### Scenario: Ordinary tap stays the same

- **WHEN** 用户只是点一下按钮，页面、弹窗和面板都不因此收起
- **THEN** 光晕消散时长 MUST 与改动前相同

### Requirement: 飞回越过分割线后隐藏控件光晕

横屏子栏返回、内容往父栏飞回时，原子栏上正在显示的控件光晕在越过父子级分割线之后 MUST 隐藏。隐藏的做法是不再向现有那一层高动态光晕登记这个光点。系统 MUST NOT 新建第二层光晕或新的 Surface。光晕消散时长 MUST 仍为 640 毫秒，MUST NOT 为了藏起而改短，也 MUST NOT 缩小光晕半径或亮度。系统 MUST NOT 为此新增玻璃层，也 MUST NOT 把玻璃画过父子级分割线。还没越过分割线时，这团光晕 MUST 仍按现有方式可见。

#### Scenario: 越过分割线后看不见光晕

- **WHEN** 子栏正在飞回父栏，并且该控件的光晕已经越过父子级分割线
- **THEN** 这团光晕 MUST 不再画在分割线的父栏一侧

#### Scenario: 时长不变

- **WHEN** 用户从子栏返回
- **THEN** 返回光晕的消散时长 MUST 仍为 640 毫秒
