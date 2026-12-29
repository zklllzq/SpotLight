# LightSpot 架构设计约束（多端正本）

> **效力**：后续任何需求、修 bug、重构，在未获用户本轮书面授权偏离前，必须遵守本文及分册。本文不是路线图，不是待办清单，不是「还可以再拆」的许可。
> **适用端**：Android（现网）、macOS（建设中）、iOS（后续立项）。本文写**共同约束**与全部 ADR 索引；只属于某一端的细则写在分册：
> - [`constraints-android.md`](constraints-android.md)：Compose、Kyant 液态玻璃、覆盖态挂载、Overlay / blit、前台服务与保活等 Android 专属约束
> - [`constraints-apple.md`](constraints-apple.md)：SwiftUI、系统液态玻璃、Swift 并发、窗口与菜单、节能、本地网络隐私、签名分发等 Apple 专属约束（每条标注 macOS / iOS 适用性）
> - [`constraints-sync.md`](constraints-sync.md)：多端局域网自发现与数据同步的数据模型、配对、协议约束
> - iOS 专属细则在 iOS 立项时并入 Apple 分册，不预建空文件
> **正本位置**：仓库 `docs/architecture/constraints.md`。桌面旧版《LightSpot-后续开发架构设计约束.md》已废弃，不再维护。
> **与规则、守卫的关系**：施工细节以 `.cursor/rules/` 分册 + 源码守卫为准；本文是索引与决策说明。冲突时以用户书面铁律 + 现网守卫为准。
> **多端建设计划**：`.cursor/plans/lightspot-multiplatform-kmp-swiftui.plan.md`。本文写「必须怎样」，计划写「按什么顺序做」；计划各阶段进入前仍须用户书面授权。
> **助手流程纪律**（授权推进、回滚、装包、拉 log）不属于代码架构，见 [`agent-process.md`](agent-process.md)。
> **设计变更**：视觉 / 动效的整体焕新或局部调整统称「设计变更」，只能按 §16 的纪律进行（ADR-29 / 30 / 31 / 33）；Android 细则见 Android 分册 §A8–§A13（ADR-32 / 34 / 35 / 36），Apple 落法见 Apple 分册 §D；每一项登记在 [`design-change-ledger.md`](design-change-ledger.md)。

---

## 0. 治理规则（本文怎么维护）

1. **一条决策一份出处。** 每条架构决策在下面 ADR 索引里有唯一编号，详细说法只写在一处；规则分册与本文不重复抄全文，互相指向。
2. **每条决策要么有守卫，要么写明「人工评审」。** 新增决策必须同时给出守卫类名；暂时写不出守卫的，在索引里标「人工评审」并写清评审看什么。`ArchitectureDocGuardTest` 校验本文引用的守卫类都真实存在。
3. **不写会过期的数字。** 版本号以 `app/build.gradle.kts` 为准；文件行数预算以 `FileSizeBudgetBaseline` 为准；冻结 dp 以 `unified-components.mdc` 冻结表为准；冻结清单以对应守卫里的 allowlist 为准。本文只写「去哪看」。`ArchitectureDocGuardTest` 禁止本文出现四段式版本号与 `versionCode` 数值。
4. **冻结清单只许删、不许加。** 删完要同步守卫里的集合（守卫按精确相等比较，变好了也会提示你把清单收紧）。加一项 = 新债务，须用户本轮书面拍板，并在 `unit-test-guard-conventions.mdc` 例外表登记。
5. **新守卫看语法结构，不搜字符串。** 见 ADR-02。
6. **改了决策要改三处**：本文索引 → 对应规则分册 → 守卫。只改其中一处视为未完成。
7. **索引只有一份。** 所有 ADR（共同的和各端专属的）都登记在本文 §1，用「范围」列标明适用端；分册只写细则，不另开索引。
8. **共同约束必须写清两端怎么落。** 新增或修改共同 ADR 时，同时写明 Android 落法与 Apple 落法；某端暂时没有守卫的，标「人工评审」并写清评审看什么，待该端守卫工具就绪后补守卫。
9. **端专属约束不得反向污染共同层。** 只在一端成立的规则写进对应分册；共享代码（KMP `commonMain`）只受共同约束约束。
10. **分册与正本同受 `ArchitectureDocGuardTest` 约束**：引用的守卫类、规则文件必须存在，不写死版本号。
11. **锁定可见效果的守卫同属索引。** 锁住玻璃、按压形变、菜单定位、弹窗宽度、层级带、转场时序等可见效果的回归测试，必须能从 §1 某条 ADR 的守卫列或分册对应节找到；新增此类守卫时同步登记。守卫在、索引里查不到，视为未完成。
12. **待建守卫如实标注。** 尚未建立的守卫只写「待建守卫 + 建议名 + 校验点」，不加代码引号（加了会被 `ArchitectureDocGuardTest` 当成已存在的守卫校验而失败），索引的守卫列同时写明建成前的人工评审看什么；守卫建成的同一提交里再改成正式引用。尚未建立的规则文件同理。
13. **行为规格的位置。** `openspec/specs/` 下的规格只记录「某项能力现在怎么表现」；本文与分册写「必须怎样、不许怎样」。规格与本文、规则分册、现网守卫不一致时，以本文、规则分册与现网守卫为准，改规格使其一致；不得拿规格当依据去改约束或放宽守卫。
14. **设计变更登记表同受约束。** [`design-change-ledger.md`](design-change-ledger.md) 与分册一样受 `ArchitectureDocGuardTest` 约束：引用的守卫类、规则文件必须存在，不写版本号，不另开 ADR 索引。

---

## 1. ADR 索引

「范围」列：**共同** = 三端都必须遵守（Android 已有守卫，Apple 落法见 §4–§13 各节「Apple 落法」与 Apple 分册）；**Android** / **Apple** = 只约束该端，细则在对应分册；**同步** = 多端数据同步，细则在同步分册。

| 编号 | 范围 | 决策 | 详细出处 | 守卫 |
|---|---|---|---|---|
| ADR-01 | 共同 | 最稳定的分层边界交给模块（Gradle / KMP 模块、Swift 包）；先冻结 `ui/unified/` 外向依赖 | 本文 §4 | `UnifiedModuleBoundaryGuardTest`、`UnifiedNoDataGuardTest` |
| ADR-02 | 共同 | 守卫按语法树 / 词法单元判断（Kotlin 用 PSI，Swift 用 SwiftSyntax）；源码文本断言用 `hasCode` / `hasText` | 本文 §5 | `KotlinAst` / `SourceMatch`（工具）；`SourceTextAssertionGuardTest`、`FunctionWindowGuardTest`、`SourceReadEntryGuardTest` |
| ADR-03 | 共同 | 不阻塞线程：禁 `runBlocking` / `GlobalScope`，协程挂所有者作用域；取消可传递；调度器构造注入（Swift 侧同理，见 §6） | 本文 §6 | `DispatcherInjectionGuardTest`、`MainThreadCoroutineGuardTest`、`CancellationPropagationGuardTest` |
| ADR-04 | 共同 | 页面状态契约：状态持有者只暴露只读状态，界面按生命周期订阅 | 本文 §7 | `ViewModelStateContractGuardTest` |
| ADR-05 | 共同 | 性能有预算、有度量：Compose 可跳过性只许变好；所有者关键路径埋点（唯一出口 `PerfTrace`，Apple 端映射系统 signpost）；设计变更合入前过性能闸门（冷启动、滚动帧、可跳过性前后对照） | 本文 §8 | `composeSkippabilityCheck`（Gradle 任务）、`PerfTraceOwnerGuardTest`；性能闸门为人工评审：对照 §8.3 的三份前后数据 |
| ADR-06 | 共同 | 端侧 AI 运行器契约：类型化输入输出、取消可传递、提示词有版本号 | 本文 §9 | `RunnerContractGuardTest`、`LlmTaskRouterFacadeGuardTest` |
| ADR-10 | 共同 | 一件事一个所有者（所有者表）；所有者在共享层，平台壳只渲染 | 本文 §3 | `NavigationSingleOwnerGuardTest`、`ProcessLifecycleCoordinatorGuardTest`、`VmDependencyDirectionGuardTest` |
| ADR-11 | 共同 | 依赖只在组合根装配（Android：AppContainer 只在 Graph / Factory；Apple：Swift 只有一个组合根） | `no-appcontainer-outside-graph.mdc`、`screen-no-appcontainer.mdc` | `DataLayerNoAppContainerGuardTest`、`RuntimeBindWiringGuardTest`、`SettingsScreenNoAppContainerGuardTest`、`UiNoAppContainerGuardTest` |
| ADR-12 | 共同 | `*Dependencies` / `*Runtime` / `*Stores` 字段上限 | 本文 §4.3 | `DependenciesSizeGuardTest` |
| ADR-13 | 共同 | 命名后缀表（Kotlin 与 Swift 同表） | 本文 §4.4 | `NamingConventionGuardTest` |
| ADR-14 | Android | 覆盖态不卸已挂载栏目（空 Box 铁律） | Android 分册 §A1、`navigation-single-owner.mdc` | `NavigationSingleOwnerGuardTest`、`InferenceTaskListScrollPolicyTest` |
| ADR-15 | Android | Overlay 在 blit 外、方案 C 玻璃、弹窗宽度 | Android 分册 §A2 | `OverlayLayerOutsideSnapshotBlitGuardTest`、`LiquidGlassBlurBackendAnrRegressionTest`、`UnifiedDialogWidthRegressionTest` |
| ADR-16 | 共同 | 视觉 / 动效 / 冻结边距不为性能问题降级（Android 见规则分册，Apple 见 Apple 分册 M01） | `anr-no-degrade-visual-motion.mdc` 及分册 | `AnrNoDegradeVisualMotionRegressionTest`、`InteractiveChromePressBlurNoTintOnlyRegressionTest`、`UnifiedTagPressTransformRegressionTest` |
| ADR-17 | 共同 | 文件行数预算只减不增（Swift 文件同样登记） | 本文 §12 | `FileSizeBudgetGuardTest` |
| ADR-18 | 共同 | 端云路由门面 + 能力一对一 Runner | `llm-task-router-facade.mdc` | `LlmTaskRouterFacadeGuardTest`、`DeepSeekCloudEngineGuardTest` |
| ADR-19 | 共同 | 用户可见文案走 Display Copy Gateway（Apple 端只用共享层产出的展示文案） | `code-standards.mdc` DCS 节 | `DisplayCopyGatewayGuardTest` |
| ADR-20 | 共同 | 产品面与 CLI 目录同步（三端共用一份命令目录；macOS 菜单命令与 CLI 同编号） | `app-cli-sync.mdc` | `CliAdapterSourceGuardTest` |
| ADR-21 | Android | 设置卡内行走 `UnifiedCardRow` | `settings-card-row.mdc` | `SettingsCardRowConventionTest` |
| ADR-22 | 共同 | 明确不引入的框架（Android：Hilt / Koin / Room / Compose Navigation / Haze；Apple：见 Apple 分册 M11） | 本文 §14 | 人工评审：`libs.versions.toml`、`app/build.gradle.kts`、`shared/*` 构建脚本与 Swift 包清单的依赖变更须对照本条 |
| ADR-23 | 共同 | 平台能力经接口注入；共享代码零平台假设；不写只有一端有实现的 `expect` | 本文 §4.5 | 人工评审：新增 `expect` / 平台接口时检查是否每个编译目标都有真实实现；共享模块建立后补 KotlinAst 守卫 |
| ADR-24 | 共同 | 设计令牌单一来源（间距、圆角、字号、动效、玻璃参数由同一份令牌文件生成两端常量）；覆盖面补全颜色、字体、阴影与高光、层级带、光效参数，并分基础值 / 语义令牌 / 组件令牌三级 | 本文 §4.6 | 人工评审：令牌生成器落地前，两端新增视觉常量须对照 `unified-components.mdc` 冻结表与 §4.6 的三级结构；落点守卫见 ADR-30 |
| ADR-25 | 共同 | 功能对等矩阵：用户可见功能在各端都有入口，平台专属能力显式登记 | 本文 §4.7 | 人工评审：矩阵文件与双向守卫落地前，新增功能须在评审中列出各端入口 |
| ADR-26 | 同步 | 同步就绪数据模型：实体稳定 ID、混合逻辑时钟、来源设备、墓碑、向量模型指纹 | 同步分册 §S1 | 人工评审：持久化结构变更须对照同步分册 §S1；`:shared:sync` 建立后补单测与结构守卫 |
| ADR-27 | 共同 | Kotlin ↔ Swift 互操作边界：只经官方 Swift Export 公开 API；Swift 不含业务规则、不直调原生推理接口 | 本文 §4.8 | 人工评审：Swift 守卫工具落地前，评审 Swift 代码的 import 与调用对象 |
| ADR-28 | 同步 | 配对、发现、传输与同步协议：加密广播发现、用户确认配对并落盘绑定、任意局域网自动重连、建连即同步 | 同步分册 §S2–§S5 | 人工评审：同步功能立项后补协议单测与互通测试 |
| ADR-29 | 共同 | 设计变更纪律：视觉 / 动效变更只经用户书面立项的「设计变更」进行，逐项授权、逐项登记；默认只换皮（只动令牌层与纯视觉层，功能、入口、所有者、状态契约、数据流不动）；入口与信息架构重组须同时满足四条才可并入（逐项点名并登记、功能基线不减、所有者纪律不变、数据层与 ViewModel 职责边界不变），未点名的保持现状；分批切换、不设运行时新旧开关；被守卫锁定的可见效果，守卫与实现同一提交更新 | 本文 §16.1、`design-change-ledger.md` | `CliAdapterSourceGuardTest`（产品面与命令目录双向对照）、`NavigationSingleOwnerGuardTest`；其余人工评审：登记表每项有授权出处、同一提交不混视觉与状态改动、锁值守卫与实现同步；`DesignChangeLedgerGuardTest`（校验点见 §16.1） |
| ADR-30 | 共同 | 视觉常量落点：颜色、字体、圆角、阴影、动效规格只在令牌层与纯视觉层定义；业务 UI 层与页面层不写这些字面量，存量按文件冻结只减不增 | 本文 §16.2 | `DesignTokenLiteralGuardTest` |
| ADR-31 | 共同 | 动效规格单点：每类系统级动效只有一份规格与一个实现；转场时长与性能保护窗、重内容错峰、快照冻结窗同源同改；常驻动画有空闲纪律 | 本文 §16.3 | `TransitionGateTest`、`UiProtectionWindowBoundedTest`、`ChildPaneArticlePopTransitionGuardTest`、`UnifiedPanelSheetMotionTest`、`HomeFeedListMotionPolicyTest`、`UnifiedListAnimationsTest`、`UnifiedSkippableMotionTest`、`MotionSpecSingleSourceGuardTest` |
| ADR-32 | Android | 浮层体系单点：菜单 / 弹窗 / 面板的定位、归属栏、边界钳制、层级各只有一个决策点；浮层从触发点展开时只影响动画原点，不改定位与归属规则 | Android 分册 §A8 | `MenuCornerAlignmentTest`、`UnifiedMenuOverlayStateTest`、`MenuSplitPaneBackdropRegressionTest`、`UnifiedMenuInteractionTest`、`GlassZBandContractTest`、`UnifiedDialogWidthRegressionTest`、`OverlayLayerOutsideSnapshotBlitGuardTest` |
| ADR-33 | 共同 | 手势组件化：下拉刷新、滑动操作、跟手返回、拖拽等手势各只实现一次；手势只产生事件，结果由对应所有者决定，不得成为第二个导航 / 滚动 / 面板 / 刷新所有者 | 本文 §16.4 | `UnifiedPanelHandleGestureGuardTest`、`SwipeCollapseTest`、`InteractiveChromeTapGestureStabilityRegressionTest`、`NavigationSingleOwnerGuardTest`、`GestureOwnershipGuardTest` |
| ADR-34 | Android | 玻璃采样与光效单一后端：背板模糊只走 Kyant Backdrop 并经采样会话按角色解析；按压光晕、环境光等光效只经统一光效层；页面层与业务 UI 层不自建着色器、采样源、常驻绘制层 | Android 分册 §A10 | `GlassSampleBridgeContractTest`、`NestedGlassSampleSourceGuardTest`、`V14803GlassSampleArchGuardTest`、`LiquidGlassBlurBackendAnrRegressionTest`、`SolutionCNoHazeEffectInFadeTest`、`HdrGlowOverlayCoordinatorTest`、`LightEffectSingleBackendGuardTest` |
| ADR-35 | Android | 交互反馈唯一实现：可按压元素的缩放、形变、光晕、抬升只经统一交互 chrome；开关、滑条、底栏岛只在现有液态配方上扩参数，不另起实现 | Android 分册 §A9 | `TagButtonHostEquivalenceContractTest`、`CatalogLiquidControlsRegressionTest`、`BottomCapsuleIslandSamplingRegressionTest`、`BottomCapsuleBarChromePolicyTest`、`InteractiveChromeTapGestureStabilityRegressionTest`、`UnifiedInteractiveChromeElevateTest`、`UnifiedTagClipEscapeOwnershipRegressionTest` |
| ADR-36 | Android | 大屏双栏：栏宽与间距只取自适应布局令牌；浮层归属触发它的那一栏；跨栏过渡不卸载、不重建任一栏；转屏与分割线拖动不在组合阶段读几何 | Android 分册 §A11 | `MenuSplitPaneBackdropRegressionTest`、`AdaptivePaneDividerDragCompositionGuardTest`、`LandscapeHomeSplitHostGuardTest`、`OrientationPaneReconcileTest`、`RotationPageStatePreserverTest`、`AdaptivePaneWidthStoreTest` |
| ADR-37 | Android | 调试包读屏再点：每次观察带上屏上每个节点的文字、位置、状态和含义；点按按这个位置走仿真手指；正式包不登记、不采位置 | 本文 §17；Android 分册 §A14 | `CliScreenReadGuardTest`、`CliAdapterSourceGuardTest` |
| ADR-M01 | Apple | 液态玻璃只用系统能力，不为性能降级 | Apple 分册 M01 | 人工评审：Swift 守卫工具落地前，评审 `glassEffect` 用法与禁用替代 |
| ADR-M02 | Apple | 统一组件有合适的系统设计组件时以其为底座封装、风格跟随平台；与 Android 按功能语义对应而非视觉复刻；页面只用封装后的统一组件 | Apple 分册 M02 | 人工评审：有合适系统组件却自绘、页面直接用未封装系统控件、两端组件对应关系未登记 |
| ADR-M03 | Apple | Swift 并发：严格并发检查、禁止阻塞等待、任务挂所有者、取消桥接到 Kotlin | Apple 分册 M03 | 人工评审：编译器严格并发检查 + 评审禁用 API |
| ADR-M04 | Apple | 窗口与场景：窗口状态不参与导航真相（macOS） | Apple 分册 M04 | 人工评审：评审 Scene 与导航状态来源 |
| ADR-M05 | Apple | 菜单命令与快捷键：每个菜单项对应一条 CLI 命令（macOS） | Apple 分册 M05 | 人工评审：对照 CLI 目录 |
| ADR-M06 | Apple | 后台与节能：长任务只经保活所有者开系统活动并及时结束；macOS 提供菜单栏常驻面板，关窗后继续后台运行 | Apple 分册 M06 | 人工评审：评审 `ProcessInfo` activity 调用点、菜单栏面板是否只订共享状态并登记 CLI 命令 |
| ADR-M07 | Apple | 滚动位置与 Android 同口径：进程内记忆，杀进程回默认位置 | Apple 分册 M07 | 人工评审：评审滚动状态存放位置 |
| ADR-M08 | Apple | 本地网络隐私声明与权限判定 | Apple 分册 M08 | 人工评审：评审 `Info.plist` 与权限状态来源 |
| ADR-M09 | Apple | 签名与分发：Hardened Runtime 必开，App Sandbox 首版起启用、只开实际用到的授权，DMG 只经仓库脚本产出 | Apple 分册 M09 | 人工评审：评审签名配置、授权清单与打包脚本 |
| ADR-M10 | Apple | 敏感数据与密钥只进 Keychain；大模型加载前按内存与热状态判定 | Apple 分册 M10 | 人工评审：评审存储位置与加载判定调用 |
| ADR-M11 | Apple | Apple 端明确不引入的框架 | Apple 分册 M11 | 人工评审：评审 Swift 包清单依赖变更 |
| ADR-M12 | Apple | 平台条件编译只在壳层或每页一个适配文件；布局按尺寸类写，为 iOS 复用打基础 | Apple 分册 M12 | 人工评审：评审 `#if os(...)` 出现位置 |

---

## 2. 总原则

1. **一件事一个所有者。** 禁止再开旁路（第二套导航、第二套滚动、第二套全文抓取、第二套入队、第二套详情 overlay、平行滚动键、第二套埋点）。
2. **先立守卫再搬家。** allowlist 只许删、不许加。
3. **搬家不是重写。** 结构改动与行为改动不混在同一步；搬家前有 characterization / 现网守卫锁行为。
4. **不做「补 MVVM」运动。** 立所有者 + 手写 `*Dependencies` + `Factory`；状态形状按 ADR-04 收口，不引框架。
5. **真落地，不 greening。** 禁止抬预算、禁止机械拆 `Part`、禁止空 `catch`、禁止把违规文件加进白名单假装达标。
6. **视觉 / 动效 / 冻结边距一行不减。** 禁止以 ANR、卡顿、SIGSEGV 为由关玻璃、tint-only、拆按压回弹、改 chip 冻结 dp。ANR 走 ADR-03 / ADR-05 的架构正修。Apple 端同理：禁止为性能关系统液态玻璃、改纯色、去掉弹簧与按压缩放。经用户书面立项的设计变更按 §16.1 办理，同样不得借机关玻璃、降模糊、去回弹、缩小按压形变；冻结值仍须用户在同一条消息内点名数值才可改。
7. **业务只写一次。** 业务规则、文案格式化、AI 编排、同步模型只在共享层实现；平台壳只做「状态 → 渲染」「操作 → 事件」与平台能力实现，禁止在 Swift 或 Android 界面层再写一份业务判断。
8. **多端功能对等。** 新功能默认在所有已立项客户端落地（现为 Android + macOS）；只在一端提供的能力必须在功能矩阵里登记为平台专属并写明原因。
9. **为后续端打基础，但不写空实现。** 尚未立项的端（iOS）只要求共享代码与 Apple 共用包能编译通过；禁止为它写占位实现、空 `actual`、空页面。
10. **换皮不换骨。** 设计变更默认只改「长什么样、怎么动」，不改「有什么、放在哪、谁负责」。入口与信息架构重组只有在「用户逐项点名并登记、功能基线不减、所有者纪律不变、数据层与 ViewModel 职责边界不变」四条同时满足时，才可作为设计变更的一部分（ADR-29，§16.1）；未点名的入口与结构一律保持现状。新增或删除业务能力不属于设计变更，须单独立项并获书面授权。
11. **视觉也只有一个出处。** 一种颜色、一种圆角、一类动效、一种按压反馈、一套浮层定位只定义一次；页面拿来用，不自己再造一份（ADR-30 / 31 / 32 / 35）。

### 对原审计方案的现行修正（必须按这个）

| 原方案 | 现行 |
|---|---|
| 滚动位置进 `AppShellNavigationViewModel` 的 SavedStateHandle，杀进程恢复滚动 | **滚动禁止写 SSH / `shell_scroll_*`。** 滚动走 `AppShellScrollStore`（进程内 Map + epoch）。杀进程 / 冷启动后所有滚动回默认位置；子级页退出后再进同一子页也回默认位置 |
| `LocalPaneActive=false` 时可卸栏目换组合成本 | **切走 TAB / overlay 盖住：只卸 HDR Surface、视频，并让位系统返回与回顶。禁止把已挂载栏目卸成空 `Box`** |
| Factory 允许直读 `AppContainer` 装配 | 配置导入导出 Factory 只订 `ConfigExportImportGraph.require()`，文件内零 `AppContainer`。其它 Factory 仍可是装配点，但能收进 Graph 的进程口优先收进 Graph |

原审计 Q4 阶段表（Home 身体再拆、图片渲染 4→2、Router 再瘦、通用注册表再造）**不得**当作后续需求的默认开工项；要动须单独立项并获书面授权。

---

## 3. 所有者（ADR-10）

后续需求只能把逻辑放进对应所有者；禁止 Screen / 其它 VM / data 层再写一份。

| 层 | 所有者 | 唯一拥有 | 不许 |
|---|---|---|---|
| 依赖装配 | `AppContainer` 作 Graph 入口；`core/graph/*ProcessGraph` + `bind*Runtime` | lazy 装配；`XxxGraph.require()` 给调用方 | `data/` `util/` `service/` 出现 `AppContainer` 标识符；在 data 层写 `bind*(container: AppContainer)` |
| 进程生命周期 | `ProcessLifecycleCoordinator` | 保活 / idle 卸载 / 冷启动 bootstrap / prune / batch 取消；进程级协程作用域 | 在 `AppContainer` 里 `appScope.launch` 业务；`GlobalScope` |
| App 壳导航 | `AppShellNavigationViewModel`（Activity 级） | `selectedTab` / `openSubPage` / 设置与播客 `ChildPaneStackState`；CliHost.currentRoute 读 typed state | Screen `rememberSaveable` 持 tab/sub；MainActivity 再生产 `rememberChildPaneStack`；文章/面板所有者给 tab/sub 赋值 |
| 滚动 | `AppShellScrollStore` + `AppShellScrollKeys` | 设置 L2 / 文章窗格 / 子栈列表滚动快照（进程内） | 滚动写 SSH；验证页私有 `rememberLazyListState` / 平行 key；首页 Feed 跨进程恢复旧下标 |
| 面板 | `PanelCoordinatorViewModel` + `LocalPanelCoordinator` | 面板栈：类型 + 数据 + dismiss | 面板持 Tab；Screen 为卸列表去订 `panelDisplayFraction` |
| 文章会话 | `ArticleSessionViewModel` + `ArticleSessionCoordinator` + `ArticleContentEngine` | 开/关篇、blocks、翻译、WAF 入队；正文单入口 Engine | Screen 入队；第二套全文抓取；WebView 直接落库 |
| 搜索 | Activity 级 `HomeSearchViewModel` | `SearchState`、关键词 + 语义搜索 | Home 再持搜索流水线；结果页吃 dump 列表；直调 `MnnNative` |
| 播客播放 | `PodcastPlaybackCoordinator` | play / pause / seek / progress；进度单一真相 | Screen/列表 VM 直读 `podcastDataStore` 做播控 |
| 端云路由 | `LlmTaskRouter` 只做门面 | 路由、加载、`generateWithTimeout` / `invokeCloud` / 进度标签 | 往 Router 塞 prompt / 分批 / JSON 修复 / 质量门 / 排队 / 落库 |
| 能力流水线 | `data/llm/<capability>/*Runner` | 能力一对一；运行器契约见 ADR-06 | 打包成族；调用方订 `Router.generateX` |
| 争用档位 | `NativeInferenceContentionPolicy` | Embedding × 主 LLM 同档才 `waitForGenerationIdle` | 散落「只看 Embedding 是否 NPU」 |
| 持久化 / 导入导出 | `ExportableStore` 注册表 + `ConfigExportImportRuntime` | schemaVersion 分派；未知 store UI 报跳过；店清单只在 Graph 装配一次 | VM/Factory 再枚举店；静默跳过未知项 |
| 人机验证 | `ArticleWafUnlockPolicy`（决策）+ Coordinator（入队）+ Engine（落盘） | 何时跑写成 Policy | Screen / AnimatedBody 入队；Resolver 决策核 |
| 全屏图库 | 源只包图；chrome 是 `layerBackdrop` 兄弟 | Gallery 单真相 | chrome 挂进源；overlay 挂进 Home 快照 blit Box |
| 推理任务详情 | 横竖屏都走 `settingsChildStack.pushInferenceTaskDetail` + `ChildPaneStackOverlay` | 与 HDR/文章 L3 同一套 | 列表内再叠竖屏详情；私有滚动键 |
| 用户可见文案 | `DisplayCopyGateway` + `DisplayText` / `DisplayAnnotatedText` / `DisplayRichText` | 格式化唯一入口 | Screen/business/unified 直调 Formatter；display 包装外裸 `Text` 展示业务文案 |
| 埋点 | `util/perf/PerfTrace` | 系统 Trace 唯一出口（`LS.` 前缀） | 直接 `android.os.Trace` / `androidx.tracing`；第二套埋点工具 |
| 设计令牌 | `ui/theme/`（主题入口、颜色、字体、形状）+ `ui/adaptive/AdaptiveLayoutTokens`（大屏栏宽与间距）+ `core/motion/`（转场与保护窗时长）；统一组件自身的尺寸常量留在 `ui/unified/` 对应组件文件 | 视觉常量的定义处（ADR-24 / ADR-30） | 业务 UI 层 / 页面层再写同义数字；第二个主题入口 |
| 转场时序 | `core/motion/ArticleTransitionTiming` + `UiProtectionWindowPolicy` | 详情进出场时长、重内容错峰、快照冻结窗、保护窗尾巴（ADR-31） | 页面自定转场时长；只改时长不核对同源的错峰与保护窗 |
| 交互反馈 | `ui/unified/chrome/` 的统一交互 chrome | 按压缩放、形变、光晕、抬升（ADR-35） | 组件或页面自写按压缩放、涟漪、光环 |
| 浮层定位 | `UnifiedMenuOverlayState`（唯一活动菜单 + 二级菜单槽）+ `resolveMenuCornerAlignment`（对齐）+ `resolveMenuSplitPaneSide`（归属栏） | 菜单弹出侧、共享角、归属栏、二级菜单位置（ADR-32） | 调用方用偏移量自行摆位；第二套定位策略 |
| 首页刷新 | `HomeViewModel`（命令 `home.refresh` / `home.refresh.cancel` 对应的入口） | 发起刷新、取消刷新、刷新状态 | 手势组件绕过它发起抓取；手势组件自持「正在刷新」状态（ADR-33） |

Nav 只读 Article / Panel 的 StateFlow，**反向禁止**。`presentationTab` 由 Nav 在开文章时传参。

**多端口径**：上表所有者随多端计划迁入共享层后仍是**唯一**所有者，Apple 端直接订阅同一个所有者，禁止在 Swift 侧再建导航、滚动、面板、文章会话、搜索、播放、路由、埋点的第二个所有者。表中带 Android 实现细节的列（`SavedStateHandle`、`rememberSaveable`、`layerBackdrop`、`ChildPaneStackOverlay` 等）是 Android 落法；Apple 落法见 Apple 分册。新增同步相关所有者见同步分册 §S6。

---

## 4. 分层、注入与模块边界（ADR-01 / 11 / 12 / 13）

### 4.1 UI 三层

| 层 | 包 | 允许 | 禁止 |
|---|---|---|---|
| unified | `ui/unified/` | 纯视觉 Composable | `import data.*`；新增对 app 其它包的依赖（见 4.2） |
| business | `ui/business/` | SummaryCard、洞察卡、UnifiedImage 回调绑定、推理任务标签、Panel Content | 把业务标签塞回 unified |
| Screen | `ui/screens/` 等 | 只订**本页** ViewModel | 直读 `AppContainer` 拿页面数据（豁免见 `screen-no-appcontainer.mdc`） |
| Panel 壳 | `ui/components/`（`UnifiedPanel.kt` 及同前缀的面板壳拆分文件） | GlobalPanel 壳 + `LocalPanelCoordinator` | 业务 Content 放回壳文件；往该目录放面板壳以外的组件 |

有 Unified 必用；Material 禁用映射见 `code-standards.mdc`。视觉常量能写在哪一层、设计变更能改到哪一层，见 §16.2。

**Apple 对应分层**（同一套职责，包名不同）：

| 层 | Android | Apple | 规则 |
|---|---|---|---|
| 纯视觉组件 | `ui/unified/` | Swift 包 `LightSpotDesign` | 不依赖业务包；需要业务能力时由调用方注入 |
| 业务 UI | `ui/business/` | Swift 包 `LightSpotFeatures` 内业务组件目录 | 业务标签 / 卡片不得放回纯视觉层 |
| 页面 | `ui/screens/` | `LightSpotFeatures` 页面目录 | 只订本页状态持有者 |
| 平台壳 | `MainActivity` / 导航壳 | macOS App 目标（窗口、菜单、Dock） | 只做装配与平台能力，不写业务 |

依赖方向：页面 → 业务 UI → 纯视觉组件 → 共享框架；纯视觉组件不得依赖业务 UI 与页面。

### 4.2 Gradle 模块边界（ADR-01）

**决策**：分层边界最终由模块依赖方向和 `internal` 可见性保证，而不是靠文本守卫。现在工程只有 `:app` 一个模块，边界全部靠守卫维持。

**多端口径（2026-10-22 修订）**：多端建设已立项（见文首计划），「出现第二个使用方」这一重新评估条件已满足，抽模块改为**按多端计划执行**：先抽 KMP 共享模块，方向只能是 `:shared:core` → `:shared:data` → `:shared:sync` → `:shared:ai` → `:shared:presentation` → 各端应用；共享模块的 `commonMain` 禁止 import 任何平台包。计划各阶段进入前仍须用户书面授权；授权前维持现状（单 `:app` + 下列守卫）。搬家按「先只搬文件、不改行为」执行，守卫锚点随结构迁移、与搬家同一提交，禁止删守卫换绿。下文「暂缓」评估保留为单 Android 时期的决策记录。

**目标模块图**（方向只能从上往下依赖）：

| 目标模块 | 来源 | 抽出前提 |
|---|---|---|
| `:core:designsystem` | `ui/unified/`（含 `ui/theme`、`ui/adaptive` 中纯视觉部分、`core/motion`） | 已满足：`UnifiedModuleBoundaryGuardTest` 冻结清单为空；**暂缓抽出** |
| `:core:display` | `util/display/` 纯文本核心 6 文件（文章层扩展留 app） | 已满足：不依赖 `data.*` / `ui.*`（守卫锁定）；**暂缓抽出** |
| `:core:data` 等 | 视后续立项 | 各自先立外向依赖冻结守卫 |
| `:app` | 其余全部 | — |

**第一块是 `ui/unified/`。** 对 `cli` 的依赖已清零：命令行观测改走 unified 自有钩子 `ui/unified/observe/UnifiedObserveHookStore`（`unifiedHitIf` / `unifiedListViewport` / `unifiedChromeOcclusion` 等），由 `cli/CliUnifiedObserveBinding` 在 Application 初始化时安装，正式包不装修饰符钩子、零额外开销。对 `util/display` 的依赖已合规化：`DisplayCopyGateway` 拆成纯文本对象 + 文章层扩展函数，纯文本核心 6 个文件（`DisplayTextKind` / `DisplayCopyGateway` / `DisplayCopyFormatter` / `DisplayCopyCache` / `DisplayCopyProtectedTokens` / `DisplayCopyHighlight`）作为 `:core:display` 预备层、禁止依赖 data / ui，unified 只许依赖它们（守卫 `displayCore_hasNoDataOrUiDependency` / `unified_usesOnlyDisplayCore`）。`ui/theme` 全部 3 文件与 `ui/adaptive` 中不依赖业务的 4 个布局文件（`AdaptiveLayoutTokens` / `AdaptivePaneDividerLayout` / `ListUnderNavigationRail` / `PaneCompositionLocals`）列为 `:core:designsystem` 预备层（守卫 `designSystemPrep_hasNoBusinessDependency`），unified 依赖其中声明的符号即合规。转场与保护窗时长常量下沉到 `core/motion/`（`ArticleTransitionTiming` / `UiProtectionWindowPolicy`，零 import 纯常量，`NavTransitions` / `UiPerformanceCoordinator` 只做同名转引），同列预备层。调试开关、首页 TAB 对账 log、HDR 光晕功耗遥测改由 `ui/unified/UnifiedHostHookStore` 承接，`ui/UnifiedHostHookBinding.installUnifiedHostHookStore()` 在 Application 初始化时按 `BuildConfig.DEBUG` 装配，未装配即关闭 / 空操作；`TagPaginationStore` 搬入 unified（面板外壳读它）；空壳 `UnifiedShellPanelOverlay` 已删。**外向依赖冻结清单已清零**。规则：

- 外向依赖由 `UnifiedModuleBoundaryGuardTest` 按「文件 -> 被依赖类」冻结，现为空集；任何新增即失败。
- 新的 unified 代码需要业务能力时，用参数 / 回调 / `CompositionLocal` 由调用方注入，不得 import app 其它包。
- 抽 `:core:designsystem` / `:core:display` **暂缓**（2026-10-20 评估）：边界已由空集守卫 + 预备层守卫锁住，抽模块只把报错从单测提前到编译；构建增量收益未经实测；成本是数百个源码守卫写死的 `app/src/main/java/.../ui/unified/` 路径、`R` / 预览 / Compose 编译配置 / Baseline Profile / 混淆规则全部要搬，且大规模搬家易误碰液态玻璃与按压动效。期间保持「守卫守边界」。
- 重新评估触发条件（满足任一即可立项）：实测增量构建（只改 app 层一行）明显拖慢开发；出现第二个使用方（另一个应用或模块要复用统一组件）；边界守卫频繁被绕过或维护成本明显上升。立项仍须单独书面授权，按「先只搬文件、不改行为」执行，搬完跑 4 个防动效回退测试与全量单测；抽完由模块依赖方向接管该守卫，守卫随之删除。

### 4.3 AppContainer 与注入（ADR-11 / 12）

| 位置 | 规则 |
|---|---|
| `data/` `util/` `service/` | 代码里**不得出现** `AppContainer` 标识符；allowlist 已是空集 |
| `bind*Runtime` | **只能**放 `core/graph/`，由 `ProcessGraphBindings` 三阶段清单调用 |
| `*Screen` | 只订本页 VM；豁免仅三条（见 `screen-no-appcontainer.mdc`） |
| `*ViewModel` 身体 | 剥 companion 后零 `AppContainer`（含首页拆分文件）；装配只在 Factory / `fromAppContainer` |
| `*ViewModel.Factory` | 允许装配；能订 Graph 的必须订 Graph |
| 新依赖 | 构造注入；每个 `*Dependencies` / `*Runtime` / `*Stores` 字段数上限见 `DependenciesSizeGuardTest`，超出即证明宿主还要拆；禁止 `val x get() = bag.x` 把袋子铺回外层 |
| 协程调度器 | 新代码的 `CoroutineDispatcher` / `CoroutineScope` 经构造注入（见 ADR-03） |

### 4.4 命名（ADR-13）

新类只许后缀：`Runner` / `Coordinator` / `Scheduler` / `Policy`·`Gate` / `Store` / `Repository` / `Engine`，外加例外 `Cache`（进程内查找）、`Warmup`（冷启动一次性预计算）、`Migration`（`core/migration` 版本步骤）。禁止新增 `UseCase` / `Helper` / `Manager` / `Util` / `Rules`（行为对象）后缀；值对象 `data class` 不套此表。

「何时跑 / 要不要跑」写成纯策略对象（零 IO、可单测），范本：`NativeInferenceContentionPolicy`、`ArticleWafUnlockPolicy`、`HomeForegroundPipeline`。

Swift 类型沿用同一张后缀表；值类型 `struct` / `enum` 不套此表；Swift 侧只为界面适配新建的类型用 `View` / `Adapter` 后缀（只做共享状态到视图的转换，不含业务）。

### 4.5 平台能力接口（ADR-23）

- 共享代码（`commonMain`）不得出现单一平台语义（窗口、菜单、Activity、前台服务、常驻后台、Dock 等）。需要平台能力时，在共享层声明接口，由平台在组合根注入实现。
- 平台能力清单（以实现为准）：文件与目录、偏好存储路径、网络状态、电源与热状态、密钥存储、后台执行与保活、媒体播放会话、系统语音合成、图片解码、日志、埋点、调试命令行传输、局域网发现与传输。
- `expect` / `actual` 只用于所有编译目标都有真实实现的基础能力；**禁止**写「只有某一端有 `actual`、其余端空实现或抛异常」的 `expect`。
- Apple 共用实现放 `appleMain`（只用 macOS 与 iOS 都成立的系统框架）；只属于 macOS 的实现放 `macosMain` 或 Swift 壳层。iOS 未立项期间，iOS 编译目标只做编译校验。

### 4.6 设计令牌（ADR-24）

- 间距、圆角、字号、动效时长与曲线、弹簧参数、按压缩放、玻璃参数由同一份令牌源文件生成 Kotlin 与 Swift 常量；两端代码只引用生成的常量，不得另写同义数字。
- 令牌分两类：**共同语义令牌**（内容区间距、卡片圆角、品牌色、列表进出动效时长等，两端同值）与**平台令牌**（同一语义在各平台的取值，允许不同，以贴合平台设计规范）。Apple 端以系统组件为底座的统一组件（Apple 分册 M02）沿用系统自带尺寸与反馈，不强套 Android 数值；LightSpot 自绘组件使用令牌。
- `unified-components.mdc` 冻结表的数值在令牌生成器落地后改为从令牌生成，冻结规则同样约束令牌源文件。
- **覆盖面补全**：除上面列出的各项，颜色（明暗两套，含页面、卡片、顶栏底色）、字体族与字重、阴影与高光、层级带、光效参数（按压光晕、环境光等）同属设计令牌，受同一规则约束。
- **三级结构**：
  - 基础值：原始色板、字号阶、间距阶、时长阶。只被语义令牌引用，统一组件与页面不直接用。
  - 语义令牌：按用途命名（内容区底色、卡片圆角、详情转场时长）。统一组件、业务 UI 与页面只认这一级。
  - 组件令牌：某个统一组件自己的尺寸、内边距、动效规格，定义在该组件文件内，取值来自语义令牌或冻结表锁定的数值。
- **改值只改一处**：换一个视觉取值只改令牌定义处。一处视觉改动要同时改多个页面文件，说明这个值没有收进令牌——先收口，再改值。
- **令牌生成器落地前**：Android 端令牌的现行落点见 Android 分册 §A13；Apple 端在 `LightSpotDesign` 内集中定义。两端新增语义令牌时同步登记对应关系。
- 冻结值是令牌的一部分：改冻结值仍须用户本轮书面点名（`unified-components.mdc` 的例外条款不变）。

### 4.7 功能对等矩阵（ADR-25）

- 机器可读的功能矩阵列出每个用户可见功能在各端的入口；Android 以 `CliProductSurface` 为准，Apple 以页面注册表为准，双向对照。
- 平台专属能力（如 Android 1px 保活层、macOS 菜单栏与多窗口）显式标注「平台专属」并写原因；未立项的端整列标「未立项」，不参与校验。

### 4.8 Kotlin ↔ Swift 互操作边界（ADR-27）

- Swift 只经 Kotlin 官方 Swift Export 生成的公开 API 访问共享层；不使用 Objective-C 头文件桥接，不引入第三方桥接工具。
- 共享层对 Swift 公开的状态用不可变、可穷举的类型（`data class`、sealed 层级）；挂起函数映射为 `async`，`Flow` 映射为异步序列。
- Swift 不含业务规则；Swift 不直接调用原生推理接口（MNN C API），只经共享层引擎接口。
- Swift 取消（`Task` 取消、视图消失）必须传到 Kotlin 挂起函数，取消语义与 ADR-03 一致。

---

## 5. 守卫写法：看语法结构（ADR-02）

**决策**：新守卫按 Kotlin PSI 语法树判断导入、调用、声明、修饰符，不再用 `contains` / `substringAfter` 搜字符串。

- 入口：测试源集 `test/guard/KotlinAst.kt`。解析器是 `kotlin-compiler-embeddable`，版本 `version.ref = "kotlin"`，与工程 Kotlin 永远同版本；**不引入**第三方架构测试库。
- 好处：注释和字符串字面量天然不参与（例如注释里写「不要用 runBlocking」不会误报）；按调用、引用、类型判断，改名换行不影响识别。
- 读文件仍经 `SourceGuard`（路径定位、allowlist 精确比较），`GuardInventoryTest` 继续要求守卫引用它。
- 现有文本守卫：**只减不增**。改到某个文本守卫时，顺手改成 `KotlinAst` 写法是允许的（防回归意图不变、不放宽）。已迁移：import / 标识符类守卫（`UnifiedNoDataGuardTest`、`DataNoUiImportGuardTest`、`UiLlmTaskRouterImportGuardTest`、`VmDependencyDirectionGuardTest`、`UiNoAppContainerGuardTest`、`DataLayerNoAppContainerGuardTest`），迁移时以「注释提及放行 / 真实引用报错」做反向验证。第二批（函数体写法类）：`HomeScreenSubscriptionGuardTest` 全量、`HomeUserPathCharacterizationTest` 分流段、`CandybarPortraitLockGuardTest` 视频页、`CliAdapterSourceGuardTest` 视口 / 遮挡段、`PodcastFullscreenAndCloudLockTest` 云端段——函数按名定位（`KotlinAst.function`），不再 `substringAfter/Before` 截窗；断言注释原文的锚点改为结构检查。`GuardInventoryTest` 认 `KotlinAst.` 为合规读源方式。第三批（截窗类）：`ColdStartWorkPolicyTest` / `InboxTriageCloudTransportGuardTest` / `ColdStartTabAndFeedCardGuardTest` / `ColdStartMigrationGateTest` / `HomeAiHeapUiGuardTest` / `NestedGlassSampleSourceGuardTest` 共 48 处「`substringAfter("fun 甲").substringBefore("fun 乙")`」函数窗口改为 `KotlinAst.functionTail(源码, "甲")`（按名定位，终点停在本函数末尾）；结束标记落在函数体内的子窗口保持原样。第四批：其余 59 个文件约 100 处函数截窗全部迁完；有意连带后续辅助函数的「不得出现」类断言改用 `KotlinAst.functionSpan(源码, 甲, 乙)`（按语法树取甲参数表起至乙声明前），保留原检查范围。迁移中发现 13 处起始锚点早已失效（`private fun` 已改 `internal fun`，`substringAfter` 找不到即返回整份文件）、1 处结束锚点函数已不存在，均改为按名定位或整文件检查。`FunctionWindowGuardTest` 按语法树禁止测试源集再出现「`fun` 截到 `fun`」，冻结清单为空。
- 读源默认去注释：`SourceGuard.read` / `readExact` / `readFamily` / `readAll` / `readSourceSetEntry` / `relativePaths` / `hitsOutsideAllowlist` 经 `KotlinAst.codeOnly` 返回去掉 `//`、`/* */`、KDoc 后的代码（换成等行数换行，行号与缩进不变），注释里提到符号不能让正向断言通过。守卫本意就是锁注释 / KDoc 约定时显式用 `SourceGuard.readRaw`。切换时 23 个用例变红：锁注释原文的改 `readRaw`；拿注释当截取锚点的改真实代码锚点；全屏 HDR 三处原以「禁止 underlay」注释存在冒充禁止，改为结构断言（文章页族不构造 `UltraHdrGLSurfaceView(`、`syncFullscreenHdrStillUnderlay` 只 `removeView(legacy)` 不 `addView`），播客服务改为锁 `startupGate.awaitReady()` 先于引擎创建。自测 `SourceGuardCodeOnlyTest`。测试里直接 `File.readText()` 的 155 个文件 543 处同步改为 `File.readCode()`（`test/guard/SourceCodeRead.kt`，`.kt` 去注释、其它扩展名原样；读资源 `URL` 的 HTML 样本保持 `readText()`）。切换后 14 个用例变红：10 个是注释锁，改为显式读原文；4 个是真问题——`UnifiedPanel` 顶栏死区守卫一直只匹配到 KDoc（真实调用是小写 `unifiedOverlayBelowTopBarDeadZone()`），`UnifiedTag` 的 DenseTag 采样策略同样只在 KDoc（改锁 `chromeProfile.usesLiveBlurSampling()` + `UnifiedSelectableLargeTag` 传 `DenseTag`），14903 迁移守卫要求的 `config_import_schema_v14903` 已于 B5 删除（改为禁止重新登记），HDR 光晕「不随 HDR 开关卸载」改为结构断言（`HdrGlowOverlayRootApi34` 内 HDR 门只驱动 `setActive`，不得 `if` 包挂载）。`UnifiedDialog` 顶栏死区经产品确认以现有代码为准：弹窗遮罩铺满盖住顶栏，守卫改为禁止弹窗挂 `unifiedOverlayBelowTopBarDeadZone`（该钳制仅属 `UnifiedPanel`），`UnifiedDialog` KDoc 同步改正。`SourceReadEntryGuardTest` 冻结仍直接 `readText()` 的测试文件（只许删）。
- 第五批（存量文本断言清理）：对源码文本的 `contains("…")` / `"…" in 源码` 全部改为 `hasCode`（`test/guard/SourceMatch.kt`：Kotlin 词法单元匹配，只看代码，空白 / 换行 / 尾逗号无关，字符串字面量里的同名文字不算命中，首尾单元按后缀 / 前缀保留子串语义）或 `hasText`（只看字符串字面量内容：文案、日志 tag、存储键）。截出的片段回到最近显式读过的完整源码定位，按完整源码词法取区间，切在字符串中间也不认反。接收者是否源码由 `SourceReceiverAnalyzer` 按语法树追溯（局部 / 类级 val、`by lazy`、本文件辅助函数、保持字符串的变换、拼接、`if` 分支、`let` 参数、源码集合元素、按行拆分），读 `.md` / `.kts` / `.toml` / `.cpp` / shell 等非 `.kt` 文件不算。共迁移 229 个测试文件：4198 处 `hasCode`、197 处 `hasText`（不含 `SourceMatch` 自身实现与自测）；片段含换行或首尾空白的排版断言（12 处）保持 `contains`。其余 1466 处 `contains("…")` 是运行结果断言、非 `.kt` 文件、列表成员判断、语法树导出字符串或显式读原文的注释锁，不属源码文本断言。`SourceTextAssertionGuardTest` 用同一追溯器禁止源码接收者再出现裸 `contains`（冻结清单为空）。反向验证：调用拆多行加尾逗号守卫仍过；真实调用挪进日志字符串守卫即红。
- 锚点跟结构走、禁止日历炸弹等写法约定仍见 `unit-test-guard-conventions.mdc`。
- **Swift 侧（Apple 落法）**：守卫用 SwiftSyntax 按语法树判断（与 `KotlinAst` 对称，放在 Apple 测试目标内），检查 import 方向、禁用 API、条件编译出现位置、Swift 是否直调原生推理接口；SwiftLint 只管格式与简单规则，结构性规则一律走语法树。Swift 守卫工具落地前，Apple 端 ADR 一律「人工评审」。
- **共享模块搬家后**：Kotlin 守卫读源路径随文件迁到 `shared/*`，`SourceGuard` 需支持多源集根目录；不得因路径变化删守卫或缩小扫描范围。

---

## 6. 主线程与协程（ADR-03）

**决策**：不让任何线程被协程卡住等待，不让任何协程脱离所有者生命周期。这是 ANR 的正向架构约束，与「不降视觉 / 动效」并行。

必须：

- **禁止 `runBlocking`**（主线程、Activity、Composable、`ViewModel.Factory`、Service 回调里尤其不准）。冷启动需要的首值走启动门闩（`awaitStartupReady`）或预热快照；Activity 开关首值走已就绪的 VM 状态。
- **禁止 `GlobalScope`。** 进程级长期协程挂 `ProcessLifecycleCoordinator` 的作用域；页面协程挂 `viewModelScope`；Composable 内挂 `rememberCoroutineScope` / `LaunchedEffect`。
- **新代码的 `CoroutineDispatcher` 经构造注入**（默认值可以是 `Dispatchers.IO`），单测可替换；禁止在新类里散落硬编码切线程后再 `runBlocking` 回来。由 `DispatcherInjectionGuardTest` 强制。
- 取消必须可传递：`catch (e: Exception)` 遇 `CancellationException` 要重抛；包挂起调用不用 `runCatching`（会吞掉取消），改用 `util/coroutines/runCatchingCancellable`（同签名、取消上抛）。消费循环（如播放命令通道 `launchPlaybackCommandLoop`）单条失败只结束这一条，承载作用域被取消时 `ensureActive()` 退出。
- **取消来源只有三类**：① 用户显式取消（推理任务列表取消、摘要 / 翻译 / 刷新的取消按钮）以及由数据变化触发的显式撤销（取消收藏撤掉该篇摘要、清理数据撤掉批量任务）；② 超时（`withTimeout` / `generateWithTimeout`，超时本身以 `TimeoutCancellationException` 传递）；③ AI 搜索页关闭（唯一按页面生命周期取消的 AI 能力）。
- **后台推理任务不随页面生命周期取消。** 用户离开页面、切 TAB、面板盖住都不得中断端侧 / 云端推理任务；这类任务挂在进程级所有者（`InferenceTaskCoordinator` / `OnDeviceTaskQueue` / 各能力 Coordinator / Scheduler）上，禁止挂到页面 `viewModelScope` / `rememberCoroutineScope` / `LaunchedEffect`。新增按页面取消的 AI 能力须用户书面拍板并登记在本条。

**Apple 落法**：Swift 6 严格并发检查（完整级别）；禁止 `DispatchSemaphore.wait`、`DispatchQueue.main.sync`、`Thread.sleep` 等阻塞等待；`Task` 挂在所有者上（视图用 `.task` 修饰符，随视图消失自动取消），禁止游离的 `Task.detached` 承载业务；后台推理任务同样不随视图生命周期取消，挂共享层进程级所有者。细则见 Apple 分册 M03。

守卫：`DispatcherInjectionGuardTest` 按语法树统计正式代码里硬编码的 `Dispatchers.IO` / `Default` / `Unconfined`（`Main` 不在此列），构造 / 函数参数默认值与 `core/graph/` 装配层豁免；现网 143 个文件按「文件 -> 各自次数」冻结在 `HardcodedDispatcherLegacyAllowlist`，只许删或减次数，新文件出现一处即失败。`MainThreadCoroutineGuardTest` 把现网 `runBlocking` / `GlobalScope` 按「文件 -> 次数」冻结，只许删或减次数。`CancellationPropagationGuardTest` 用与 Runner 守卫同一套判定（测试源集 `CancellationRules`）扫 `*Coordinator` / `*Engine` / `*Scheduler` / `*Queue` / `*Executor`：推理链路（`data/llm`）已清零，其余所有者（进程生命周期、迁移、图片缓存、播客、视频、WAF、收藏）冻结只许删。判定口径：宽泛 catch 只在包住挂起调用时才算；单任务取消后 `currentCoroutineContext().ensureActive()` 等价于重抛（`OnDeviceTaskQueue` worker 范本）；捕获自己 `withTimeout` 的 `TimeoutCancellationException` 做轮询是合法写法。**唯一合理例外**（用户拍板）：首页 Factory（`HomeViewModelFactoryDependencies`）与 `HomeColdStartHeapWarmup.joinIfStarted` 两处冷启动首屏等待——缓存未预热时须等首屏数据就绪再建首页 VM，以满足「冷启动首帧不得残缺后再变完整」；守卫里单列 `ColdStartFirstScreenExceptions`，不得借此新增。Dispatcher 注入一条暂为**人工评审**（新增类评审时检查）。

---

## 7. 页面状态契约（ADR-04）

**决策**：单向数据流。状态从 ViewModel 流向界面，事件从界面以函数调用流回 ViewModel。

必须：

- ViewModel 对外只暴露**只读**状态：`StateFlow<XxxUiState>`、Compose `State`（`var x by mutableStateOf(...) private set`）或查询函数。`MutableStateFlow` / `MutableSharedFlow` / `MutableLiveData` / `SnapshotStateList` 等可变容器必须 `private`（`internal` 在单模块里等于全应用可见，同样算暴露）。
- `UiState` 用不可变 `data class`（集合字段用只读 `List` / `Map`），一次更新用 `update { it.copy(...) }` 原子完成。
- 界面事件走 ViewModel 公开函数（`onXxx()`）；一次性效果（提示、跳转）由所有者以状态字段 + 消费确认表达，或交给已有所有者（导航交 `AppShellNavigationViewModel`，面板交 `PanelCoordinatorViewModel`），不各页自创事件总线。
- Compose 侧订阅用 **`collectAsStateWithLifecycle`**，切后台即停止收集；`collectAsState` 只减不增。
- `stateIn` 共享冷流时，页面级用 `SharingStarted.WhileSubscribed(5_000)`；进程级常驻状态由所有者持有热流，不在页面 `stateIn(Eagerly)`。

**多端口径**：状态持有者随多端计划下沉为共享层类型（`XxxUiState` + `XxxIntent`，sealed 层级表达可穷举状态），Android 保留薄 `ViewModel` 外壳。**Apple 落法**：Swift 侧用 `@Observable` 只读适配器订阅共享状态，视图只读不写；事件以函数调用回到共享状态持有者；订阅随视图消失取消；对 sealed 状态用穷举 `switch`，不写兜底分支。

守卫：`ViewModelStateContractGuardTest`

- 单模块里跨拆分文件共享的字段做不到 `private`，契约落为「可变状态只在 ViewModel **文件族**内读写」：文件族 = 声明文件 + 声明以该 VM 为接收者的扩展函数 / 属性的文件；族外出现 `x.字段` 限定访问即违规（只查全主源集唯一的字段名，避免同名误判）。文章会话的协作方（首页 / 搜索 / 收藏 / 翻译 / 开文协调）一律经窄接口 `data/article/ArticleSessionStateWriter`（只有 `value` / `update`）写入，`mutableSession` 为 private，族外访问清单已清零；
- `collectAsState` 已清零，硬性禁止再出现。

---

## 8. 性能：有预算、有度量（ADR-05）

**决策**：性能不只靠「禁止降级」的负面清单，还要有能比较的数字和能定位的埋点。

### 8.1 Compose 可跳过性预算（Android 落法）

Apple 端对应指标是 SwiftUI 视图重算次数：以 Instruments 的 SwiftUI 模板对关键页面（首页列表滚动、文章打开、播客全屏）建立基线，只许变好；修法同样不得拆视觉 / 动效。基线脚本落地前为人工评审。

- 指标：编译器报告中「可重启但不可跳过」的具名 Composable 数量。**只许减，不许增。**
- 基线：`app/compose_skippability_baseline.txt`（由任务写入，勿手改）。
- 运行：`scripts/compose-skippability-check.sh`。脚本清掉旧报告、全量编译 release，并立即把报告拷成快照 `app/build/compose_skippability/release-composables.csv` 再比对（增量编译只写本轮重编文件；单测源集编译会覆盖同名报告）。任务还会拒绝 Composable 总数比基线少 10% 以上的残缺报告。
- 数量下降后：`scripts/compose-skippability-check.sh -PupdateComposeSkippabilityBaseline` 压低基线锁住成果；数量上升时该参数拒绝写入。
- 修法：稳定化参数类型（`compose_stability.conf`、不可变集合、`@Immutable` / `@Stable` 仅用于真不可变类型），不得为降数字把 Composable 改成 inline 或拆掉视觉 / 动效。

### 8.2 所有者关键路径埋点

- 唯一出口：`util/perf/PerfTrace`，产物带 `LS.` 前缀，Perfetto / Android Studio Profiler 直接搜。所有者入口用 `asyncSection("类名.函数名") { … }`（异步段，可跨挂起；未在抓 trace 时直接执行、零分配）；`= withContext(Dispatchers.IO) {` 型入口原位换成 `ioSection("类名.函数名") { … }`，块内标签用 `return@ioSection`。同步短段仍可用 `section` / `begin`·`end`。
- 段名：**无插值字面量**「领域.操作[.阶段]」，例如 `Article.openArticle.total`。禁止把 link、标题、计数拼进段名（Perfetto 无法聚合）。
- 埋点位置：所有者（`*Coordinator` / `*Engine` / `*Runner`）的对外入口与跨线程 / 跨挂起的关键阶段；跨挂起用 `asyncBegin`/`asyncEnd`。
- 目的：真 ANR 时拉 Perfetto，直接看到卡在哪个所有者的哪一段。
- **多端口径**：`PerfTrace` 随共享层下沉为平台接口，Android 实现走系统 Trace，Apple 实现走 `OSSignposter`；段名同一套、同一规则，两端 trace 可按段名对照。Swift 侧不得直接调系统 signpost。

守卫：`PerfTraceOwnerGuardTest`

- 系统 Trace 只许 `PerfTrace` 直接调用（现网零违规）；
- `PerfTrace` 段名必须是无插值字面量且符合「领域.操作」（现网零违规）；
- 所有者已按「入口 + 阶段」埋点（拼提示词 / 判断函数 / 高频小函数不埋）。豁免仅：JSON 流式与逐字段编解码、封面解析等热路径，`ui/unified` 内的协调器（unified 不得依赖 `util.perf`），以及接口 / 纯函数文件；豁免清单在守卫内写明理由，只许删。**新建的** Coordinator / Engine / Runner 必须带埋点。

### 8.3 设计变更的性能闸门

设计变更（ADR-29）触及首页列表、详情转场、浮层、底栏、常驻动画之一时，合入前必须给出**同一台设备、同一构建类型**的改动前后对照，三份数据缺一不可：

1. 冷启动到首页就绪：`scripts/coldstart-release.sh`（口径见 `development-defaults.mdc`）。
2. 滚动帧：`scripts/gfxinfo-scroll-bench.sh`，改动前后用完全相同的滚动脚本。
3. 可跳过性：§8.1。

- 判定：三项的数值一点都不许变差，不设容差；以脚本产出的结果数值为准。数据附在设计变更登记表对应项（§16.1）。
- 详情转场改形态时，上面三份数据量不到「打开 / 关闭详情」这一段：另用 Perfetto 抓改动前后的转场段做手工对照，结果附在登记表对应项。这一项不设硬数值；三份数据「一点不许变差」照旧。
- 变差时只能架构正修（ADR-03 / ADR-05 / ADR-16），不得用关玻璃、降模糊、去回弹、停动画换数字；修不回来，这一项就不合入。
- 常驻动画另须满足 §16.3 的空闲纪律。
- 上述脚本与 Perfetto 抓取会操作真机，助手执行前须用户本轮授权（见 `agent-process.md`）。
- **Apple 落法**：Instruments 改动前后对照，指标同 §8.1 的 Apple 段；人工评审。

启动时间、滚动掉帧率的基准测试（Macrobenchmark）与 Baseline Profile 生成器暂不在本批，未获书面授权不得夹带。

---

## 9. 端侧 AI 运行器契约（ADR-06）

适用于 `data/llm/<capability>/*Runner.kt`。Router 门面职责不变（ADR-18）。

必须：

- **类型化输入输出**：运行器公开函数接收领域输入（文章、主题、配置等值对象），返回领域结果类型（`data class` / `sealed interface` 表达成功、降级、失败原因）。不收裸 `prompt: String`（拼提示词是运行器自己的事），不回裸 `String` / `Result<String>`。提示词构建函数改为 `private`。
- **超时与取消可传递**：取消来源见 ADR-03（显式取消、超时、AI 搜索页关闭；不含离开页面）。超时经 `LlmTaskRouter.generateWithTimeout` / `withTimeout` 表达；`catch (Exception|Throwable)` 前须有重抛的 `catch (CancellationException)`（或先 `ensureActive()`）；`catch (CancellationException)` 做完收尾（如 `TopicClassificationRunGuard.cancelRun`）后必须重抛，不得包成 `Result.failure` 返回——否则 `OnDeviceTaskQueue` 会把已取消的任务记成「完成」，超时也会被当成普通失败继续往下跑；`runCatching` 不得包挂起调用（包同步解析 / 校验可以）；不自建 `CoroutineScope(...)` / `GlobalScope`，取消必须能从调用方一路传到底层引擎。
- **提示词版本号**：每个运行器文件声明 `const val PROMPT_VERSION`（单调递增整数或日期串）。改提示词内容就升版本；需要缓存的结果把版本号带进缓存键 / 落库字段，旧版本结果可识别、可重算。不拼提示词的运行器（如纯向量化）同样声明，用于标识输入预处理版本。

守卫：`RunnerContractGuardTest`，现网偏差已清零（2026-10-20），**任何运行器必须零偏差**。对外摘要 / 播客脚本函数返回 `SummaryGeneration` / `PodcastScriptGeneration`（正文 + `promptVersion`）；`SummaryCache.promptVersion`、`PodcastEntry.scriptPromptVersion` 只记录、不参与命中，旧数据为 null。偏差项含义：`missing:PROMPT_VERSION`、`rawStringReturn:<函数>`、`rawPromptParam:<函数>`、`swallowCatch=<次数>`（宽泛 catch 前没有重抛取消）、`cancellationNotRethrown=<次数>`、`suspendRunCatching=<次数>`（`runCatching` 包了挂起调用）、`detachedScope=<次数>`。守卫自带反例自检，规则失效会先红。

离线评测集（JSON 解析成功率、质量门通过率回归）暂不在本批，未获书面授权不得夹带。

---

## 10. 覆盖态挂载（ADR-14 · Android）

细则已迁入 Android 分册 §A1，内容与守卫不变。共同口径：已挂载的列表 / 栏目在被切走或被覆盖时不得卸成空白来换性能；Apple 端对应要求见 Apple 分册 M07（与滚动口径一起）。

---

## 11. Overlay / blit / 玻璃（ADR-15 / 16 · Android）

细则已迁入 Android 分册 §A2，内容与守卫不变。共同口径：弹窗 / 菜单 / 面板必须有完整背板模糊，宽度不拉满；Apple 端用系统液态玻璃，见 Apple 分册 M01 / M02。

---

## 12. 文件行数预算（ADR-17）

- 登记文件达标后只许再减；禁止抬目标，禁止为过线机械拆 `A/B/Part`；具体数值只看 `FileSizeBudgetBaseline`。
- `MainActivity` 的预算是约束不是缺口；后续改该文件不得超出。
- 新文件必须有引用方；禁止空实现（服务端预留须标注 `// TODO: 服务端预留`）。

---

## 13. 新功能标准路径（正向模板）

按需求类型照下面顺序落地；每一步都有对应守卫兜底。

**新页面 / 新子页**

1. 确定所有者（§3）；导航入口只经 `AppShellNavigationViewModel`，滚动只经 `AppShellScrollStore` + `AppShellScrollKeys`。
2. 新建本页 `XxxViewModel`：私有可变状态 + 公开 `StateFlow<XxxUiState>`（ADR-04）。
3. `XxxDependencies`（字段上限见 ADR-12）+ `XxxViewModel.Factory`；能订 `XxxGraph.require()` 就订 Graph（ADR-11）。
4. `XxxScreen` 只订本页 VM，用 `collectAsStateWithLifecycle`；UI 用 Unified 组件，文案走 `DisplayText`。
5. 用户能点的操作同步 `CliCatalog` / `CliProductSurface`（ADR-20）。
6. 跑 §15 守卫。

**新 AI 能力**

1. 新建 `data/llm/<capability>/XxxRunner.kt`，零契约偏差（ADR-06）：类型化输入输出、`PROMPT_VERSION`、取消可传递。
2. Router 只提供路由与引擎原语；调用方订 Runner（ADR-18）。
3. 对外入口用 `PerfTrace` 埋点（ADR-05）。
4. 端侧部分对照 `on-device-llm-optimization.mdc`（新 `ModelSlot` 须同步 DataStore / Manager / 设置 VM）。

**新持久化 Store**

1. 进 `ExportableStore` 注册表，带 `schemaVersion`；在对应 `*ProcessGraph` 装配一次。
2. 读写不在主线程阻塞（ADR-03）；VM 经 Repository / Store 订阅。

**新 Coordinator / Engine**

1. 先确认不是已有所有者的旁路（§2 原则 1）。
2. 协程挂所有者作用域、Dispatcher 构造注入（ADR-03）；关键路径 `PerfTrace` 埋点（ADR-05）。

**视觉 / 动效变更（设计变更）**

1. 在设计变更登记表（`design-change-ledger.md`）登记这一项：改什么、涉及哪些令牌与统一组件、是否触碰冻结值与锁值守卫、授权出处（ADR-29）。未登记或未授权的项不动。
2. 先改令牌（§4.6），再改统一组件；业务 UI 层只跟着换用法；页面层原则上零改动（§16.2）。需要新能力时扩统一组件参数，不新建平行组件。
3. 不改页面状态、ViewModel、所有者、数据层、命令目录。唯一例外是登记表里类别为「入口与信息架构重组」的已点名项，按 §16.1 的四条办理；其余做不到的，说明这一项不是设计变更，拆出去单独立项（§2 原则 10）。
4. 触碰锁值守卫的（转场、菜单、弹窗、层级、按压、玻璃），守卫与实现同一提交更新，把新值写进守卫，不删守卫。
5. 按批合入（§16.1）：每批过性能闸门（§8.3，数值一点不许变差），跑 §15 的设计类守卫。

**新统一组件 / 新手势 / 新浮层形态**

1. 先确认现有统一组件扩参数做不到（`unified-components.mdc` 组件表）。
2. 放 `ui/unified/`，不依赖业务包（ADR-01）；视觉取值来自令牌（ADR-24 / ADR-30）；按压反馈走统一交互 chrome（ADR-35）；玻璃与光效走统一后端（ADR-34）。
3. 手势只回调事件，结果交所有者（ADR-33）；浮层定位、归属栏、层级走既有决策点（ADR-32）。
4. 在规则分册组件表登记；Apple 端登记对应关系（Apple 分册 M02）；命令行观测钩子按 `app-cli-sync.mdc` 接入。

**多端功能（共享层建立后适用）**

1. 业务、状态、文案先在共享层实现（`XxxUiState` + `XxxIntent`），单测在共享层写一次。
2. Android 页面与 macOS 页面在同一分支实现，都只订共享状态（ADR-04）；视觉用各端统一组件，数值来自令牌（ADR-24）。
3. 功能矩阵登记各端入口（ADR-25）；CLI 目录登记命令，macOS 菜单命令同编号（ADR-20）。
4. 需要平台能力时在共享层加接口、两端注入真实实现（ADR-23）；只在一端提供的能力登记为平台专属。
5. 涉及持久化的，按同步分册 §S1 带上同步就绪字段，并确认该数据属于哪个同步类别（同步分册 §S3）。

**新持久化数据（同步就绪）**

1. 每条记录有跨设备稳定的实体 ID，写入时带混合逻辑时钟与来源设备，删除写墓碑（同步分册 §S1）。
2. 在同步分册 §S3 的类别表里登记：同步 / 不同步。设备本地数据（缓存、模型文件、滚动、日志、任务队列）不得进同步类别。

---

## 14. 明确不做（ADR-22）

- 引入 Hilt / Koin / Room / Compose Navigation / Haze
- 任何视觉 / 动效 / 冻结边距 / 版本号变更（除非用户本轮点名）；视觉 / 动效的点名与登记方式见 §16.1
- 借设计变更新增或删除业务能力；未经逐项点名并登记就合并或搬迁入口、改页面与栏目结构（§2 原则 10、§16.1）
- 为设计变更做运行时的新旧外观开关（§16.1）
- 为设计变更新建与现有统一组件平行的「新版」组件、第二个主题入口、第二套转场 / 浮层定位 / 按压反馈 / 玻璃采样实现
- 业务 UI 层 / 页面层新增视觉字面量、自造动效规格、自写手势处理来实现已有统一手势（ADR-30 / 31 / 33）
- 为 ANR 降画质、关 Backdrop、按压 tint-only、拆 Tag 形变
- 把滚动再写回 SavedStateHandle
- 用空 Box 卸栏目换组合成本
- 往 `LlmTaskRouter` 加能力入口
- 在 data/util/service 或 Screen 新增 `AppContainer` 直读
- 改 Manifest `<queries>`
- rust-lightspot / tts_deps / TopicWatchlistAnalysisRunner 补流水线、清理冻结清单、Macrobenchmark、离线评测集：均为独立决策，禁止夹带
- 抽 Gradle / KMP 模块：只能按多端计划的阶段执行（见 §4.2 多端口径），不得在其它需求里顺带抽模块
- 为未立项的端（iOS）写占位实现、空 `actual`、空页面（§2 原则 9）
- Apple 端明确不引入的框架见 Apple 分册 M11

### 不是缺口、禁止当 bug 去「修」

| 现象 | 口径 |
|---|---|
| `MainActivity` 行数贴着预算 | 约束，后续改该文件不得超标 |
| 已访问 TAB 切走后大列表仍挂在树上 | 铁律，滚动正确性优先于卸树省组合 |
| 原方案「杀进程恢复滚动」未做 | 已被用户铁律改掉，禁止改回去 |
| 各冻结清单非空 | 是被冻结的存量债务，清理须单独立项 |

---

## 15. 开工检查清单与必跑守卫

改代码前自检：

1. 这件事的所有者是谁？是否已有 Graph / Coordinator / Runner / Policy？
2. Screen 是否只订本页 VM？VM 是否只暴露只读状态？Factory 能否只订 Graph？
3. 有没有新增 `runBlocking` / `GlobalScope` / 自建 `CoroutineScope`？
4. 会不会卸已挂载栏目、会不会动 chip 边距 / 玻璃 / 形变 / 弹窗宽度 / 版本号？
5. Overlay 是否仍在 blit Box 外？有 Backdrop 是否仍走方案 C？
6. 滚动是否仍只走 Store + epoch？
7. 新 unified 代码有没有 import app 其它包？
8. 新 Runner / Coordinator / Engine 是否零契约偏差、带埋点？
9. 文案是否走 Gateway + DisplayText？文件是否超预算？是否同步 CLI 目录？
10. 对应守卫是否仍绿？禁止改表放行。
11. 多端：业务是否只写在共享层？两端是否同一分支落地、功能矩阵是否登记？共享代码有没有出现单一平台语义？
12. 持久化：新数据是否带同步就绪字段、是否登记同步类别？
13. 设计变更：这一项是否已登记并有授权出处？有没有顺带改未点名的功能、入口、状态或所有者？已点名的入口重组项是否四条都满足？命令目录里的命令有没有变少？
14. 视觉取值是否来自令牌？业务 UI 层 / 页面层有没有新增颜色、圆角、字号、动效规格字面量？
15. 动效是否用了已有规格？改转场时长时，同源的错峰、冻结窗、保护窗有没有一起核对？常驻动画在不可见时是否停下？
16. 浮层是否仍走既有的定位、归属栏、钳制与层级？手势是否只发事件、结果仍由所有者决定？
17. 按压反馈、开关、滑条、底栏岛是否仍是原有实现上扩参数？有没有新增着色器、采样源或常驻绘制层？
18. 性能闸门的三份前后数据是否齐全、数值是否一点没有变差？这一批是否自洽、有没有留下两套实现？

按触及面跑（不必每次全量）：

```bash
./gradlew :app:testReleaseUnitTest \
  --tests 'com.xmankevin.lightspot.test.guard.ArchitectureDocGuardTest' \
  --tests 'com.xmankevin.lightspot.test.guard.UnifiedModuleBoundaryGuardTest' \
  --tests 'com.xmankevin.lightspot.test.guard.MainThreadCoroutineGuardTest' \
  --tests 'com.xmankevin.lightspot.test.guard.ViewModelStateContractGuardTest' \
  --tests 'com.xmankevin.lightspot.test.guard.PerfTraceOwnerGuardTest' \
  --tests 'com.xmankevin.lightspot.data.llm.RunnerContractGuardTest' \
  --tests 'com.xmankevin.lightspot.test.guard.CancellationPropagationGuardTest' \
  --tests 'com.xmankevin.lightspot.test.guard.NavigationSingleOwnerGuardTest' \
  --tests 'com.xmankevin.lightspot.data.DataLayerNoAppContainerGuardTest' \
  --tests 'com.xmankevin.lightspot.test.guard.RuntimeBindWiringGuardTest' \
  --tests 'com.xmankevin.lightspot.test.guard.DependenciesSizeGuardTest' \
  --tests 'com.xmankevin.lightspot.ui.screens.SettingsScreenNoAppContainerGuardTest' \
  --tests 'com.xmankevin.lightspot.data.llm.LlmTaskRouterFacadeGuardTest'
```

触及 Composable 稳定性时另跑 `scripts/compose-skippability-check.sh`；触及玻璃 / 按压 / 弹窗宽度时另加 ANR 四分册与 `UnifiedDialogWidthRegressionTest`。

设计变更按触及面另跑设计类守卫（转场、浮层、交互反馈、玻璃采样、命令目录）：

```bash
./gradlew :app:testReleaseUnitTest \
  --tests 'com.xmankevin.lightspot.ui.unified.AnrNoDegradeVisualMotionRegressionTest' \
  --tests 'com.xmankevin.lightspot.ui.unified.LiquidGlassBlurBackendAnrRegressionTest' \
  --tests 'com.xmankevin.lightspot.ui.unified.InteractiveChromePressBlurNoTintOnlyRegressionTest' \
  --tests 'com.xmankevin.lightspot.ui.unified.UnifiedTagPressTransformRegressionTest' \
  --tests 'com.xmankevin.lightspot.ui.unified.UnifiedDialogWidthRegressionTest' \
  --tests 'com.xmankevin.lightspot.ui.unified.GlassZBandContractTest' \
  --tests 'com.xmankevin.lightspot.ui.unified.MenuCornerAlignmentTest' \
  --tests 'com.xmankevin.lightspot.ui.unified.UnifiedMenuOverlayStateTest' \
  --tests 'com.xmankevin.lightspot.ui.unified.MenuSplitPaneBackdropRegressionTest' \
  --tests 'com.xmankevin.lightspot.ui.unified.TagButtonHostEquivalenceContractTest' \
  --tests 'com.xmankevin.lightspot.ui.unified.CatalogLiquidControlsRegressionTest' \
  --tests 'com.xmankevin.lightspot.ui.unified.BottomCapsuleIslandSamplingRegressionTest' \
  --tests 'com.xmankevin.lightspot.ui.unified.GlassSampleBridgeContractTest' \
  --tests 'com.xmankevin.lightspot.ui.unified.UiProtectionWindowBoundedTest' \
  --tests 'com.xmankevin.lightspot.ui.article.TransitionGateTest' \
  --tests 'com.xmankevin.lightspot.ui.ChildPaneArticlePopTransitionGuardTest' \
  --tests 'com.xmankevin.lightspot.ui.components.UnifiedPanelSheetMotionTest' \
  --tests 'com.xmankevin.lightspot.ui.screens.home.HomeFeedListMotionPolicyTest' \
  --tests 'com.xmankevin.lightspot.test.guard.OverlayLayerOutsideSnapshotBlitGuardTest' \
  --tests 'com.xmankevin.lightspot.test.guard.UnifiedModuleBoundaryGuardTest' \
  --tests 'com.xmankevin.lightspot.cli.CliAdapterSourceGuardTest'
```

设计变更另须按 §8.3 过性能闸门。

---

## 16. 设计系统与设计变更（ADR-29 / 30 / 31 / 33）

本节约束「视觉与动效改什么、改在哪、怎么改」。Android 专属细则（浮层体系、交互反馈、玻璃与光效、大屏双栏、手势与动效的 Android 落法、令牌落点）见 Android 分册 §A8–§A13；Apple 落法见 Apple 分册 §D。本节自落库日期起生效（落库日期：2026-11-17；本文不写版本号，见 §0 第 3 条）；生效前已存在的代码按各条的存量冻结口径处理。

### 16.1 设计变更纪律（ADR-29）

**决策**：视觉 / 动效的变更是一类单独的工作，叫「设计变更」。它默认只换皮，不换骨（§2 原则 10）；每一项都要有授权、有登记、有守卫同步、有性能数据。

必须：

- **立项与逐项授权**：设计变更须用户书面立项。立项内的每一项（一类组件、一种动效、一处版式、一处入口重组）单独点名、单独登记。「整体焕新已同意」不等于其中每一项已点名；冻结值覆盖的项仍须用户在同一条消息内点名数值（`unified-components.mdc`），锁值守卫覆盖的项须用户点名该效果。点名只表示设计已定；开工仍须用户书面授权（`agent-process.md`）。
- **登记表**：每一项登记在 [`design-change-ledger.md`](design-change-ledger.md)（与本文同目录）。每项写明：类别、改动对象、已定内容、涉及的令牌与统一组件、是否触碰冻结值、受影响的锁值守卫、授权出处、性能闸门数据、批次、状态（已点名 / 已授权开工 / 已落地 / 保留 / 不做）。未登记的视觉、动效、入口改动视为越权。用户声明「不改」的界面与效果记为保留项，声明「不要」的记为不做项；设计变更不得触碰保留项，不得把不做项做回来。数值没有被点名的项只登记形态，数值点名后补登，不得自行取值。
- **默认只动两层**：只改令牌层与纯视觉层（§4.6、§16.2）。业务 UI 层只限于换用新参数、新令牌。页面层、ViewModel、所有者、数据层、命令目录不动。
- **入口与信息架构重组**：入口合并或搬家、栏目内版块重排、把一块内容并入另一处，可以作为设计变更的一部分，但必须**同时**满足下面四条，缺任何一条都不属于设计变更：
  1. 用户逐项点名，并已写进登记表（类别「入口与信息架构重组」）。
  2. 功能基线不减：每个用户能点的操作在新结构里仍然可达；`CliCatalog` / `CliProductSurface` 同步更新，产品面与命令目录的双向对照守卫为绿（ADR-20）。
  3. 所有者纪律不变：导航单一所有者（ADR-10）与 §3 所有者表不因重组改动，不新增第二个导航、滚动、面板、搜索、刷新所有者。
  4. 数据层与 ViewModel 的职责边界不变：入口换了位置，调用的仍是原所有者的原有入口；页面状态契约（ADR-04）、数据流、Runner 与 Store 不因重组改写。

  未点名的入口与结构一律保持现状。重组不得借机新增或删除业务能力；重组项里新出现的可点项只能触发既有所有者已有的行为，并按 ADR-20 登记命令。一项重组必须在同一批内完成：新入口可达、旧入口撤除、命令链路更新不得拆到两批。
- **功能基线不变**：设计变更前后，命令目录（`CliCatalog` / `CliProductSurface`）里的命令集合不减，每条命令的终点（触发的所有者入口与到达的状态）不变。命令变少或终点改变，说明动了功能——不属于设计变更。入口的呈现形态或位置改变时（按钮改为手势、入口搬到别处），命令编号不变，竖屏链与横屏链按 ADR-20 同步更新；位置改变只在已点名的重组项内允许。
- **视觉改动与状态改动分开提交**：同一提交里不同时出现「改视觉」和「改状态 / 数据流」。已点名的入口重组单独成提交，不与纯外观改动混在一起。
- **锁值守卫同步**：被守卫锁定的可见效果要改时，守卫与实现同一提交更新，把新值写进守卫。禁止删守卫、放宽断言、加白名单换绿（§2 原则 5）。
- **分批切换，任一时刻只有一份实现**：设计变更按组件或栏目分批合入，不做运行时的新旧外观开关。每一批必须：
  1. 自洽：这一批改到的统一组件，所有使用处同批切到新外观；不得出现「同名统一组件，页面甲用旧实现、页面乙用新实现」。
  2. 不留两套实现：旧实现在同一批删除，不保留「旧版」副本，不新建与现有统一组件平行的组件、主题入口、转场实现。
  3. 过守卫与性能闸门：这一批触及的守卫（§15）全绿，§8.3 的三份数据齐全且数值一点没有变差，才可合入。

  分批期间不同栏目的外观暂时不一致是允许的；同一个统一组件出现两种外观不允许。批次划分写进登记表。
- **开工前置条件**：本节、§16.2–§16.4 与 Android 分册 §A10 列出的守卫全部建成并为绿，是设计变更第一批开工的前置条件。
- **不借机降级**：设计变更不得顺带关玻璃、降模糊、去回弹、缩小按压形变（ADR-16）。确要调整这些地板值，按冻结值办理。
- **文案改动走文案入口**：设计变更连带的显示名称、标题文案改动仍只经展示文案入口（ADR-19），路由标识、存储键、命令编号不随显示名称改变。

**Apple 落法**：Android 端设计变更引入的视觉语言 Apple 端不跟进，两端维持功能语义对应（Apple 分册 M02）。与视觉语言无关的两点同样约束 Apple 端：功能基线不减（页面注册表与功能矩阵里的入口不因任一端的设计变更或入口重组而减少，ADR-25）；所有者纪律不变（Swift 侧不因入口调整新建第二个所有者）。人工评审：评审功能矩阵与 Swift 侧状态来源。

守卫：`CliAdapterSourceGuardTest` 保证产品面与命令目录互相一致，但发现不了「两边同时删掉同一条命令」。`DesignChangeLedgerGuardTest` 校验：① 命令编号清单冻结为功能基线，只许增；减少一条即失败，须用户书面拍板后改基线并登记原因；② 登记表文件存在，每项的类别与状态取值合法，状态为「已授权开工」「已落地」的项授权出处不为空；③ 类别为「入口与信息架构重组」的已落地项，其涉及的命令仍在命令目录内。其余四个检查建成前，设计变更仍不得合入（见上「开工前置条件」）。

### 16.2 视觉常量落点与改动落层（ADR-30）

**决策**：视觉常量写在哪一层是固定的。越靠近页面，越只能「用」，不能「定义」。

| 层 | 可以定义 | 可以引用 | 不许 |
|---|---|---|---|
| 令牌层 | 颜色、字体、形状、间距阶、时长与曲线、层级带、玻璃与光效参数 | — | 依赖业务包 |
| 纯视觉层（`ui/unified/`；Apple `LightSpotDesign`） | 组件令牌：本组件的尺寸、内边距、动效规格 | 令牌层 | 依赖业务包（ADR-01）；同一语义再定义一份 |
| 业务 UI 层（`ui/business/`；Apple `LightSpotFeatures` 业务组件目录） | 无 | 令牌、统一组件及其参数 | 颜色 / 圆角 / 阴影 / 字号字面量；自写动效规格；自绘玻璃与光效 |
| 页面层（`ui/screens/` 等；Apple `LightSpotFeatures` 页面目录） | 无 | 统一组件、业务 UI 组件、令牌 | 同上；为单个页面做视觉特例 |

- **本条管的字面量**：颜色（十六进制构造）、形状（圆角构造）、字号、阴影与模糊半径、动效规格（时长、曲线、弹簧参数）。间距与尺寸的写法沿用现行规则分册（如设置卡内边距、冻结边距表），间距的全面令牌化随令牌生成器落地一并处理，不在本条的冻结统计内。
- **存量冻结**：业务 UI 层与页面层现有的上述字面量按「文件 -> 次数」冻结，只许删或减次数；新文件出现一处即不合规（§0 第 4 条）。
- **需要新视觉能力时的顺序**：加语义令牌 → 扩统一组件参数 → 业务 UI / 页面使用该参数。不得反过来在页面里先写死，再说「以后收口」。
- **从内容取色**（封面主色等）属于业务数据：取色与缓存在业务 UI 层或数据层做一次，结果以参数交给统一组件 / 统一光效层；纯视觉层不读业务数据（ADR-01）。
- **主题入口只有一个**：明暗两套配色、页面与卡片底色都从同一个主题入口下发；不得在组件或页面里按明暗各写一份颜色。

**Apple 落法**：沿用 Apple 分册 M01 / M02 现行口径（自绘组件参数来自令牌、页面只用封装后的统一组件、系统组件自带外观不另设数值），本条不新增要求。人工评审。

守卫：`DesignTokenLiteralGuardTest`，校验点：按语法树（ADR-02）统计 `ui/business/`、`ui/screens/` 及其它页面目录中十六进制颜色构造、圆角形状构造、字号字面量、动效规格构造（`tween` / `spring` / `keyframes` / `snap`）的调用次数，按「文件 -> 次数」精确比较冻结清单，只许删或减。

### 16.3 动效规格与转场时序（ADR-31）

**决策**：动效是系统能力，不是页面细节。每类动效只有一份规格、一个实现；转场时长不是孤立的数字。

- **系统级动效清单**（规格以代码为准，下表路径为 Android 落法）：

| 动效 | 规格定义处 | 锁值守卫 |
|---|---|---|
| 详情进出场（文章、子栈、推理详情） | `core/motion/ArticleTransitionTiming`；`ui/navigation/NavTransitions` 只做同名转引 | `TransitionGateTest`、`ChildPaneArticlePopTransitionGuardTest` |
| 性能保护窗尾巴 | `core/motion/UiProtectionWindowPolicy` | `UiProtectionWindowBoundedTest` |
| 转屏过渡 | `ui/navigation/NavTransitions` | 人工评审 |
| 列表项位移与替换、卡片高度形变、组标签文案切换 | `ui/unified/UnifiedListAnimations.kt` | `UnifiedListAnimationsTest`、`UnifiedSkippableMotionTest` |
| 首页列表进出与模式切换 | 首页列表动效策略 | `HomeFeedListMotionPolicyTest` |
| 内容显隐 | `UnifiedAnimatedVisibility` 及配套进出场 | 人工评审 |
| 正文就绪与原译文切换（空页↔正文、普通文章与 PDF 原译版交叉淡化） | `ui/unified/UnifiedEmptyState.kt` 的 `UnifiedReadingFadeSpec` / `readingContentTransition` | `UnifiedEmptyStateOverlayTest`、`ArticlePdfEditionTest` |
| 面板展开与收起 | `ui/components/` 面板壳 | `UnifiedPanelSheetMotionTest` |
| 菜单展开（自共享角缩放） | `ui/unified/UnifiedMenu.kt`、`ui/unified/menu/MenuCornerAlignment.kt` | `MenuCornerAlignmentTest` |
| 使用时长里程表（数字逐位滚动、单位淡入淡出） | `ui/unified/UnifiedOdometerMotion.kt` | `MotionSpecSingleSourceGuardTest`、`UnifiedOdometerDurationTextTest` |
| 极光漂移（常驻；切走栏目、被子页或子栈盖住即停，恢复时从原相位接着走） | `ui/unified/UnifiedAuroraHabitCard.kt` | `LightEffectSingleBackendGuardTest`、`MotionSpecSingleSourceGuardTest` |
| 按压缩放与松手回弹 | `ui/unified/chrome/UnifiedInteractiveChromePhysics.kt` | `AnrNoDegradeVisualMotionRegressionTest`、`UnifiedTagPressTransformRegressionTest` |

- **新增一类系统级动效**：先进本表并定义规格，再实现。业务 UI 层与页面层不得自定时长与曲线（ADR-30）；独立动效的既有例外以 `unified-components.mdc`「内容淡入淡出」一节为准，不扩大。
- **转场时序同源**：详情转场时长与重内容错峰、首页快照冻结窗、性能保护窗尾巴互相依赖。改其中任何一个，必须在同一提交核对其余几个并更新对应守卫；禁止只改动画时长。
- **详情转场改形态**（已点名，见登记表）：新形态的结构写进结构守卫、时序写进时序守卫，与实现同一提交，不删守卫；重内容错峰、首页快照冻结窗、保护窗尾巴同提交核对；性能闸门数值一点不许变差，转场段另做 Perfetto 手工前后对照（§8.3）；达不到时只能架构正修，不得用降视觉、降动效换性能（ADR-16）。Android 细则见 Android 分册 §A12。
- **可打断、可续接**：跟手类动效（拖拽、滑动、跟手返回）必须能中途反向、能被打断，松手后从当前位置与当前速度续接，不得跳变。非跟手转场进行中再次触发，按现有防抖与门控口径处理，不得叠出两条并行的转场。
- **常驻动画**（没有用户操作时也在动的效果，如环境光、流光）：
  - 只在可见时运行：被浮层完全盖住、切走栏目、退后台、息屏即停；恢复可见再续。
  - 驱动放在绘制或布局阶段，不得每帧触发组合阶段重组（ADR-05）。
  - 不得让界面永远处于「动画进行中」，从而破坏依赖静止判定的既有机制（列表静止后的延后工作、命令行观测的到达判定等）；立项时逐一核对受影响点并写进登记表。
  - 只经统一光效层实现（Android 分册 §A10），登记进本节清单。

**Apple 落法**：沿用系统动效与 Apple 分册 M01 现行口径。本节的系统级动效清单是 Android 落法；Android 端设计变更引入的动效 Apple 端不跟进。人工评审。

守卫：见 ADR-31 索引行所列现有守卫。`MotionSpecSingleSourceGuardTest`，校验点：① 业务 UI 层与页面层的动效规格构造冻结（可与 ADR-30 的守卫合并实现）；② 转场时长常量只在 `core/motion/` 出现数值，转引处不得出现独立数值；③ 常驻动画登记清单与代码一致。

### 16.4 手势（ADR-33）

**决策**：手势是统一组件的能力。手势只说「用户做了什么」，不决定「接下来发生什么」。

- **每种手势只实现一次**：下拉刷新、列表项滑动操作、跟手返回、面板拖拽、分割线拖拽、底栏滑选、菜单滑选，各自只有一个实现。页面层不得直接写指针输入处理来实现这些手势；内容自身的手势（图片缩放、正文选区、媒体进度）不在此列。
- **现状登记**（Android）：

| 手势 | 现有实现 | 守卫 |
|---|---|---|
| 按压与点按 | `ui/unified/chrome/` 统一交互 chrome | `InteractiveChromeTapGestureStabilityRegressionTest` |
| 面板拖拽 | `ui/components/UnifiedPanelDragSheet.kt` | `UnifiedPanelHandleGestureGuardTest` |
| 列表项滑动操作 | `ui/business/feed/SwipeActionCard.kt`（将下沉到 `ui/unified/`，见表后） | `SwipeCollapseTest` |
| 分割线拖拽 | `ui/adaptive/` | `AdaptivePaneDividerDragCompositionGuardTest` |
| 底栏岛拖动选栏 | `ui/unified/UnifiedBottomCapsuleIsland.kt` | `BottomCapsuleIslandSamplingRegressionTest` |
| 菜单内滑选与误触抑制 | `ui/unified/UnifiedMenu.kt` | `UnifiedMenuInteractionTest` |
| 系统返回 | `ui/unified/UnifiedBackHandler.kt`（页面内直接注册系统返回的存量只减不增） | 人工评审 |
| 下拉刷新 | 尚无实现 | 待建 |
| 跟手返回 | 尚无实现 | 待建 |

  新增手势先扩上表里已有的实现；确实是新手势才新建统一组件，并登记进本表。
- **列表项滑动操作下沉到纯视觉层**：手势壳（滑开、停住、露出操作位、同一时刻只展开一张）搬进 `ui/unified/`；操作是什么、点了做什么、文案与命令行标识留在业务 UI 层，以参数与回调传入。顺序固定：先立守卫锁住现有手感，再只搬文件、不改行为（§2 原则 2、3），外观调整另起一批。搬入的代码不得带入 `data.*` 及其它业务包依赖（ADR-01）。新的滑动类交互复用它，不另写一份。Android 细则见 Android 分册 §A12。
- **手势只发事件**：手势组件对外只回调「请求刷新」「请求返回」「请求执行某操作」「拖到了哪一档」。是否执行、执行结果、状态显示由所有者决定：刷新交首页刷新所有者，返回交 `AppShellNavigationViewModel`，面板交 `PanelCoordinatorViewModel`（§3）。手势组件不得自持业务状态；「正在刷新」之类的状态从所有者只读传入。
- **手势与滚动**：手势组件与列表共用同一套嵌套滚动，不为手势另建滚动状态；不得把滚动位置写入可保存状态（§3 滚动一行不变）。手势过程中的位移用布局或绘制阶段的修饰符驱动，不在组合阶段逐帧读偏移。
- **跟手返回**：手势进度只驱动画面；导航状态只在松手且达到阈值后由导航所有者写入一次。取消时画面回到原状，导航状态零写入。与系统返回走同一个返回入口，不并存两套返回手势。阈值与触发范围取令牌。
- **冲突次序只定义一次**：多个手势可能同时成立时（横滑分页与边缘返回、下拉刷新与列表滚动）的先后次序在统一组件内定义，页面不得各自调整。
- **命令目录**：每个手势触发的用户操作在命令目录有对应命令，命令走与手势相同的完整链路（ADR-20）。按钮改为手势时命令编号不变，竖屏链与横屏链同步更新。

**Apple 落法**：系统已有的手势行为（列表下拉刷新、导航返回、滚动回弹）优先用系统能力；手势结果同样只回到共享层所有者，Swift 侧不自持业务状态。人工评审。

守卫：见 ADR-33 索引行所列现有守卫。`GestureOwnershipGuardTest`，校验点：① 页面目录中直接使用指针输入处理（`pointerInput`、拖拽检测、可拖动修饰符）的调用按「文件 -> 次数」冻结，只许删或减；② 手势统一组件的参数表里，业务状态只以只读参数传入；③ 跟手返回处理只出现在统一返回组件内。

## 17. 调试包读屏再点（ADR-37）

调试包每次观察除了路由和命中编号，还带 `observe.ui.screen`。每一项是当前屏上一个组件：格式化后的文字、坐标链算出的窗口矩形、状态、含义。点按命令 `ui.tap` / `ui.long_press` / `ui.double_tap` / `ui.toggle` / `ui.type` / `ui.swipe` / `ui.slide` 只按文字、含义或编号找到这一项，再按它此刻的可点区域走仿真手指。调用方不传坐标，也不靠截图像素。

正式包不安装登记钩子。钩子没装时修饰符原样返回，不进组合、不采位置。位置只用坐标链，不用会被父级裁切的窗口边界。

发令前先读 `observe.ui.screen`。目录里的 16 个连发场景不改。

