# LightSpot 架构设计约束 · Android 分册

> **效力**：与正本 [`constraints.md`](constraints.md) 同级。本分册只写 Android 专属细则；共同约束、ADR 索引与治理规则只在正本。
> **来源**：§A1、§A2 自正本 §10、§11 原样迁入（2026-10-22），内容与守卫不变；§A3–§A6 把散落在规则分册的 Android 专属约束集中索引，细则仍以对应规则文件为准。§A8–§A13 是设计系统与设计变更的 Android 细则（正本 §16、ADR-29–ADR-36），把代码与守卫里已经成立、但此前没有进索引的口径写成约束，并补上设计变更需要的新约束。

---

## A1. 覆盖态挂载（ADR-14 · 空 Box 铁律）

已挂载的列表/栏目在下列情况**都不得**卸成空 `Box(fillMaxSize)`：切走 TAB（`LocalPaneActive = false`）、子级 overlay（`LocalSettingsChildOverlayActive`）、全局面板盖住。

允许：只卸 HDR Surface、视频；让位系统返回与回顶；横屏子栈用 `OverlayCompositionFreezeHost` GPU 冻结（竖屏 L3 不冻本列表）；冷启动仍不组合未访问 TAB。

禁止：`if (!isPaneActive) { Box(fillMaxSize); return }`；推理列表 `pauseHeavyListComposition` / 按 `panelDisplayFraction` 卸树；为修 ANR 把栏目卸掉换空白。

守卫：`NavigationSingleOwnerGuardTest`、`InferenceTaskListScrollPolicyTest`。

---

## A2. Overlay / blit / 玻璃（ADR-15 / 16）

- 统一弹窗 / 菜单 / 面板 / 全屏图库 / WAF 宿主必须在 Home 快照 **blit Box 之外、同级且在其后**。
- 有页 Backdrop 时必须走 Kyant 方案 C，禁止 Haze，禁止有 Backdrop 时改成纯 tint。
- 按压 / 形变 / 拖拽期禁止 tint-only；禁止拆 `unifiedInteractiveChromeOuterTransform` 与 spring 回弹。
- 弹窗宽度：同窗 overlay + `unifiedDialogCardWidth`，顺序 padding → widthIn(min, max) → fillMaxWidth（数值见 `unified-dialog-width-no-fullbleed.mdc`）。
- 画廊 chrome 必须是源图层的 `layerBackdrop` 兄弟，禁止嵌套双采。
- 冻结项（chip / 顶栏边距、`UnifiedSwitch`、玻璃 / 形变地板、面板暗罩线性插值、回顶 one-shot、设置卡内行）：数值与口径见 `unified-components.mdc`、`settings-card-row.mdc` 与对应回归测试，未经用户本轮书面点名数值禁止改。
- 既有采样档位（如实登记，不是新开口子）：`UnifiedChromeProfile` 的 `PodcastTransport`（播客传输副钮）与 `DenseTag`（标签面板 Large 可选中标签）在静止与按压态都不做 live blur 采样，保留 scrim 与完整的按压形变、光晕。这是静止态与按压态一致的既有档位，不属于「按压期降成 tint-only」。**禁止**新增档位、禁止把其它组件改用这两档、禁止以它为先例把别的可见层改成不采样；新增须用户本轮书面拍板并登记在本条。守卫 `V14803GlassSampleArchGuardTest`、`DenseTagCompositionTest`。

守卫：`OverlayLayerOutsideSnapshotBlitGuardTest`、`LiquidGlassBlurBackendAnrRegressionTest`、`UnifiedDialogWidthRegressionTest`、`AnrNoDegradeVisualMotionRegressionTest`、`InteractiveChromePressBlurNoTintOnlyRegressionTest`、`UnifiedTagPressTransformRegressionTest`。

---

## A3. Compose 与组件

| 约束 | 正本 |
|---|---|
| 有 Unified 必用；Material3 `Button` / `IconButton` / `Card` / `AlertDialog` / `Checkbox` / `Switch` / `TextField` / `HorizontalPager` 禁用映射 | `code-standards.mdc` |
| Chip 按压缩放与按钮同源内联 chrome，禁止默认 Popup 双体系 | `chip-press-architecture.mdc` |
| 横滑筛选 / 标签区域冻结边距 | `unified-components.mdc` |
| 设置卡内行走 `UnifiedCardRow`（ADR-21），开关行不动 `UnifiedSwitch` | `settings-card-row.mdc` |
| 弹窗滚动区裁切口径 | `unified-dialog-scroll-clip.mdc` |
| Compose 订阅一律 `collectAsStateWithLifecycle`（ADR-04） | 正本 §7 |
| Compose 可跳过性预算只许变好（ADR-05） | 正本 §8.1 |
| 浮层定位、归属栏、钳制、层级（ADR-32） | 本分册 §A8 |
| 交互反馈唯一实现；开关 / 滑条 / 底栏岛只扩参数（ADR-35） | 本分册 §A9 |
| 玻璃采样与光效单一后端（ADR-34） | 本分册 §A10 |
| 视觉常量落点；业务 UI 层与页面层不写视觉字面量（ADR-30） | 正本 §16.2、本分册 §A13 |
| 读窗口 / 根坐标必须走坐标链 | 本分册 §A3；守卫 `WindowPositionByCoordinateChainGuardTest` |

读窗口坐标或根坐标必须沿坐标链逐层换算，禁止直接调用 `localToWindow`、`positionInWindow`、`localToRoot`、`positionInRoot`、`localToScreen`、`positionOnScreen`。

Compose 1.12 里这几个函数读的是「到根偏移」缓存。布局阶段把内容放到负偏移（横屏列表伸进侧栏带的 `place(-侧栏宽)`）不进这份缓存，读出来会往右偏一个侧栏宽。祖先没有位置类图层变换时才走这份缓存，所以同一段代码有时对齐、有时偏右。`boundsInWindow()` 内部走 `localBoundingBoxOf`，与实际绘制位置一致。`positionInWindow()` 就是 `localToWindow(Offset.Zero)`，同样读这份缓存。

替代写法都在 `ui/unified/field/InteractiveChromeWindowQuad.kt`。一个点用 `localToWindowByCoordinateChain`、`positionInWindowByCoordinateChain` 或 `positionInRootByCoordinateChain`（先 `localPositionOf` 走到根，再在根上做一次 `localToWindow`）。整块矩形用一次 `unclippedBoundsInWindowByCoordinateChain`（`localBoundingBoxOf(clipBounds = false)` 走一遍）。列表滑动时每张卡都会报入口矩形，禁止把矩形拆成每个角各走一遍坐标链。禁止用固定像素或侧栏宽去补这个差值。

根上、上方没有负偏移的存量调用只许减少：`HdrGlowOverlayRoot` 1 处、`ResizablePaneDividerOverlay` 4 处。守卫 `WindowPositionByCoordinateChainGuardTest`。树外光晕和 HDR 采样槽是同一条缓存坑，见 mem-294。

## A4. 导航、滚动与进程（Android 落法）

| 约束 | 正本 |
|---|---|
| `selectedTab` / `openSubPage` / 子栈只由 `AppShellNavigationViewModel` 写入 `SavedStateHandle`；滚动走 `AppShellScrollStore`（进程内 Map + epoch），禁止写 SSH | `navigation-single-owner.mdc` |
| Screen 只订本页 VM；豁免仅 `setUiPerformanceProtected` / `appResumedFlow` / `ensureEmbeddingLoaded` | `screen-no-appcontainer.mdc` |
| data / util / service 不出现 `AppContainer` 标识符；`bind*Runtime` 只在 `core/graph/` | `no-appcontainer-outside-graph.mdc` |

## A5. 后台执行、保活与系统能力

- 云端、端侧、端云协同、预向量化共用同一条前台服务；人在前台可交互时不挂通知，退后台或锁屏才保活；Android 16+ 用系统 Live Update 展示任务进度。
- 息屏续跑预向量化用 1×1 像素硬件层保活窗口（需悬浮窗权限），由保活判定所有者控制开关；该机制是 Android 专属，Apple 端不做悬浮窗（见 Apple 分册 M06）。
- 不改 Manifest `<queries>`；删权限不等于删包名查询。
- 局域网同步立项后，targetSdk 37 起局域网访问默认被禁，须声明并运行时申请 `ACCESS_LOCAL_NETWORK`（用户已定，见同步分册 §S2）；申请时机在多端同步设置子页内，拒绝时同步页给出说明，不阻塞其它功能。

## A6. 端侧推理（Android 落法）

- 后端档位：自动 / GPU（OpenCL）/ NPU（Hexagon，仅本机探测通过时出现）/ CPU。旧 QNN / NeuroPilot 档不提供，历史存储值仍归 CPU。`scripts/setup-mnn-llm.sh` 编译 MNN 时只打开 OpenCL 与 Hexagon，不打开 Vulkan、QNN、NeuroPilot。争用档位走 `NativeInferenceContentionPolicy`（`on-device-llm-optimization.mdc`），Hexagon 与主模型、Embedding 同属 NPU 档。
- 新增 `ModelSlot` 须同步 DataStore、Manager、设置 VM（`code-standards.mdc`）。
- 模型下载优先 ModelScope，用户给了本地路径禁止再下载（`model-conversion-no-redownload.mdc`）。

## A7. 构建、安装与验证

- Debug / Release 包名与验证口径、Release 必须带 `.dm` 安装、冷启动测试脚本口径：见 `development-defaults.mdc`。
- 产品面与 CLI 目录同步（ADR-20）：`app-cli-sync.mdc`，守卫 `CliAdapterSourceGuardTest`。
- Baseline Profile：`app/src/main/baseline-prof.txt` 的应用方法规则由 `scripts/refresh-baseline-prof.sh --walk` 按设备真实执行记录生成（启动段取正式包冷启动、标 HSP；进页段取调试包 lsctl 进页套餐、只标 HP，不得标 S 进启动区），发版前刷新一次；不得手写方法规则，不得删生成段。守卫 `ArchitectureDocGuardTest`。
- 设计变更的性能闸门（正本 §8.3）：冷启动用 `scripts/coldstart-release.sh`，滚动帧用 `scripts/gfxinfo-scroll-bench.sh`，可跳过性用 `scripts/compose-skippability-check.sh`；改动前后同设备、同构建类型、同脚本参数。

---

## A8. 浮层体系（ADR-32）

菜单、弹窗、面板怎么定位、归哪一栏、压在谁上面，各只有一个决策点。设计变更可以改它们的外观与展开动画，不改下面的规则。

**层级带**

- Activity 同窗内自下而上固定为：页面内容 < 面板带 < 交互 chrome 抬升 < 弹窗 < 菜单 < 冻结层。数值以代码常量为准，先后关系由 `GlassZBandContractTest` 锁定。菜单高于弹窗（弹窗内的菜单必须可见可点）。
- 新的浮层形态必须落在既有层级带内。禁止新开层级数值、禁止用更大的层级值「盖过去」。

**菜单**

- 同一时刻全应用只有一个活动菜单，外加一个二级菜单槽，由 `UnifiedMenuOverlayState` 持有；不支持第三级。
- 对齐只有一个决策点 `resolveMenuCornerAlignment`：按锚点所在象限决定菜单与锚点共享哪一个角，共享角同时是展开动画的缩放原点。调用方不得自行指定弹出方向。
- 菜单与锚点的间距、与屏幕边缘的最小边距、展开起始缩放、最小与最大宽度、菜单项尺寸是菜单组件内的常量。调用方不得用偏移量参数摆位或凑间距。
- 弹出侧在首次有效测量后锁定，展开期间不因内容尺寸变化而翻边。
- 大屏双栏：菜单归属锚点所在的那一栏（按锚点中心与分割线判定，`resolveMenuSplitPaneSide`），在该栏内绘制与钳制，采该栏的背板；归属在首次发布时锁定。
- 二级菜单位置由 `SubmenuPopupPositionProvider` 决定：按触发项所在半边选侧，放不下换边，纵向与触发项顶对齐并钳制在边界内。
- 多选保持打开、滚动后抑制误触、滑选的口径见 `UnifiedMenuInteractionTest`。
- 守卫：`MenuCornerAlignmentTest`、`UnifiedMenuOverlayStateTest`、`MenuSplitPaneBackdropRegressionTest`、`UnifiedMenuInteractionTest`、`TopBarMenuSampleTest`。

**弹窗**

- 同窗 overlay；宽度口径见 §A2 与 `unified-dialog-width-no-fullbleed.mdc`；页脚按钮由组件内建（`unified-components.mdc`）；滚动区裁切见 `unified-dialog-scroll-clip.mdc`。
- 弹窗遮罩铺满并盖住顶栏；顶栏死区钳制只属于面板，弹窗不挂。
- 弹窗、面板内的输入框与可选中标签走统一默认 chrome，不单独改色（`OverlayDialogPanelChromeGuardTest`）。

**面板**

- 面板壳在 `ui/components/`，基于系统底部面板实现，是独立于 Activity 的窗口；面板栈由 `PanelCoordinatorViewModel` 持有（正本 §3）。
- 拖拽、吸附、展开收起的口径见 `UnifiedPanelHandleGestureGuardTest`、`UnifiedPanelSheetMotionTest`；面板暗罩线性插值为冻结项（§A2）。
- 面板内纵向渐隐只用上层遮罩（`unified-components.mdc`）。

**从触发点展开**（设计变更引入此类动画时适用）

- 触发点几何（窗口坐标矩形）由调用方在打开浮层时作为参数交给浮层的所有者，浮层据此决定动画原点。它只影响动画，不改变上面的定位、归属栏、钳制与层级规则。
- 触发点在动画期间被卸载或滚出可视区时，退回该浮层的默认原点；不得悬空等待，不得为保住触发点而阻止列表回收。
- 面板是独立窗口：取触发点坐标须换算到面板窗口；不得为做动画把面板改成同窗实现，也不得改变其背板采样后端（§A2、§A10）。
- 动画期间浮层与触发点所在页面的背板采样关系不变：不新增采样源，不出现嵌套双采。

## A9. 交互反馈与液态控件（ADR-35）

- 可按压元素（按钮、胶囊、圆钮、标签、可按压卡片与行）的按压缩放、形变、位移、光晕、抬升只经统一交互 chrome 的同一组积木：`unifiedInteractiveChromeOuterTransform`、`UnifiedInteractiveChromeOverlays`、`unifiedInteractiveChromeTapGestures`。标签与按钮同源（`chip-press-architecture.mdc`、`unified-tag-press-transform-no-strip.mdc`）。
- 按压缩放地板、松手回弹、形变写入节流上限以 `ui/unified/chrome/` 的常量与回归测试为准，属冻结项（正本 ADR-16）。
- 抬升期间的层级走 §A8 的层级带；避裁切只用父级不裁切与抬升宿主，不改边距（`unified-components.mdc` 边距铁律）。
- 开关、滑条走 catalog 液态配方；底栏岛走兄弟采样与组合背板、拖动吸附与触感。设计变更对这三者只能在现有实现上加参数（颜色、尺寸档、内容槽、附加装饰层），不得替换其玻璃配方、采样方式、拖拽跟手与吸附、HDR 光晕。
- `UnifiedSwitch` 另受 `settings-card-row.mdc` 约束：其实现（尺寸、液态配方、手势）禁止改动；本次设计变更不动开关（登记表保留项）。
- 新增的可按压形态必须复用上述积木，不得自写按压缩放、涟漪、松手光环。
- 新增或去掉一种反馈效果（光、触感），只在统一实现里加或去，一处生效、全局一致；不得在某个页面单独加或单独去。
- 守卫：`TagButtonHostEquivalenceContractTest`、`InteractiveChromeTapGestureStabilityRegressionTest`、`UnifiedInteractiveChromeElevateTest`、`UnifiedTagClipEscapeOwnershipRegressionTest`、`UnifiedTagPressTransformRegressionTest`、`CatalogLiquidControlsRegressionTest`、`BottomCapsuleIslandSamplingRegressionTest`、`BottomCapsuleBarChromePolicyTest`、`UnifiedSwitchRowSpacingGuardTest`。

## A10. 玻璃采样与光效（ADR-34）

**玻璃**

- 背板模糊后端唯一：Kyant Backdrop（方案 C）；没有采样源时只落 tint；禁止 Haze（§A2）。独立浮层的后端由 `resolveIndependentOverlayBlurBackend` 判定，并带运行时断言。
- 采样源按角色解析：组件不自己挑采样源，统一经采样会话（`GlassSampleSession`，Composable 侧入口 `resolveGlassSampleBackdrop`）按角色取得页内容、顶栏、浮层或图库的背板。禁止嵌套双采，禁止跨窗口误采。
- 既有不采样档位只有 §A2 登记的两档，不得扩大。
- 守卫：`GlassSampleBridgeContractTest`、`NestedGlassSampleSourceGuardTest`、`V14803GlassSampleArchGuardTest`、`LiquidGlassBlurBackendAnrRegressionTest`、`SolutionCNoHazeEffectInFadeTest`、`UnifiedGlassFadeChromeGuardTest`。

**光效**

- 按压光晕由覆盖窗口的统一光晕层绘制：组件只向 `HdrGlowOverlayCoordinator` 登记光晕点（窗口坐标与组件矩形），不各自建绘制层。HDR 光晕层不随 HDR 开关卸载（正本 §5 已记录）。
- 着色器对象只在 `ui/unified/` 内创建，并经 `UnifiedRuntimeShaderCache` 复用（同一段着色器全进程只构造一次）。
- 新增光效（环境光、光带、极光、阅读光等）：
  - 实现放 `ui/unified/`，作为统一光效层的一种，由壳层挂载一次。业务 UI 层与页面层只提供参数（颜色、强度、位置），不自建着色器，不新开绘制用的 Surface 或常驻绘制层。
  - 颜色来自内容（封面主色等）时，取色在业务侧完成并以参数传入（正本 §16.2）。
  - 光效与玻璃采样的先后关系在立项时定清楚并写进登记表：这层光要么在被采样的内容之下（会被玻璃采到），要么在玻璃之上；不得同一光效既被采样又在其上重画一遍。
  - 常驻光效遵守正本 §16.3 的空闲纪律与正本 §8.3 的性能闸门；停驻信号用现有的栏目激活状态与生命周期，不另造可见性判断。
  - 不得因为加了光效而降低任何玻璃参数、关掉任何可见层的模糊（正本 ADR-16）。
- 守卫：`HdrGlowOverlayCoordinatorTest`、`HdrGlowLayerHdrPolicyTest`、`RuntimeShaderCacheGuardTest`。`LightEffectSingleBackendGuardTest`，校验点：① 着色器构造只出现在 `ui/unified/`（现状已满足）；② 业务 UI 层与页面层不出现自写帧循环驱动的绘制；③ 常驻光效清单与正本 §16.3 的登记一致。

## A11. 大屏双栏（ADR-36）

- 栏宽、栏间距、内容最大宽度、大屏判定阈值只取 `ui/adaptive/AdaptiveLayoutTokens`；用户拖出的栏宽由 `AdaptivePaneWidthStore` 持有。页面不得写死栏宽，不得自己判断是否大屏。
- 首页横屏「左列表 + 右文章」固定用 `LandscapeSplitHomeListHost`，不得换成整树冻结的宿主（`LandscapeHomeSplitHostGuardTest`）。
- 浮层归属：菜单归属锚点所在的那一栏（§A8）；子栈 overlay 归属其栏目（正本 §3）；弹窗与面板的覆盖范围以现有实现为准，设计变更不得改变。
- 跨栏过渡（设计变更引入时，例如内容从左栏的卡片展开到右栏）：只是画面过渡。两栏的组合树都不卸载、不重建（§A1），左栏列表滚动位置不动；过渡层画在同窗层级带内，不新开窗口。
- 分割线拖动与转屏：几何只在布局或摆放阶段读取，不在组合阶段读拖动偏移（`AdaptivePaneDividerDragCompositionGuardTest`）；转屏后的页内状态经 `RotationPageStatePreserver` 保留，栏目对账见 `OrientationPaneReconcileTest`；直板机竖屏锁定口径不变（`CandybarPortraitLockGuardTest`）。
- 列表内容从导航侧栏下方穿过的现有效果（`ui/adaptive/` 的 `ListUnderNavigationRail`）保留；侧栏外观改造不得改成把列表裁在侧栏之外。读这棵伸进侧栏的树的窗口坐标必须走 §A3 的坐标链。
- 导航侧栏与右栏空态的外观属于设计变更范围；侧栏宽度取令牌，导航真相仍只在 `AppShellNavigationViewModel`，侧栏与底栏是同一份导航状态的两种呈现。
- 守卫：`MenuSplitPaneBackdropRegressionTest`、`AdaptivePaneDividerDragCompositionGuardTest`、`LandscapeHomeSplitHostGuardTest`、`OrientationPaneReconcileTest`、`RotationPageStatePreserverTest`、`AdaptivePaneWidthStoreTest`。

## A12. 手势与动效的 Android 落法（ADR-31 / ADR-33）

- **返回**：系统返回的统一入口是 `ui/unified/UnifiedBackHandler.kt`（含防抖与分层）。页面内直接注册系统返回的存量（编辑态退出、页内弹窗、内嵌视频等）只减不增，新代码一律走统一入口。跟手返回落地时只在统一入口扩展，页面不得各自接系统返回进度。导航状态只在返回成立时由 `AppShellNavigationViewModel` 写入一次。
- **下拉刷新**：现无实现。落地时做成 `ui/unified/` 的统一组件，与列表经嵌套滚动协作；不改 `AppShellScrollStore` 的滚动快照与回顶口径；刷新状态从 `HomeViewModel` 只读传入；命令 `home.refresh` 的链路同步更新（正本 ADR-20）。已点名替代顶栏刷新钮（见登记表）：顶栏刷新钮撤除与下拉刷新可用必须在同一批；自动刷新状态的显示随之调整，状态仍只从所有者只读传入。
- **列表项滑动操作**：现有实现 `ui/business/feed/SwipeActionCard.kt`（同目录 `SwipeCollapse.kt` 管「同一时刻只展开一张」，口径见 `SwipeCollapseTest`）。按正本 §16.4 下沉到 `ui/unified/`：
  - 先立守卫：把现有手感（滑开露出操作位、停住等点、同一时刻只展开一张、操作位的位置大小与出现时序）锁进守卫，再搬家。
  - 搬家只搬文件、不改行为。现文件依赖业务数据模型（`data.model`）、页面包（`ui.screens.home`）、命令行包（`cli`）与应用资源，这些都不得带进 `ui/unified/`：数据以纯参数传入；页面侧状态以参数或 `CompositionLocal` 由调用方注入；命令行观测改走 unified 自有钩子（正本 §4.2）；文案与图标由业务 UI 层传入。其它不在预备层清单内的依赖同理。
  - 操作是什么、点了做什么（收藏、更换分组等）留在业务 UI 层，以回调传入；手势壳不认识业务。
  - 搬入后受 `UnifiedModuleBoundaryGuardTest`（外向依赖冻结清单为空）与 `UnifiedNoDataGuardTest` 约束。
  - 操作位改为带色液态玻璃是另一批的外观变更（位置、大小、时序不变，见登记表），不与搬家同批；玻璃走 §A10 的统一后端。
- **详情转场**：现由外层 `AnimatedVisibility`（`detailEnter` / `detailPopExit`）承担横向滑入滑出，结构由 `ChildPaneArticlePopTransitionGuardTest` 锁定，时序由 `TransitionGateTest` 锁定。改形态已点名（见登记表），落地时：新形态的结构写进 `ChildPaneArticlePopTransitionGuardTest`、时序写进 `TransitionGateTest`，与实现同一提交，不删守卫、不放宽成「新旧形态都算对」；重内容错峰、首页快照冻结窗、保护窗尾巴（`UiProtectionWindowBoundedTest`）同提交核对（正本 §16.3）；性能闸门数值一点不许变差，转场段另做 Perfetto 手工前后对照、不设硬数值（正本 §8.3）；达不到只能架构正修，不得降视觉、降动效（正本 ADR-16）；覆盖态不卸栏目（§A1）与双栏不重建（§A11）照旧。时长与缩放等数值须点名后登记，不得自行取值。
- **共享元素过渡**：作用域由壳层建立一次，经 `ui/unified/UnifiedSharedTransition.kt` 下发；页面不得另建作用域。
- **性能保护窗**：进出详情、面板等重转场期间的保护窗由 `UiPerformanceCoordinator` 管理，必须有界（`UiProtectionWindowBoundedTest`）。延长转场不得让保护窗无界，也不得因此暂停主模型推理。
- **滑动中的形变**：滑动进行中是否跳过高度形变，在动画开始那一刻判定，不在组合阶段读滑动状态（`UnifiedSkippableMotionTest`、`ListScrollSignalsGuardTest`）。新增动效不得让列表卡片在组合阶段读滑动布尔值。
- **常驻动画的停驻信号**：用 `LocalPaneActive` 与生命周期；不可见即停。

## A13. 设计令牌的 Android 落点（ADR-24 / ADR-30）

令牌生成器落地前，令牌就定义在下列位置；新增令牌只往这些位置放，不新建第三个令牌目录。

| 令牌 | 现行定义处 |
|---|---|
| 主题入口、明暗配色、形状、字体排版、页面与卡片底色 | `ui/theme/LightSpotTheme.kt` |
| 顶栏与筛选行间距基础值 | `ui/theme/Spacing.kt` |
| 宽度密度缩放 | `ui/theme/UiWidthDensityScale.kt` |
| 大屏栏宽、栏间距、内容最大宽度、大屏阈值 | `ui/adaptive/AdaptiveLayoutTokens.kt` |
| 转场、错峰、冻结窗、保护窗时长 | `core/motion/` |
| 冻结边距与行高 | 各统一组件文件；数值与位置见 `unified-components.mdc` 冻结表 |
| 按压缩放、形变节流 | `ui/unified/chrome/` |
| 层级带 | `ui/unified/` 对应浮层文件；先后关系见 `GlassZBandContractTest` |
| 菜单尺寸、间距、边距、起始缩放 | `ui/unified/UnifiedMenu.kt` |

- 上表位置属于 `ui/unified/` 或 `:core:designsystem` 预备层（正本 §4.2），不依赖业务包（`UnifiedModuleBoundaryGuardTest`）。
- 新增语义令牌：颜色、字体、形状、间距放 `ui/theme/`；时长与曲线放 `core/motion/`；大屏版式放 `ui/adaptive/AdaptiveLayoutTokens.kt`。
- 主题入口内现有直接写出的底色取值是存量；收成具名令牌时不改取值（改取值属于设计变更）。
- 字体：现无自定义字体族。衬线标题用系统自带的衬线字体，经主题入口的排版定义下发，不打包字体文件；文案仍走 `DisplayText` 系列（正本 ADR-19）。
- 业务 UI 层与页面层现有的颜色、圆角、字号、动效规格字面量按正本 §16.2 冻结，只减不增。

## A14. 调试包读屏再点（ADR-37）

- 屏上节点的矩形用坐标链 `unclippedBoundsInWindowByCoordinateChain` 计算，一个节点一个矩形。
- 展示文案三件套在格式化之后登记这段文字。正式包钩子为空，登记调用直接返回原修饰符。
- 读屏命令写在命令目录里，竖屏链和横屏链都是「按当前屏的含义、文案或编号解析，用该节点当帧的可点区域走仿真手指」。这些命令没有固定命中针，放在豁免集合里。
- 先读 `observe.ui.screen`，再发 `ui.tap` 等命令。

