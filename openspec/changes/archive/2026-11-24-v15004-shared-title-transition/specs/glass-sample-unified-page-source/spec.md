## ADDED Requirements

### Requirement: Menu samples the visible page when a pre-mounted article layer exists

竖屏可以预先挂着文章层，并且 MUST 继续为这层录已有采样源，以便打开和关闭文章时进出场两层都有记录。系统 MUST NOT 为修菜单再新增一层采样源。文章层没有真正盖住当前页面时，筛选菜单及其他菜单 MUST 采到带着当前列表内容的那一页，MUST NOT 采到这层预先挂着、里面没有列表的文章层。文章层正在盖住页面时，菜单 MUST 采这层文章页。横屏没有这层预挂时，菜单 MUST 仍采当前栏里带着内容的那一页。

#### Scenario: Portrait home filter menu while no article is open

- **WHEN** 用户在竖屏资讯列表打开顶栏筛选菜单，且文章没有打开
- **THEN** 菜单的模糊和液态玻璃 MUST 采到资讯列表的内容
- **AND** 系统 MUST NOT 新增采样层

#### Scenario: Portrait menu while the article covers the page

- **WHEN** 文章层正在盖住竖屏页面，用户打开菜单
- **THEN** 菜单 MUST 采到这层文章页，而不是被盖住的列表

#### Scenario: Landscape filter menu

- **WHEN** 用户在横屏打开资讯顶栏筛选菜单
- **THEN** 菜单 MUST 仍采到当前栏里的列表内容
