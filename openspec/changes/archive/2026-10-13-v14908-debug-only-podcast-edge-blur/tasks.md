## 1. 正式包藏起未完成入口 · type: behavior

- [x] 1.1 RED：单测先失败——正式构建下三组能力行和两张主题卡不可见，调试构建可见；整行包含读后回顾。GREEN：接到现有仅调试包可见开关。BUILD：相关单测通过。完成标准：`ExperimentalFeatureVisibilityTest` 扩到能力管理页与主题卡，能断言正式包不渲染这些入口、调试包仍渲染。
- [x] 1.2 RED：`CliAdapterSourceGuardTest` 或目录对照单测先失败——这三行的能力命令和对应入口在正式包回「这台没有这项」并写明门控原因。GREEN：`CliCatalog` / `CliProductSurface` 给这些入口挂研究工具门闩，竖横屏链同步。BUILD：命令目录双向守卫绿。

## 2. 播客全屏动态色和模糊 · type: behavior

- [x] 2.1 RED：单测先失败——有封面的文章播客背景来自封面；无封面、每日、话题使用内置多套配色中的一套；同一集再次打开组合不变。GREEN：实现取色或内置组合，并把选择按这一集记住。BUILD：单测通过。
- [x] 2.2 RED：单测或源码守卫先失败——彩色在已有采样内容内，字幕和控制区在该采样层外，模糊复用该采样，全屏文件不新加采样录制。字幕上下渐隐走统一面板「内容淡出、露出背景」那条，不再用页面纯色挡带。GREEN：按此接线。BUILD：守卫通过，且不出现第二套采样录制。

## 3. 边缘模糊在本栏内补足 · type: behavior

- [x] 3.1 RED：单测先失败——屏缘和横屏父子级分割线旁的统一玻璃，在同一次采样录制里有本栏不透明边垫住模糊核，且不把玻璃画过分割线、不新加采样层、不在绘制回调里把采样图再画一遍、不关玻璃。GREEN：垫条接在现有录制内容上，顶栏/侧栏原有镜像保留。BUILD：液态玻璃与禁止降视觉的回归测试通过。

## 4. 空闲收悬浮窗，等待时留着 · type: behavior

- [x] 4.1 RED：单测先失败——没有推理任务、没有预向量化余量、资讯缓存已就绪时不挂悬浮窗；缓存未就绪或仍有余量时挂着；「AI 搜索」关掉或向量模型没部署时不挂；退后台仍武装。GREEN：显示条件不再把「仅已武装」当成必须显示。BUILD：单测通过。完成标准：这四种状态各有一条断言。

## 5. 空的推理进行中通知 · type: behavior

- [x] 5.1 RED：单测先失败——没有可见车道时不发出「推理任务进行中」；只有预向量化时文案写明预向量化。GREEN：去掉占位句，预向量化通知走自己的文案。BUILD：单测通过。

## 6. 版本号更新 · type: verify-build

- [x] 6.1 Verify 现状 `versionName` 1.4.9.07、`versionCode` 14907。改为 `1.4.9.08` 与 `14908`，不改其它版本字段。BUILD：构建产物版本与这两个值一致。本 task 完成。

## 7. README 与 UPGRADE 刷新 · type: verify-build

- [x] 7.1 UPGRADE 新增 1.4.9.08 块，写明藏入口、播客背景、边缘模糊、悬浮窗与空通知。README 当前版本改为 1.4.9.08，并指向该块。自检无重复段落。本 task 完成。

## 8. 架构守卫全集 · type: verify-build

- [x] 8.1 Verify：跑架构约束 §12 守卫全集 + ANR 四分册 + `UnifiedDialogWidthRegressionTest` + `V14803GlassSampleArchGuardTest` + `NestedGlassSampleSourceGuardTest` + `FileSizeBudgetGuardTest`，全部通过。`InferenceService.kt` ≤ 533 行、`PodcastFullScreen.kt` ≤ 927 行。本 task 完成。

## 9. 按压形变掉帧（真机增量）· type: behavior

- [x] 9.1 根因：缩放 / 形变 / 卡片阴影的动画值在组合阶段读，按压、拖动、回弹期间整块组件逐帧重组；圆钮、胶囊外壳另起第二套动画且结果没用上。改为动画值挂在 `UnifiedInteractiveChromeState` 上、只在 `graphicsLayer` 读，抬升层级改为派生布尔；卡片阴影改为图层里读，参数与 `Modifier.shadow` 相同。弹簧、缩放地板、形变曲线不变。守卫 `AnrNoDegradeVisualMotionRegressionTest.sourceLock_pressMotion_readsInLayerPhase_noPerFrameRecomposition`。待真机看大卡片按压是否跟手。

- [x] 9.2 菜单仍轻微掉帧。根因：菜单弹出收起、弹窗进出场把逐帧变化的透明度 / 缩放 / 阴影高度在组合阶段读并下发（`LocalUnifiedInteractiveChromeHostAlpha` 是数值），每帧菜单项、按钮阴影、光晕、弹窗内容整块重组。改为下发读取函数，阴影改为图层里现算（与 `Modifier.shadow` 同参），菜单面板缩放 / 透明度、弹窗遮罩 / 卡片缩放只在图层与绘制读；弹窗背后模糊同步单独一个小重组作用域，保持同帧。动画时长、曲线、玻璃参数不变。

- [x] 9.3 播客全屏按压仍掉帧。正式包 perfetto（10s / 599 帧，约 60fps）：主线程 draw 3.5ms 里 3.2ms 在等渲染线程同步，渲染线程 prepareTree 每帧 3ms、flush layers 1.9ms，GPU 7ms；每帧仍画 19 个 123px 圆钮图层 + 卡片图层 = 被全屏盖住的播客列表。根因：竖屏全屏页背景每帧在动，被整屏盖住的已选 TAB 仍每帧遍历、绘制。修：竖屏播客全屏滑入播完后，TAB 层只停画（不卸树、不卸栏目），一收起本帧恢复；读壳层唯一的 `portraitPodcastFullScreenVisible`。守卫 `HomeTabLayerCompositionTest.tabLayersUnderPortraitFullscreen_skipDrawOnlyAfterEnterSettles`。复核（正式包播客全屏 15s / 1280 帧 ≈ 85fps）：prepareTree 3.0→0.21ms、syncFrameState 3.1→0.25ms、主线程 draw 3.5→0.83ms；帧时间线应用超时 2 / 1279；GPU 平均 5ms。gfxinfo：legacy 掉帧 67.8%→29.4%，中位 15→13ms，GPU p99 18→12ms。剩余：无障碍语义边界更新（开着无障碍类服务时）214 次、均 2.5ms、最长 11ms，非本 change 引入。

## 10. 横屏父级播客卡 / 摘要卡光晕错位（真机增量）· type: behavior

- [x] 10.2 根因（调试包落盘日志 `LightSpot/GlowGeom`）：横屏父级播客卡按钮登记 x=886、实际 641；摘要卡 1311、实际 821；差 245 / 490 = 侧栏宽 × 伸进侧栏的层数（列表延伸 1 层；分页再延伸 1 层）。Compose 1.12 `localToRoot` 在无位置类图层变换时读「到根偏移」缓存，布局阶段 `place(-侧栏宽)` 的负偏移不进缓存。修：新增 `localToWindowByCoordinateChain` / `positionInRootByCoordinateChain`（`localPositionOf` 逐层换算，含图层形变）；窗口 HDR 光晕与 HDR 玻璃采样槽改用它。守卫 `InteractiveChromeWindowQuadTest.outOfTreeRenderers_mapByCoordinateChain_notCachedLocalToRoot`。真机已确认修复。
- [x] 10.1 现象范围已确认：只在横屏父级播客卡和摘要卡，竖屏、子级、父级其它组件正常。根因与修法见 10.2，真机已确认修好。排查日志已从代码里去掉。

本 change 跳过视觉 mockup 审阅。
