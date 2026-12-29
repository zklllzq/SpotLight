## ADDED Requirements

### Requirement: 阅读洞察周期命令编号不变且直切

阅读洞察本周、上周、近 30 天三条命令编号 MUST 保持不变。近 90 天、近半年 MUST 各有一条直切命令。调用后 MUST 直接切到对应周期，MUST NOT 要求先打开组标签右侧菜单。命令成功后观察 MUST 能看到组标签右侧当前档位已换成该周期。若菜单当时开着，命令成功后菜单 MUST 收起。

#### Scenario: 直切本周

- **WHEN** 调用阅读洞察本周命令
- **THEN** 当前周期 MUST 变成本周
- **AND** MUST NOT 先弹出菜单再选

#### Scenario: 观察右侧当前档位

- **WHEN** 周期命令成功
- **THEN** 界面观察 MUST 能读到组标签右侧当前档位等于该命令对应的周期

#### Scenario: 菜单开着时命令切周期

- **WHEN** 组标签右侧菜单已经打开，再调用另一条周期命令
- **THEN** 当前周期 MUST 换成该命令对应的周期
- **AND** 菜单 MUST 收起
- **AND** 右侧 MUST 显示新的当前档位
