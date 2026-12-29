# visible-pane-system-back Specification

## Purpose
系统返回只关闭当前正在看的栏目里最上面的一页。没在看的栏目不得把这次返回用掉。

## Requirements

### Requirement: System back closes only the visible tab

横屏下系统返回 MUST 只关闭当前栏目最上面的子页。其它栏目即使子页还开着，也 MUST NOT 被这次返回关闭。那些栏目自己登记的返回处理在未选中时 MUST 处于关闭。

#### Scenario: Back on the feed tab leaves the other tab open

- **WHEN** 资讯栏目的子栏开着一页，另一个栏目的子栏也开着一页，用户回到资讯栏目并做系统返回
- **THEN** 资讯栏目最上面那一页 MUST 关闭
- **AND** 另一个栏目的子页 MUST 仍然开着

### Requirement: Empty visible tab does not close a hidden tab

当前栏目没有子页时，系统返回 MUST NOT 关闭其它栏目背后开着的子页。返回 MUST 走当前栏目自己的更外一层；没有更外一层就离开当前界面。

#### Scenario: Feed tab has no child page

- **WHEN** 资讯栏目没有子页，设置栏目的子页仍开着，用户在资讯栏目做系统返回
- **THEN** 设置栏目的子页 MUST 保持打开
