## ADDED Requirements

### Requirement: 下拉刷新演练被取消后由新一次接过

下拉刷新演练胶囊被下一次触发取消后，MUST 由新一次刷新接过重演。中途取消时 MUST 复位胶囊状态，MUST NOT 一直停在「正在刷新」或半透明卡住。

#### Scenario: 新一次打断旧演练

- **WHEN** 用户或系统在演练未结束时再次触发下拉刷新
- **THEN** 旧演练 MUST 让出
- **AND** 新一次 MUST 接管胶囊状态，界面 MUST NOT 卡住
