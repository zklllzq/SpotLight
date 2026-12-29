# global-panel-coordinator

## Purpose

Activity-scoped GlobalPanel data flow: panel content composables receive immutable UI state from `PanelCoordinator` instead of subscribing to `AppContainer` directly.

## Requirements

### Requirement: Activity-scoped panel coordinator

GlobalPanel data subscriptions MUST be owned by an Activity-scoped `PanelCoordinator` (or equivalent ViewModel), not by Composable panel content.

#### Scenario: Info selection panel opens

- **WHEN** the user opens the info selection GlobalPanel
- **THEN** `PanelCoordinator` MUST supply feed items, insight maps, and not-interested filters as immutable UI state to panel content

#### Scenario: Panel content remains pure

- **WHEN** `InfoSelectionPanelContent`, `AiInsightScopePanelContent`, or `HiddenTagsPanelContent` composes
- **THEN** it MUST NOT call `AppContainer` or collect DataStore flows directly

### Requirement: Screen ViewModels emit panel intents only

Screens that open GlobalPanels MUST delegate data loading to `PanelCoordinator` and MUST only emit open/confirm/cancel intents with arguments.

#### Scenario: Home opens info selection

- **WHEN** HomeScreen requests info selection panel
- **THEN** it MUST call coordinator APIs with selection mode parameters and MUST NOT subscribe to `feedRepository.cachedItemsFlow` for panel data

### Requirement: Hidden tags auto-dismiss preserved

When hidden tags become empty after being non-empty, the panel MUST auto-dismiss with equivalent behavior to pre-migration.

#### Scenario: Last hidden tag restored

- **WHEN** the user un-hides the last hidden tag
- **THEN** the hidden tags panel MUST dismiss automatically

### Requirement: AI insight scope panel receives read state from coordinator

When the AI insight scope panel lists feed items, read styling MUST use coordinator-supplied read links consistent with the home feed.

#### Scenario: Open AI insight scope panel

- **WHEN** the user opens the AI insight scope selection panel
- **THEN** items already read on the home feed MUST render with read styling
- **AND** panel content MUST NOT subscribe to read state independently of PanelCoordinator

### Requirement: 统一面板沉浸适配手势导航条

统一面板（GlobalPanel 体系）SHALL 显式处理导航栏 insets：沉浸延伸至手势导航小白条区域或对内容做正确避让，不得把面板底边停在小白条上方形成系统色断层；面板所在 Dialog window 的 edge-to-edge 策略 SHALL 与 Activity 一致。

#### Scenario: 手势导航下面板沉浸

- **WHEN** 手势导航设备打开任意统一面板
- **THEN** 面板背景正确延伸/避让小白条区域，无面板悬在小白条上方的断层

### Requirement: 面板圆角跟随系统曲率

统一面板圆角 SHALL 来自公共屏幕圆角组件：直板机全宽面板四角与屏幕一致；折叠屏大屏/平板上两角与屏幕一致；窄于屏宽的面板底角保持直角（产品已决）。

#### Scenario: 折叠屏大屏上两角对应

- **WHEN** 折叠屏展开态或平板打开面板
- **THEN** 面板上两角曲率与屏幕实际圆角一致

#### Scenario: 窄面板底角直角

- **WHEN** 面板宽度小于屏宽（如平板居中窄面板）
- **THEN** 底角保持直角

### Requirement: Panel stack has one owner

The panel stack (type, payload, dismiss) MUST be owned by the existing panel coordinator ViewModel. `GlobalPanelController` as a second owner MUST be removed. `ui/components` MAY keep only the panel shell and host.

#### Scenario: Opening a panel

- **WHEN** a Screen opens a tag-selection or info-selection panel
- **THEN** the coordinator ViewModel MUST own the stack
- **AND** panel body composables MUST live under `ui/business` and MUST NOT read `AppContainer`
