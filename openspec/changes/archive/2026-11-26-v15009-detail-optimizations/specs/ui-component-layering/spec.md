## ADDED Requirements

### Requirement: 图标从统一表进入页面和业务

页面和业务里正在使用的图标 MUST 改经统一图标表绘制。每个位置 MUST 仍指向原来那张图。页面和业务 MUST NOT 直接引用 Material 图标，也 MUST NOT 在调用处写死图标尺寸字面量。尺寸档和颜色档以现状归纳。实心与线性混用、同义不同图 MUST 逐项点名并登记，MUST NOT 在登记前擅自换成另一张。「全部状态」菜单四项 MUST 仍然没有前置图标。

#### Scenario: 页面不再直接引用材料图标

- **WHEN** 检查页面和业务源码
- **THEN** 这些层 MUST NOT 再直接引用 Material 图标
- **AND** 每个原来的图标位置 MUST 仍画出原来那张图

#### Scenario: 全部状态不加图标

- **WHEN** 用户打开资讯的全部状态菜单
- **THEN** 四项 MUST NOT 出现前置图标
