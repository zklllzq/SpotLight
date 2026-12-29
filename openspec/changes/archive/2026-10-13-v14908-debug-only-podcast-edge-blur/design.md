---
surface: android-native
req-deliver-change: v14908-debug-only-podcast-edge-blur
version-bump-authorized: true
visual-preview-enabled: false
---

## Context

见 `proposal.md` 的 Why。现网：正式包仍画出未完成的能力行和主题卡；播客全屏是纯色，封面不进全屏；只有顶栏和侧栏对边缘模糊做了栏内镜像；退后台会无条件挂上 1 像素悬浮窗；推理前台服务会在车道为空时用「推理任务进行中」占位。

## Goals / Non-Goals

**Goals:**

- 正式包按已有调试可见开关藏入口，调试包保留。
- 播客全屏的颜色在已有采样内容里流动，模糊复用该采样，同一集配色固定。
- 统一玻璃在屏缘和横屏分栏线旁的模糊，用本栏内像素补足。
- 全空收悬浮窗；等缓存或仍有预向量化余量时留窗。
- 空的「推理任务进行中」不再出现；仅预向量化时文案写明预向量化。

**Non-Goals:**

- 不删生成代码，不关这些能力的默认运行。
- 不新加采样录制层，不把玻璃画过父子级分割线。
- 不改芯片边距、弹窗宽度、底栏岛、HDR 角标。
- 视觉预览是否出图尚未拍板，本文件不假定要出图。

## Decisions

1. 可见性继续用现有「仅调试包」开关，不另做第二套开关。整行隐藏包含读后回顾，因为用户要求整行都藏。
2. 播客颜色：文章封面能用就从封面取色；不能用，或每日/话题，从内置多套配色里选一套，并按这一集记下来。再次打开同一集不重抽。
3. 彩色层画在全屏已有列表采样所录的内容里，模糊读这一层。字幕和控制区挪到同一页已有的浮层槽（采样层外），玻璃夹在彩色和文字中间。不调用新的采样录制。字幕上下渐隐走统一面板那条「内容淡出、露出底下背景」的做法（面板在浮层宿主上用的那条），不再铺一条页面纯色挡带。
4. 边缘模糊：不把同一张采样图多画几次。仍用现有那一次录制。模糊核会探出采样源的地方，用和顶栏状态栏垫条相同的办法，在这一次录制的内容里加一条本栏自己的不透明边（不新开录制层、不画进另一栏）。顶栏和侧栏继续用现有的栏内镜像。禁止水平延伸跨过分割线。
5. 悬浮窗：`已武装` 单独不再等于必须显示。显示条件是「还有预向量化余量」或「资讯缓存未就绪、预向量化还没开始」。两者都没有、且没有推理任务时收窗。「AI 搜索」关掉或向量模型没部署，算预向量化不会跑，同样收窗。退后台仍武装保活旗标。
6. 通知：没有可见车道时不 `startForeground` 占位句。仅预向量化时，通知文案来自预向量化进度，不使用「推理任务进行中」。

备选过的做法：把玻璃画过分割线（已禁止）；每次打开重抽配色（用户定为同一集固定）；缓存未就绪也收窗（用户定为窗先留着）；边缘处把采样图多画几次来镜像（用户要求改掉，改为一次录制内的不透明边）。

## Risks / Trade-offs

- [藏整行后读后回顾在正式包没有开关] → 按用户决定接受；数据与生成仍留着。
- [等缓存时窗仍在，和「完全没任务却看到窗」的体感接近] → 缓存就绪且确认没活之后必须收窗，并用测试锁住这两种状态。
- [封面取色增加全屏首帧工作] → 取色失败走内置配色，不阻塞进入全屏。
- [不透明边补的是本栏底色，不是内容像素] → 边缘不再混进透明，但也不会把栏内画面镜像过去。这是为了不加绘制次数。

## Migration Plan

覆盖安装不迁移、不删主题洞察数据。版本号在实现阶段按已授权的 `1.4.9.08` / `14908` 写入。不需要数据升级步骤。

## Open Questions

无。会改变规格或任务拆分的问题都已拍板。出不出效果图留到本关决策，不在这里猜。

## 项目记忆合规

- mem-080 / mem-088：决策 4 不越线。
- mem-003 / mem-076：不引入另一套模糊，不降玻璃。
- mem-194：决策 3 不新加采样层；彩色在已有采样内容内。
- mem-219 / mem-221：决策 5 在有余量或等待缓存时留窗，并保持退后台武装。
- mem-239：收窗不提前取消前台推理任务。

## 代码健康基线

只读基线（2026-10-12，分支 `req/v14908-debug-only-podcast-edge-blur`，未改源码）：

```bash
./gradlew :app:testReleaseUnitTest --tests <架构约束 §12 八组 + ANR 四分册 + UnifiedDialogWidthRegressionTest + V14803GlassSampleArchGuardTest + NestedGlassSampleSourceGuardTest + ExperimentalFeatureVisibilityTest + CliAdapterSourceGuardTest>
BUILD SUCCESSFUL in 10s · EXIT:0
```

文件行数预算（`FileSizeBudgetBaseline`，只许减不许抬）：

| 文件 | 现行数 | 目标 | 余量 | 约束 |
|------|--------|------|------|------|
| `service/InferenceService.kt` | 527 | 533 | 6 | 通知决策必须外移成纯 Policy，服务内只调用 |
| `ui/screens/PodcastFullScreen.kt` | 907 | 927 | 20 | 背景与配色放到新 business 文件，Screen 只挂一行 |
| `ui/screens/TopicClassificationScreen.kt` | 902 | 975 | 73 | 只加可见性条件 |
| `ui/unified/glass/LiquidGlassBackdrop.kt` | 548 | 623 | 75 | 边缘补足放到新 glass 文件，入口只接线 |

三条建议：通知/保活判断写成零 IO 的纯 `Policy` 并单测；播客背景单独成文件、不碰滚动与导航所有者；边缘补足只在 `liquidGlassBackdropEffect` 单入口接线，禁止逐个调用点打补丁。

## 根因与验证计划

### A. 空的「推理任务进行中」

根因（`InferenceService.kt`）：任务收尾或终态短留结束后，`syncForegroundLanes` 把三条车道清空。`flushVisualUpdate` 里 `fgsId` 落到 `else -> lastFgsNotificationId`（多为端侧 9001）。满 3 秒后 `refreshFg` 成立，`ON_DEVICE_NOTIFICATION_ID -> onDeviceState.takeIf { it.visible } ?: InferenceLaneState(message = "推理任务进行中⋯")`，把占位句重新 `startForeground`。同时因 `fgsId == ON_DEVICE` 该条不会被取消。只要服务还被保活或停服尚未执行（`stopWhenIdle` 被 `onCreate` 的 `cancelPendingStop` 抢掉），就留下一条没有任务的流体云。`onCreate → safeStartForeground` 三车道全空时同样贴占位句。

修法：新增纯函数 `InferenceForegroundNotificationPolicy`（零 IO）。输入三车道可见性与服务是否被保活，输出「挂哪条 / 都不挂并退前台」。规则：没有可见车道时禁止占位 `startForeground`，立即 `stopForeground(REMOVE)` 并让服务停；预向量化保活留服时，背景车道必须先写入预向量化文案再启动服务（`refreshPreVectorizationServiceNotification` 提到 `InferenceService.start` 之前）。`startForegroundService` 的 5 秒契约：`onCreate` 若三车道仍空，用预向量化或真实车道文案；确实无内容时 `startForeground` 后同帧 `stopForeground(REMOVE)` + `stopSelf`，不留可见通知。

验证：单测覆盖「车道清空后不再贴占位句」「仅预向量化时文案来自预向量化」「onCreate 无车道不留下通知」。真机：跑一个端侧任务结束、退后台等 10 秒，通知栏与流体云无残留。

### B. 后台空闲仍有悬浮窗

根因（`PreVecKeepAliveCoordinator.kt` / `PreVecSchedulerLoop.kt`）：`prepareBackgroundKeepAlive()` 无条件 `armPreVectorizationBackgroundKeepAlive()` 并 `ensureKeepAliveOverlay(true)`（`force` 跳过判断）。`shouldHoldKeepAliveOverlay` 把 `prevecArmed` 单独当成显示理由。撤防只有一处：主循环连续两次空确认且资讯缓存非空。以下三条路径永不撤防：「AI 搜索」能力关闭时主循环直接 `return`；未部署向量模型时循环空等；缓存未就绪时一直等待。

修法：显示条件改由纯函数决定，输入「有推理任务」「encode 中」「有预向量化余量」「在等资讯缓存且预向量化还没开始」「预向量化根本不会跑（能力关闭或模型未部署）」。`armed` 仍在退后台时置位（mem-221），但不再单独决定显示；`prepareBackgroundKeepAlive` 不再 `force`。等待缓存这一态由调度循环显式上报，缓存就绪后重新判断。能力关闭或模型未部署时归为「不会跑」，窗收掉（见待你决定第 2 条）。

验证：单测四态（真空闲收、等缓存留、有余量留、不会跑收）。真机：无任务退后台，悬浮窗不在；等缓存期间窗在。

### C. 边缘模糊变弱

根因（Kyant 2.0.1 源码 `DrawBackdropModifier` / `effects/Blur.kt`）：玻璃按自身尺寸外扩 `padding` 录一张采样图，再整张做高斯。外扩区一旦超出采样源图层的边界（屏幕物理边缘，或横屏每栏独立的列表采样源在分割线处的边），那部分是透明像素，模糊核把透明混进来，边缘就变淡。顶栏和侧栏用 `TileMode.Mirror` 只是在采样图边界镜像，透明区本身仍在图里，所以只对这两种样式部分有效；其它统一玻璃走默认 `Clamp`，没有补偿。

修法（实施中改过两次，以下为最终）：

- 第一版在页采样源里用 `offset` 画四条本栏底色垫条。左右两条在横屏父子级会把本页底色画过分割线，被否决。
- 第二版去掉左右垫条、全部改 `TileMode.Mirror`。Mirror 只镜像位图边界，位图里外扩那一圈仍是透明，屏缘、分割线、侧栏、父级边缘又变淡，被否决。
- 最终：在 `liquidGlassBackdropEffect` 的 `onDrawBackdrop` 里，先在 Kyant 这张效果位图（玻璃尺寸 + 外扩 padding）里铺一层采样源边缘色，再画一次采样源（采样图仍只画一次）。外扩圈读到的是不透明边缘色，不是透明；这张位图随后按玻璃形状裁切，屏上不会出现跨栏色块。屏上那几条 `GlassRecordingEdgePad` 垫条随之删除，只保留顶栏 HEAD 已有的状态栏垫条（同色）。
- 只对真实页采样源（`LayerBackdrop`）垫色。摘要卡按钮等半透明材质底（`SolutionCMaterialBackdrop`）不垫，否则按钮会被染成页面色。
- 播客全屏的采样源是整页流沙色场：色场在采样录制里往外多画一圈（模糊半径 × 2，与效果位图外扩一致），模糊核伸到页外读到的仍是流动的颜色，四周不压黑、也不冻成一圈固定色；屏上由播客页外壳 `clipToBounds` 统一裁掉，横屏不跨分割线、不盖侧栏。

验证：守卫锁住垫色只在效果位图内、只对 `LayerBackdrop`、屏上垫条已删、不调用水平跨栏延伸、不新增 `rememberLayerBackdrop`。真机：竖屏贴屏边、横屏贴分割线 / 侧栏 / 父级边缘不再发虚，摘要卡按钮颜色不变。

## 测试覆盖图

| 需求 | 单测 / 守卫 | 真机 |
|------|-------------|------|
| 正式包藏入口 | `ExperimentalFeatureVisibilityTest` 扩到能力管理页与两张卡；命令目录这些入口在正式包回「这台没有这项」 | 正式包与调试包各看一次 |
| 播客背景 | 配色选择与「同一集固定」纯函数；守卫：全屏不新增 `rememberLayerBackdrop` | 文章有封面、无封面、每日、话题各开两次 |
| 边缘模糊 | 越界补足几何单测；`V14803GlassSampleArchGuardTest`、`NestedGlassSampleSourceGuardTest`、ANR 四分册保持绿 | 竖屏屏边、横屏分割线 |
| 悬浮窗 | 保活显示纯函数四态 | 无任务退后台 |
| 空通知 | 通知纯函数三态 | 任务结束退后台 |
| 架构约束 | §12 守卫全集保持绿；`FileSizeBudgetGuardTest` | — |

## 统一审计报告

> 分支：`req/v14908-debug-only-podcast-edge-blur` | 更新：2026-10-12T00:50+08:00

### 一句话结论

方案方向成立，三个缺陷的根因都已在代码里坐实。但有两件必须你先定：播客那块模糊玻璃怎么放才能用已有采样层，以及模型没部署或 AI 搜索关掉时悬浮窗算不算该收。

### 规格真改动

5 份 ADDED：正式包藏三行两卡（整行含读后回顾）；播客全屏动态色背景与同一集固定配色；统一玻璃边缘不弱且不越线；悬浮窗只在真空闲时收；不得出现无任务的推理进行中。

### 阶段状态

| 段 | 状态 |
|----|------|
| 问题再理一遍 | 跳过（用户选） |
| 代码健康基线 | DONE（守卫基线绿；行数余量已登记） |
| 范围 | DONE_WITH_CONCERNS（补了命令目录任务；悬浮窗「不会跑」一态待定） |
| 设计规范草稿 | 跳过（用户选） |
| 界面文字审 | DONE_WITH_CONCERNS（播客玻璃位置、字幕渐隐色带待定） |
| 技术做法 | DONE |
| 根因 | DONE |

### 你已确认的决定

正式包整行藏（含读后回顾），生成先留；同一集固定配色；无封面走内置配色；边缘在本栏内补足、不越线、不新增采样层；缓存未就绪时窗留着；只有预向量化时文案写预向量化；版本 `1.4.9.08` / `14908`；安卓；不出效果图。

### 待你决定

无。上一轮四件已按你的选择写进方案：字幕和控制区挪到采样层外；不会跑预向量化时收窗；边缘不再多画采样图，改为在玻璃效果位图里垫采样源边缘色（见 C 节最终修法）；字幕渐隐改成和统一面板一样，淡出文字、露出底下的背景。

### 你刚定下的修改

- 播客玻璃：就按「彩色在采样层里，字和控件在层外」。
- 预向量化不会跑（搜索关掉或模型没部署）：收窗。
- 边缘：不接受把采样图多画几次。改为一次录制内的不透明边。
- 渐隐：和背景融为一体，对齐统一面板上下渐隐（浮层宿主上是内容淡出露出背板，不是再铺一条纯色）。

### 专业修改摘要

- 新增任务：命令目录同步（能力管理里这三行的命令、主题两张卡相关入口在正式包回「这台没有这项」），对齐 `experimental-feature-visibility` 既有要求与架构约束 §10。
- 新增任务：`ExperimentalFeatureVisibilityTest` 扩容到 `AiCapabilitySettingsScreen` / `AiCapabilitySettingsRows`。
- 通知、保活两处决策写成纯 `Policy`，满足行数预算与「何时跑写成纯策略」（架构约束 §4.3）。
- 新类名只用 `Policy` 后缀；不新增 `Helper` / `Manager`。
- 播客背景所有者 = 播客全屏；Screen 不读装配容器，封面 URL 已在 `PodcastEntry`。
- 边缘补足只在单入口接线，满足「一件事一个所有者」。

### 明确不做（NOT in scope）

删 Runner 或关默认运行；把玻璃画过分割线；新 `rememberLayerBackdrop`；Haze；tint-only；改芯片冻结边距、弹窗宽度、底栏岛、HDR 角标；改滚动所有者；抬文件行数预算。

**Memory 合规：** PASS（mem-080、mem-088、mem-003、mem-076、mem-092、mem-194、mem-198、mem-219、mem-221、mem-239、mem-159/mem-265 自采样）

**架构约束合规（桌面约束文件逐节）：** §1 单所有者 PASS；§3 所有者表 PASS（播放仍归 `PodcastPlaybackCoordinator`，背景只读条目）；§4 分层与命名 PASS（新类 `Policy`；unified 不 import data）；§5 不卸栏目 PASS；§6 方案 C / 禁 tint-only PASS；§7 冻结项 PASS；§8 行数预算 PASS（已规划外移）；§10 命令目录 PASS（已补任务）；§11 明确不做 PASS。

**VERDICT:** 可实施（待你确认过关后再写代码）
