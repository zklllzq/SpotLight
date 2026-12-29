# app-cli-command-catalog Specification

## Purpose
把全部用户操作登记成可调用命令：完整手势链、到达判定、空机与开关与打断规则。

## Requirements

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

### Requirement: AI list mode and manual rerun are catalogued gestures

The home AI-mode toggle and the AI-mode manual rerun control MUST each have a catalog command with a portrait chain and a landscape chain. Mode MUST hit the circular home filter-row toggle. Rerun MUST hit the inference-history card control, not a home filter-row pill. Both MUST hit the real on-screen control. A switch command MUST move only toward the requested mode and MUST NOT flip off then on when already there. The removed inbox-triage card MUST NOT leave a zombie command.

#### Scenario: Toggle already in AI mode

- **WHEN** the home list is already in AI mode and the mode command asks for AI mode
- **THEN** the adapter MUST NOT first switch back to the ordinary list
- **AND** the command MUST report already-there or success without a fake off-on cycle

#### Scenario: Old card command is gone or retargeted

- **WHEN** the inbox triage card is removed
- **THEN** a command that still points only at that card MUST NOT remain registered
- **AND** manual rerun MUST be reachable from a live hit on the new control

### Requirement: Cluster cards open via existing article hits

Opening an AI-mode feed card or anomaly evidence MUST use the existing article-open command with a link taken from `article.card.` hits. Heap titles MUST NOT be registered as article-open targets. Title hits MUST open the heap index panel. Choosing a panel row MUST close the panel and jump via the existing home list scroll session. The adapter MUST NOT call `scrollToItem`. Follow and anomaly mark-read MUST each have a catalog command with portrait and landscape chains. Anomaly ignore MUST NOT remain registered.

#### Scenario: Title has no article-open hit

- **WHEN** the observer lists hits on an AI-mode home list
- **THEN** heap titles MUST NOT appear as article-open hits
- **AND** each visible AI-mode feed card that can open MUST expose an `article.card.` hit

#### Scenario: Title hit opens the index panel

- **WHEN** a heap-title command runs
- **THEN** the heap index panel MUST open
- **AND** the adapter MUST NOT open an article

#### Scenario: Panel row jumps with the list scroll session

- **WHEN** a panel-row jump command runs
- **THEN** the panel MUST close
- **AND** the list MUST move using the existing home list scroll session
- **AND** the adapter MUST NOT call `scrollToItem`

#### Scenario: Follow and anomaly actions are catalogued

- **WHEN** the catalog is validated after this change
- **THEN** follow and anomaly mark-read MUST each have a live hit and both orientation chains
- **AND** none of those commands MAY remain as zombies pointing at removed chrome
- **AND** `home.anomaly.ignore` and `home.anomaly.dismiss` MUST NOT remain registered

### Requirement: Heap more and title hits have no empty anomaly aliases

Opening the topic L2 MUST use `home.heap.more`. Heap titles MUST use `home.heap.title` only. `home.anomaly.open` and `home.anomaly.expand` MUST NOT remain registered as empty aliases on the same title. Observer hits used to pick `$HIT_ARTICLE` MUST be on-screen only (cap 80) and MUST NOT include off-screen heap rows.

#### Scenario: Empty anomaly open is gone

- **WHEN** the catalog is validated after this change
- **THEN** `home.anomaly.open` and `home.anomaly.expand` MUST NOT be registered
- **AND** tapping a heap title MUST only expose `home.heap.title`

#### Scenario: Off-screen rows are not article hits

- **WHEN** an AI-mode heap has rows below the viewport
- **THEN** `$HIT_ARTICLE` MUST NOT be filled from those off-screen rows

### Requirement: Commands read owner state

Commands that switch tabs, open or close articles, or close panels MUST drive the same owner APIs as the finger. Adapters MUST NOT assign selected tab, open subpage, or scroll-to-item as a shortcut.

#### Scenario: Close article uses product close

- **WHEN** a command closes an article
- **THEN** it MUST go through the article session owner's close path
- **AND** MUST NOT only clear a local overlay flag

### Requirement: Tappable hits avoid chrome occlusion

A list-card tap MUST use the chrome-clipped tappable box, not the raw registered box. Overlay chrome such as article close and article menu MUST NOT be clipped by the underlying home top bar. A hit id appearing in the on-screen hit list MUST NOT be treated as tappable when the remaining height is below the tap floor.

#### Scenario: Card under the top bar is not tapped on chrome

- **WHEN** the first feed card sits under the home top bar
- **THEN** open-article MUST tap the remaining tappable region or report missing content
- **AND** MUST NOT press the top-bar chrome as if it were the card

#### Scenario: Overlay close stays tappable

- **WHEN** an article is open in the portrait overlay
- **THEN** close-article MUST still find a tappable article-close hit
- **AND** MUST NOT treat the home top-bar occlusion as covering that overlay button

### Requirement: Heap merge, ignore, and debug heap commands are catalogued

User-visible 合并, 合并到这里, 取消合并, 忽略, 取消忽略, and Debug AI-heap inject actions MUST exist in the command catalog with both portrait and landscape chains. Former `debug.anomaly` catalog names MUST be replaced by heap-debug names (aliases MAY remain one version). Adapters MUST NOT assign `selectedTab`, `openSubPage`, or list `scrollToItem`.

#### Scenario: Merge has portrait and landscape chains

- **WHEN** the catalog is checked for heap merge
- **THEN** a command MUST exist for opening merge from an ordinary heap
- **AND** it MUST document the portrait chain and the landscape chain
- **AND** both chains MUST finish on the heap catalog panel

### Requirement: 命令说明跟随这次的入口

命令目录里三个栏目的用户可见说明 MUST 使用聚光、听见、书房。资讯首页刷新命令 MUST 描述下拉刷新，MUST NOT 再描述一颗刷新钮。播客全页分享文本、分享音频和语速的命令 MUST 仍能点到搬家之后的入口。收藏命令 MUST 指向全页右上角的收藏按钮。

#### Scenario: 刷新命令对得上下拉

- **WHEN** 命令目录列出资讯首页刷新
- **THEN** 说明 MUST 是下拉刷新
- **AND** MUST NOT 要求点击已删除的刷新钮

### Requirement: 调试命令先读屏再点可点区域

调试包 MUST 能按当前屏上的文字、含义或编号，选中唯一可点的节点，并用该节点当时露出来的可点区域按下。调用方 MUST NOT 传入坐标。零条匹配 MUST 报缺内容。多条匹配 MUST 失败并列出候选的文字、含义、编号和矩形。点按 MUST NOT 用截图像素计算按下位置。目录里原有命令 MUST 保留。每条目录命令 MUST 恰好属于控件、视口甩滑、无按钮钩子、系统、握手之一。每条控件命令 MUST 声明手势前置条件。下拉刷新在列表未到顶时 MUST 先回到顶部再下拉，并以刷新状态变化为成功。需要先滑开才出现的按钮 MUST 先向能露出它的方向滑。确认框没开时 MUST NOT 把确认报成成功。打开正文图 MUST NOT 先点列表第一张卡片。

#### Scenario: 按屏上的字点到唯一目标

- **WHEN** 当前屏上只有一个可点节点含有调用方给出的文字
- **THEN** 系统 MUST 按下该节点当时露出来的可点区域
- **AND** MUST NOT 要求调用方提供坐标

#### Scenario: 多个相同文字

- **WHEN** 当前屏上有多个可点节点含有相同文字
- **THEN** 系统 MUST 失败
- **AND** MUST 列出这些候选的文字、含义、编号和矩形

#### Scenario: 旧路径不留空分支

- **WHEN** 检查刷新、滑开按钮和打开正文图的实现
- **THEN** 被替换的旧路径 MUST 已经删除
- **AND** MUST NOT 留下永远走不到的分支或空条件

#### Scenario: 列表未到顶时刷新

- **WHEN** 资讯列表不在顶部，调试包发出刷新
- **THEN** 系统 MUST 先回到列表顶部再下拉
- **AND** MUST NOT 在刷新状态没有变化时把这次算作成功

### Requirement: Model Zip import surface label stays catalog-synced

When the settings import control label for on-device model Zip packages changes, the CLI product surface label for the matching settings command MUST use the same user-facing wording. Command ids MUST NOT change.

#### Scenario: Import label sync

- **WHEN** the Model slot import button label names importing a model Zip package
- **THEN** the corresponding CLI surface label MUST match that wording
- **AND** the command id MUST remain unchanged

### Requirement: 阅读洞察独立页命令删除，我的习惯命令保留

系统 MUST 删除打开阅读洞察独立页的命令。打开「我的习惯」的命令 MUST 保留。用户已书面同意从命令清单拿掉阅读洞察相关命令并改基线。

#### Scenario: 旧洞察命令不再存在

- **WHEN** 查阅命令目录
- **THEN** MUST NOT 再出现打开阅读洞察独立页的命令
- **AND** 打开我的习惯的命令 MUST 仍在

#### Scenario: 旧入口当作没有这项

- **WHEN** 旧入口、旧命令或旧链接再打到阅读洞察独立页
- **THEN** MUST 当作没有这项
- **AND** MUST NOT 转到我的习惯页

### Requirement: 书房顶栏与习惯摘要卡可被命令观察

书房主列表出现统一顶栏后，命令观察 MUST 能读到标题「书房」和使用时长副标题。画像或洞察生成后，书房第一项摘要卡 MUST 能被命令点开进入我的习惯。

#### Scenario: 观察书房顶栏

- **WHEN** 命令观察书房主列表
- **THEN** MUST 能读到标题「书房」和使用时长副标题

#### Scenario: 点开书房摘要卡进入我的习惯

- **WHEN** 书房第一项已换成摘要卡，命令点开这张卡
- **THEN** MUST 进入我的习惯页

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
