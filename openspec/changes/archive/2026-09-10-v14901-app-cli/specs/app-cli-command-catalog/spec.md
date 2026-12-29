## Purpose

把全部用户操作登记成可调用命令：完整手势链、到达判定、空机与开关与打断规则。

## ADDED Requirements

### Requirement: 一条命令等于一次用户手势

每条目录命令 MUST 对应一次用户可做的手势或确认，并打该手势的完整界面链。竖屏底栏切换 MUST 走底栏选中的全链（含收起子页、关闭文章、播放转场），MUST NOT 只改内存里的当前页。横屏 MUST 走侧栏对应链。目录 MUST 写明该命令在竖屏与横屏各走哪条链。

#### Scenario: 禁止只改页码

- **WHEN** 命令要求从首页切到设置
- **THEN** 必须打到与手指点底栏相同的完整链
- **AND** MUST NOT 仅赋值当前页后报到达

#### Scenario: 目录写明横竖两条路

- **WHEN** 查阅底栏或侧栏类命令的目录说明
- **THEN** MUST 分别写明竖屏链与横屏链
- **AND** 缺一条 MUST 视为该命令未登记完成

### Requirement: 到达等于落稳且看得见

「点到了」MUST 同时满足：可配置的落稳等待已过（只允许多等，MUST NOT 缩短产品动效）、当前路由与目标一致、界面观察能看到对应内容。动画是否播完以落稳等待与界面可见为准，不以内部动画对象是否释放为准。

#### Scenario: 页码对了但看不见不算到达

- **WHEN** 内存页码已是目标但界面仍显示上一页或转场未结束
- **THEN** 到达判定 MUST 为未到达
- **AND** 命令栏 MUST 失败或仍在等待，直到落稳或超时

### Requirement: 本版须接完全部用户操作

1.4.9.01 交付 MUST 让全部用户可做操作可经目录调用。实现顺序 MAY 先主路径后其余。验收 MUST 用对照表：每个页面逻辑的用户功能、每个设置子页、底栏、面板、文章菜单，都能在目录找到且能反过来从目录找到实现。缺一条 MUST NOT 宣称本版做完。

#### Scenario: 对照表缺项不能交付

- **WHEN** 某一设置子页或文章菜单项没有对应命令
- **THEN** 双向对照验收 MUST 失败
- **AND** MUST NOT 以「主路径已通」代替本版交付

### Requirement: 滑动必须像手指滑过

列表滑动命令 MUST 走现有列表滑动会话，带惯性与跟手。MUST NOT 用瞬移到某一项冒充滑过。

#### Scenario: 禁止瞬移冒充滑动

- **WHEN** 命令要求向下滑动首页列表
- **THEN** 必须产生与手指滑动同类的会话与位移
- **AND** MUST NOT 只把某一项滚进视口而不经过滑动会话

### Requirement: 关文章与关面板走产品入口

关闭文章 MUST 走产品关闭入口，MUST NOT 用内部收尾函数冒充关闭手势。关闭面板 MUST 走宿主请求关闭，MUST NOT 只改可见旗标。

#### Scenario: 关文章不是内部收尾

- **WHEN** 命令关闭当前文章
- **THEN** MUST 打到产品关闭入口
- **AND** 关完后界面观察 MUST 回到文章下的页面

### Requirement: 空机规则

不需要正文或列表内容的命令（翻页、打开设置、切前后台、读环境）在空机上 MUST 仍可测。需要真实内容的命令在缺少材料时 MUST 失败并写明缺什么。MUST NOT 注入夹具数据，MUST NOT 截断正文换速度，MUST NOT 硬编码来源或标签。

#### Scenario: 空机仍能打开设置

- **WHEN** 设备没有任何资讯缓存
- **THEN** 打开设置类命令 MUST 仍可到达
- **AND** MUST NOT 因此失败

#### Scenario: 没有正文就失败

- **WHEN** 命令要求对一篇文章做摘要但本地没有该篇全文
- **THEN** 命令 MUST 失败并写明缺少全文
- **AND** MUST NOT 用截断摘要或假正文继续跑

### Requirement: 开关关掉回没有这项

用户入口被功能开关或调试可见性关掉时，对应命令 MUST 回「这台没有这项」并写原因。该结果 MUST NOT 记为成功，也 MUST NOT 记为普通执行失败。

#### Scenario: 隐藏入口不装成功

- **WHEN** 某功能入口在本构建不可见
- **THEN** 该功能命令 MUST 返回没有这项
- **AND** MUST NOT 报成功，也 MUST NOT 走隐藏入口强行打开

### Requirement: 人手打断算中断失败

命令执行中若检测到人手点击屏幕或来电占用界面，该条 MUST 记为中断失败。MUST NOT 装成功，MUST NOT 自动接着点下一步。

#### Scenario: 来电后不继续点

- **WHEN** 一条滑动命令进行中来电或用户点了屏幕
- **THEN** 该命令 MUST 中断失败
- **AND** 后续连发命令 MUST 等调用方再发，不得自动续点

### Requirement: 连续两步各记一条

连续两条命令 MUST 各有独立命令编号、到达判定与观察窗。连发时中间 MUST NOT 插入「等人想」的额外等待；落稳等待仍按每条各自配置执行。

#### Scenario: 两步两条记录

- **WHEN** 连发「打开设置」再「打开清理数据」
- **THEN** MUST 产生两条命令记录
- **AND** 第二条 MUST 在第一条落稳后立即开始，不得再等人决策

### Requirement: AI 用当前最新真实缓存

需要内容的 AI 命令 MUST 使用设备上当前最新真实缓存与既有选材规则，并经用户入口入队。MUST NOT 截断正文，MUST NOT 换一套选材。测某一分流时 MUST 先经设置页能力行改选择与档位，再触发；档位 MUST 只允许 0、1、2。

#### Scenario: 先改设置再生成

- **WHEN** 要测某能力走端侧某一档
- **THEN** MUST 先经设置页能力行写入该选择与档位
- **AND** 档位 MUST 为 0 或 1 或 2，其它值 MUST 拒绝

#### Scenario: 禁止截断正文

- **WHEN** 收藏摘要使用一篇超长正文
- **THEN** 送给模型的正文 MUST 为缓存全文
- **AND** MUST NOT 按固定字数截断

### Requirement: 弹窗挡着不得当开文成功

打开文章 MUST 在无产品弹窗挡住要点的卡片时才可报成功。有弹窗挡住时 MUST 失败并写明先关弹窗，MUST NOT 点到被挡住的卡片后报成功。关弹窗 MUST 走 `dialog.dismiss`；确认 MUST 走 `dialog.confirm`。MUST NOT 用清理数据的「确认删除」当通用弹窗夹具。

#### Scenario: 弹窗挡开文算失败

- **WHEN** 屏幕上有产品弹窗挡住要点的资讯卡
- **THEN** 开文命令 MUST 失败并写明有弹窗
- **AND** MUST NOT 报成功

### Requirement: 横竖同一命令编号

横屏 MUST 使用与竖屏相同的命令编号，经侧栏命中层打完整链。MUST NOT 为到面另写一套命令，也 MUST NOT 为到面去赋值路由。

#### Scenario: 横屏仍用同一条切设置

- **WHEN** 横屏要求打开设置
- **THEN** MUST 使用与竖屏相同的命令编号
- **AND** MUST 打到侧栏命中，不得另编横屏专用命令

### Requirement: 连发在本机逐步跑已有命令

连续多步 MUST 由宿主机按目录逐步发已有命令。`--run` MUST 只在本机展开套餐，MUST NOT 打进应用套接字。目录 MUST NOT 增加 `journey.*` 旅程命令。套餐里需要真实文章或图集链接时 MUST 用 `$HIT_ARTICLE` / `$HIT_GALLERY` 从当前命中填入，MUST NOT 写成占位网址。

#### Scenario: 套餐不进套接字

- **WHEN** 调用带场景名的连发套餐
- **THEN** 每一步 MUST 仍是已登记的单条命令
- **AND** `--run` MUST NOT 作为一条套接字命令发给应用
