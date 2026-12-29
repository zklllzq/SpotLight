# podcast-fullscreen-presentation Specification

## Purpose
TBD - created by archiving change v14907-detail-optimizations. Update Purpose after archive.

## Requirements

### Requirement: Collapse stays visible as long as expand

播客全页从迷你播放器展开、再收回到这一颗时，眼睛能看到的整段收起 MUST 与整段展开一样长，两边都是 700 毫秒。收起 MUST 使用与展开同一条曲线，MUST NOT 把展开曲线倒放。收起 MUST NOT 先把内容淡没，让整段看起来更短。系统 MUST NOT 在这段共享时长结束前把页面内容卸掉。从卡片打开再收回的路径 MUST NOT 套上溶成迷你播放器的图标和玻璃。其它不从这一颗长出的收起，MUST 保持各自现有的时长。

#### Scenario: Exit is not visibly shorter

- **WHEN** 用户从迷你播放器打开播客全页，再把它收回到这一颗
- **THEN** 看得见的收起 MUST 与看得见的展开一样长
- **AND** 内容 MUST NOT 在收起前半段就淡没

### Requirement: Non-highlighted transcript lines are blurred

Lines that are not the highlighted spoken line MUST be gaussian-blurred enough that the blur is visible, while the glyphs MUST stay recognizable as text. The highlighted line MUST stay sharp. Switching highlight MUST animate the blur in and out together with the existing highlight change. The spec MUST NOT freeze a pixel radius. The system MUST NOT use Haze and MUST NOT remove Backdrop or press transforms to pay for the blur.

#### Scenario: Current line is sharp

- **WHEN** a transcript line is the highlighted line
- **THEN** that line MUST NOT be blurred
- **AND** the other lines MUST look blurred and still be recognizable as text

#### Scenario: Blur eases with the highlight

- **WHEN** the highlight moves to another line
- **THEN** blur on the old line MUST appear gradually
- **AND** blur on the new line MUST clear gradually

### Requirement: Full-screen background is a moving color field under a blur

The podcast full screen MUST show a moving color field behind the title, transcript, and controls. Article podcasts with a cover MUST derive that field from the article cover. Daily and topic podcasts, and article podcasts without a usable cover, MUST use one of several built-in multi-color sets. A given episode MUST keep the same set across later opens in this install. The color field MUST be inside the existing page sample, and a gaussian blur using that existing sample MUST sit above the colors and below the text so the text stays readable. Title, transcript, and controls MUST sit outside that sample. The transcript's top and bottom fades MUST reveal the blurred background the same way the unified panel fades reveal its plate, and MUST NOT paint a solid page-color band. The system MUST NOT add another sample-recording layer. The system MUST NOT use Haze, MUST NOT turn the glass into a flat tint, and MUST NOT remove press transforms to pay for this background.

#### Scenario: Article with a cover

- **WHEN** the user opens an article podcast that has a cover image
- **THEN** the full-screen background colors move and come from that cover
- **AND** a blur sits above those colors so the text can be read

#### Scenario: No cover uses a built-in set

- **WHEN** the user opens a daily podcast, a topic podcast, or an article podcast whose cover cannot be used
- **THEN** the background uses one built-in multi-color set
- **AND** opening that same episode again shows the same set

#### Scenario: No new sample layer

- **WHEN** the full-screen background and its blur are shown
- **THEN** they reuse the sample layer the page already records
- **AND** the screen does not start a second sample recording for this background

#### Scenario: Background edges keep moving and stay inside the page

- **WHEN** the full-screen background is shown, including in the landscape parent-child layout
- **THEN** the blur at the page edges shows the same moving colors as the middle, not a fixed rim color or a dark ring
- **AND** no background color is drawn past the page into the other pane or the side rail

### Requirement: Previous and next follow the episode on screen

Previous and next on the podcast full screen MUST move relative to the episode currently shown. When the player holds that episode, the player MUST switch tracks as before. When the player holds a different episode or nothing, the full screen MUST switch to the adjacent episode without changing the player, and pressing play MUST play the episode now shown. The switched episode MUST be written to the single shell-owned expanded-podcast state, so it survives switching between portrait and landscape.

#### Scenario: Skip while another episode is loaded

- **WHEN** the player holds episode A (paused or idle) and the full screen shows episode B
- **AND** the user taps next
- **THEN** the full screen shows the episode after B and the player still holds A
- **AND** pressing play plays the episode now shown

#### Scenario: Rotation after skipping

- **WHEN** the user skipped to another episode without playing and then rotates the device
- **THEN** the full screen still shows the episode the user skipped to

### Requirement: Covered tabs stop drawing while the portrait full screen is up

After the portrait podcast full screen has finished sliding in, the tab layers it completely covers MUST skip drawing. The system MUST keep those layers composed and MUST NOT unload them. Drawing MUST resume in the same frame the full screen starts to close. While an article, a panel, or a dialog is recording a frozen snapshot of the home, the covered tabs MUST keep drawing so that snapshot is not empty.

#### Scenario: Press on the full screen

- **WHEN** the portrait podcast full screen is fully open and the user presses a control
- **THEN** the covered podcast list is not drawn on that frame
- **AND** closing the full screen shows the list again without remounting it

#### Scenario: Snapshot still records the home

- **WHEN** an article, a panel, or a dialog opens while the portrait podcast full screen is up
- **THEN** the home snapshot records the tabs, not an empty page

### Requirement: 字幕段落复用资讯卡片列表的位移和形变

全屏播放页里，字幕段落的位移和大小形变 MUST 使用资讯首页资讯卡片列表的同一套列表动画。MUST NOT 为这段动画关掉按压形变或把玻璃改成纯色。

#### Scenario: 字幕换段时使用列表动画

- **WHEN** 播放进行到下一段字幕
- **THEN** 段落的位移和大小变化 MUST 与资讯卡片列表的列表动画一致

### Requirement: 流动背景随播放暂停

播客暂停或停止时，全屏彩色流动背景的流动 MUST 暂停。播客恢复播放时，流动 MUST 恢复。

#### Scenario: 暂停时背景停止流动

- **WHEN** 用户暂停或停止正在全屏播放的播客
- **THEN** 彩色背景 MUST 停止流动

#### Scenario: 播放时背景恢复流动

- **WHEN** 用户从暂停恢复播放
- **THEN** 彩色背景 MUST 再次流动

### Requirement: 未播放进度为白色

全屏播放进度条里，还没播放到的那一段 MUST 使用白色。已播放的那一段保持现有强调色。

#### Scenario: 未播放段不是灰色

- **WHEN** 用户查看全屏播放进度条
- **THEN** 未播放段 MUST 呈现白色

### Requirement: 全屏不提供顶栏下拉跟手收起

全屏播放页 MUST NOT 在按住顶栏下拉时跟手收起。收起 MUST 仍由顶栏收起按钮完成。字幕正文的滚动 MUST NOT 把全屏页收起。

#### Scenario: 下拉顶栏不收起

- **WHEN** 用户按住全屏顶栏并向下拖
- **THEN** 全屏页 MUST 保持打开

#### Scenario: 收起按钮仍可用

- **WHEN** 用户点击顶栏收起
- **THEN** 全屏页 MUST 收起

### Requirement: 非播放字幕降低模糊

未处于播放状态的字幕段落 MUST 降低模糊程度，使用户仍能读清大意，同时与正在播放的清晰段落区分开。正在播放的段落 MUST 保持不模糊。MUST NOT 使用已移除的另一种模糊方案，也 MUST NOT 拆掉按压形变。

#### Scenario: 非播放段比现在更清楚

- **WHEN** 全屏正在播放某一段字幕
- **THEN** 其它段落 MUST 比当前过重的模糊更清楚
- **AND** 正在播放的段落 MUST 不模糊

### Requirement: 当前段已播报的字变成主题色

此版本之后新生成、并且生成时拿到了每个字时间的播客，在当前高亮段里，已经播报到的字 MUST 从原来的高亮色变成字幕主题色，尚未播报的字保持原来的高亮色；变色边界 MUST 跟随当前音频位置前进，像这一段的播报进度。拿不到字时间的播客，以及此版本之前生成的播客，MUST 保持 1.4.9.08 的整段高亮表现，MUST NOT 用估算进度做逐字变色。

#### Scenario: 已播报部分变主题色

- **WHEN** 用户播放一篇带字时间的新播客
- **THEN** 当前段里已经播报的字 MUST 显示字幕主题色
- **AND** 还没播报的字 MUST 保持原来的高亮色
- **AND** 两者分界 MUST 与当前音频位置一致

#### Scenario: 没有字时间维持原样

- **WHEN** 一篇播客没有字时间，或在此版本之前生成
- **THEN** 当前段 MUST 与 1.4.9.08 一样整段高亮
- **AND** MUST NOT 出现逐字变色

### Requirement: Mini-player opens the full player from the bead

长按迷你播放器 MUST 打开现有全页播放器，并从这一颗长出。单击 MUST NOT 打开全页。手机 MUST 长成整屏，底岛收起。横屏 MUST 长进右栏。MUST NOT 新增从全页往下拖收回。收起 MUST 仍只走现有的收起按钮。长出过程中，被盖住的页面 MUST 保持可见，并与其它被盖住的页面一样缩小、压暗，MUST NOT 先变成空白。全页长满之后，背后 MUST NOT 再透出来。

#### Scenario: Long press the phone bead

- **WHEN** 用户长按手机底岛左边的迷你播放器，且没有形成拖拽
- **THEN** 全页播放器 MUST 从这一颗长成整屏
- **AND** 全页 MUST NOT 因向下拖动而收起

#### Scenario: Tap the phone bead

- **WHEN** 用户单击手机底岛左边的迷你播放器
- **THEN** 全页播放器 MUST NOT 打开

#### Scenario: Tap the landscape bead

- **WHEN** 用户单击横屏光轨上的迷你播放器
- **THEN** 全页播放器 MUST NOT 打开

#### Scenario: Tap does not open the full player

- **WHEN** 用户单击迷你播放器
- **THEN** 全页播放器 MUST NOT 打开

#### Scenario: Page behind stays visible while the full player grows

- **WHEN** 用户长按迷你播放器，全页还在从这一颗长出
- **THEN** 背后的页面 MUST 仍然可见，并缩小、压暗
- **AND** 背后 MUST NOT 先变成空白

#### Scenario: Long press the landscape bead

- **WHEN** 用户长按横屏光轨上的迷你播放器，且没有形成拖拽
- **THEN** 全页播放器 MUST 从这一颗长进右栏
- **AND** 全页 MUST NOT 因向下拖动而收起

### Requirement: 播客全页分享与语速同一排，右上角是收藏

播客全页的分享按钮 MUST 与语速按钮在同一排，间距 MUST 使用组件规范里已有的间距。语速按钮 MUST 显示语速图标和当前语速值。点分享 MUST 打开统一菜单，菜单含分享文本和分享音频，两项 MUST 调用现有分享功能。右上角 MUST NOT 再是更多按钮，MUST 改为与播客卡片相同的收藏按钮，全页内默认使用系统暗色模式下的那套样式。分享菜单、语速和收藏 MUST NOT 新建采样层。

#### Scenario: 分享菜单仍走现有功能

- **WHEN** 用户在播客全页点分享，再点分享文本或分享音频
- **THEN** 系统 MUST 调用现在的分享文本或分享音频

#### Scenario: 右上角是收藏

- **WHEN** 用户查看播客全页右上角
- **THEN** 那里 MUST 是收藏按钮
- **AND** MUST NOT 是更多按钮

### Requirement: 自动续播文字与进度数字同色

播客全页在倒计时显示「N 秒后自动续播」时，这段文字的颜色 MUST 与右侧代表播放进度的数字颜色相同。

#### Scenario: 倒计时文字不是另一套颜色

- **WHEN** 播客全页正在显示自动续播倒计时
- **THEN** 倒计时文字颜色 MUST 等于右侧进度数字的颜色
