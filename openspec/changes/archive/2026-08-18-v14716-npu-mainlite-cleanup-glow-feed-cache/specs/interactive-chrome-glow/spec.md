## ADDED Requirements

### Requirement: Press glow rises with vitality without raising peak

按压光晕 MUST 保持改前淡入观感（`1-(1-t)^2.2` + FastOutSlowIn，320ms）。本 change MUST NOT 再改淡入包络或首次手势改走 SDR。系统 MUST NOT 抬峰值、摊宽核 sigma、或关闭按住呼吸（mem-121/123）。HDR 与 SDR MUST 共用同一淡入曲线。改动 MUST 经 `UnifiedInteractiveChrome` / `GlowSoftness` 单内核，MUST NOT 旁路（mem-070）。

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
