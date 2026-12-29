## Why

1.5.0.08 要把已经点名的页面和云端接口对齐：摘要卡空内容与收起同高，资讯首页用下拉刷新并留下搜索框，三个栏目改名换图标，横屏飞回时过线藏光晕，播客全页按钮搬家，回顶在到了阈值时稳定出现，联网搜索只走 DeepSeek。现在这些地方和点名的做法对不上。

## What Changes

- 没有生成内容的摘要卡，整张卡高度与「已有内容且收起」一致。
- 资讯首页去掉刷新圆钮，改为在列表顶部下拉刷新，并显示刷新状态条。搜索框留在原处，按少掉一颗钮加宽。不做底岛收拢或其它底岛改动。
- 三个栏目的显示名改为聚光、听见、书房。凡是指这三个栏目的界面文案和命令说明一起改。路由标识仍是 home / podcast / settings。线性和面性图标一起换；没有合适的标准图标就自绘。横屏左栏用同一套栏目，不另画一列。
- 横屏子栏返回、内容往父栏飞时，原子栏上正在显示的控件光晕在越过父子级分割线后隐藏。消散时长保持 640 毫秒，不改短。不新增玻璃层，玻璃不画过分割线。
- 播客全页：分享与语速同一排，间距用组件里已有的间距。语速按钮是语速图标加数值。分享点开统一菜单，分享文本和分享音频仍调用现有功能。右上角更多改为收藏，样式与播客卡片上的收藏一致，全页内默认用系统暗色下的那套样式。「N 秒后自动续播」的文字颜色与右侧播放进度数字相同。
- 资讯列表上划超过现有「回到顶部」阈值时，按钮必须出现。根因是浮动回顶的登记：锚点还没准备好时这次不登记，之后锚点就绪也没有补登记，按钮就一直不出现；切走栏目再回来会拆掉并重新登记，所以又出现。只在锚点从没有变成有的那一次补登记，滚动中不每帧重登。不改阈值，不新增采样层，不新增高动态光晕层。
- **BREAKING**：联网搜索只走 DeepSeek Search/Fetch。博查和 Serper 移除。做成供业务调用的公共方法。Key 用应用里已有的 DeepSeek API Key（用户在云端大模型里设置了就用设置值，否则用内置默认值）。调用后用现有余额查询更新现有余额展示。
- 之后新出现的 Flash 展示名改为「DeepSeek V4.1 Flash」。接口 ID 改为文档推荐的 `deepseek-flash`。已保存的能力档位 `deepseek-v4-flash` 读取时认成 `deepseek-flash`，下次写入用新 ID。已经写进推理历史的名称按当时存下来的原文展示，不改成新名字。`deepseek-v4-pro` 不改。
- 版本号改为 `1.5.0.08` / `15008`。刷新 README 与 UPGRADE。

## Capabilities

### New Capabilities

- `deepseek-cloud-search`: 联网搜索只走 DeepSeek Search/Fetch，移除博查与 Serper，调用后更新现有余额；Flash 展示名与接口 ID 及旧值认读。
- `summary-card-collapsed-height`: 无生成内容的摘要卡与已有内容且收起时一样高。

### Modified Capabilities

- `feed-refresh-visibility`: 资讯首页手动刷新改为下拉，并显示刷新状态条；去掉顶栏刷新钮；搜索框加宽。
- `bottom-capsule-island`: 三个栏目显示名改为聚光、听见、书房，关联文案一起改；线性和面性图标更新。
- `interactive-chrome-glow`: 横屏返回飞过父子级分割线后隐藏控件光晕，时长与玻璃层保持不变。
- `podcast-fullscreen-presentation`: 播客全页分享、语速、收藏的位置和样式，以及自动续播文字颜色。
- `unified-list-scroll`: 资讯列表回到顶部在超过阈值时必须出现，修浮动登记而不是改阈值。
- `app-cli-command-catalog`: 栏目显示名和刷新、播客全页入口的命令说明与新位置一致。

## Impact

- 资讯首页顶栏与列表刷新：`HomeScreenSearchRow.kt`、首页刷新状态、`HomeViewModel.refresh`。
- 摘要卡：`SummaryCard.kt` 的空内容高度与收起高度。
- 底栏栏目：`BottomToolbarTabRow.kt` 及所有指这三个栏目的用户可见文案、命令目录。
- 横屏返回光晕：仍向现有那一层 `HdrGlowOverlayCoordinator` 登记光点；越过分割线后不再送这个点。不新建光晕 Surface，不改消散时长。
- 播客全页：`PodcastFullScreen.kt`、`PodcastFullScreenPlaybackControls.kt`、`PodcastPlaybackProgressLabels.kt`。
- 回顶：`LayerBackdropFloatingChrome.kt` 的 Portal 登记，`UnifiedBackToTop.kt`。
- 云端：`data/remote/websearch/` 删除博查与 Serper；新增 DeepSeek Search/Fetch 公共方法；`DeepSeekModel.kt`；`OnDeviceLlmDataStore` 的 `cloud_model_capability_*`；余额仍走 `LlmSettingsViewModel.queryBalance` 与云端设置页展示。
- 调用方：`SummaryCoordinator`、`AnomalyWebEnricher`，以及 `LlmTaskRouter` 上现有的联网前缀。前缀改为消费公共方法，不把 Search/Fetch 流水线写进 Router。

## 项目记忆合规

- mem-136、mem-300：返回光晕仍按 640 毫秒消散。本变更只在越过分割线后隐藏，不把时长压到约 220 毫秒。
- mem-080、mem-088、mem-303：不新增玻璃层，不用玻璃画过父子级分割线。
- mem-178、mem-139：不改光晕按下判定，不改单帧 16 毫秒上限。
- mem-069、mem-306：栏目改名改在现有底岛三项上。横屏是这套岛转成竖向，不另画一列 TAB，不改岛的拖动、玻璃和光晕尺寸。
- mem-277：回顶显隐与分流提示仍读同一套状态，不各看各的旗标。
- mem-289：搜索框留在原位只加宽，不用筛选行估算高度去顶摘要卡。
- mem-090：下拉刷新接到现有手动刷新，不另做一套会拖到下次冷启动才看见的列表替换。
- mem-293：DeepSeek 云端请求仍用现有整次等待，不按这次搜索单独改短或改长。
- mem-042：不对照 HEAD 回滚。
- mem-003、mem-076、mem-092、mem-118、mem-186、mem-194、mem-198、mem-200：玻璃仍只走方案 C。刷新状态条、分享菜单、语速和收藏不新建 `rememberLayerBackdrop`，不嵌套双采。需要模糊时只复用现有顶栏或页面采样角色。
- mem-193、ADR-34 / 分册 A10：高动态光晕仍是窗口上那一层。本变更不新增第二层，不随开关卸载现有层，不把角标改成页外 portal。
- 提交 `aec0bc55` 的四条主线程优化保持原行为：封面视口预热、列表滚动时收窄重组、速览共用快照、着色器与来源 logo 缓存。本变更不改这些缓存的键、不在滚动每帧读盘或编译着色器、不把可跳过动效改回每帧重组。
- 底岛收拢、光球搜索入口不在这版。用户已写明只做刷新状态条，不做底岛相关变更。
- 删除博查与 Serper 时删掉实现和分支，不留空实现、不留永远走不到的判断。
