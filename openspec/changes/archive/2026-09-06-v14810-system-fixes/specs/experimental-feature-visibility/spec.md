## Purpose

未真实启用功能（阅读洞察、研究简报、问题盒子、关注对象）的可见性门控：仅 debug 构建可见可用，release 隐藏全部入口，直到功能被真实定义并运行。

## ADDED Requirements

### Requirement: 四功能入口仅 debug 可见

阅读洞察、研究简报、问题盒子、关注对象的全部入口——设置 Tab 入口、设置横屏 L2、竖屏 overlay 子页、主题页胶囊、文章菜单项——SHALL 仅在 debug 构建显示；release 构建 SHALL 不渲染这些入口。

#### Scenario: release 无入口

- **WHEN** release 构建用户浏览设置页、主题页与文章菜单
- **THEN** 四个功能的任何入口均不可见

#### Scenario: debug 全入口可见

- **WHEN** debug 构建用户浏览相同位置
- **THEN** 四个功能入口保持现有行为可见可用

### Requirement: 老数据保留

隐藏入口 SHALL NOT 删除或迁移四个功能的既有本地数据；功能后续重新启用时数据仍可用。

#### Scenario: 覆盖安装后数据仍在

- **WHEN** 老用户覆盖安装到隐藏入口的版本
- **THEN** 四个功能的既有 DataStore 数据保持原样
