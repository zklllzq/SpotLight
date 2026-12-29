# 实施任务 — v14713 液态融球与邻域边缘光

> 顺序依据 design D13（用户 Phase 3 决策 `reorder-glow-first`）。
> 每个 task 走 **RED → GREEN →（可选 REFACTOR）→ BUILD →（UI 项）QA → 本 task 完成**。
> 本 change **跳过视觉 mockup 审阅**（用户 STOP_1 `visual-preview-off`），验收走真机主观比对 + 单测锁下限。
> 自检项引用：mem-056（改行为须同 task 改单测）、mem-103（源码锁须含 `../app/` 回退）、mem-043 / mem-048（debug 包名 `com.xmankevin.lightspot.debug` + 安装证据）、mem-038（测试数据须合业务现实）。
>
> **STOP_5 结案（2026-08-14）**：`close-withdrawn` — §2 / §4 / §5 做过再拆，不再实现。`accept-subjective` — 3.7 量化关闭。`drop-menu-deform` — §7 与 6.5b 关闭。`glow-only-gaps` — 融球测作废；补对话框宽度回归 + lint；光晕四组合 QA 进 Phase 6。`write-before-qa` — README / UPGRADE 1.4.7.13 已按撤回后叙事写。

## 1. 分支与版本

- [x] 1.1 从 `main` 拉分支 `feature/v14713-liquid-fusion-glow` 并确认工作区干净
- [x] 1.2 **版本号更新**：核对当前 `versionCode 14712` / `versionName "1.4.7.12"`；写入 `versionCode 14713` / `versionName "1.4.7.13"`（仅改这两个授权字段，不动其它版本字段）
- [x] 1.3 BUILD：`assembleDebug` 成功且产物版本与目标一致

## 2. 交互场地基

- [x] 2.1 RED：新增 `InteractiveFieldRegistryTest`，断言需求门（无活跃交互时**零邻居查询、零矩阵运算、零 Snapshot 写入**，但 `LayoutCoordinates` 引用仍被登记）、门开后查询现算矩形且取到当刻真值、`isAttached == false` 的节点被跳过并从活跃集合剔除、活跃集合、邻居上限 K=3、Snapshot 写入帧级合并 ≤16ms、configuration 变化后旧引用不可再被命中（D20 / D21 / CEO 第 4 节）
- [x] 2.2 新增 `ui/unified/field/InteractiveFieldNode.kt`：节点数据持有 `LayoutCoordinates` **引用**（非矩形数值）+ 圆角、短边、`containerScopeId`、采样角色域、z-band、是否 disabled；窗口矩形由 `boundsInWindow()` 现算，不做字段缓存（CEO 第 4 节 `hold-coords-ref`）
- [x] 2.3 新增 `ui/unified/field/InteractiveFieldRegistry.kt`：`register/update/unregister`、`hasActiveInteraction` 需求门、活跃节点集合、configuration/窗口尺寸变化时全量 invalidate（mem-105 / mem-112 禁沿用旧坐标）。**门控对象为邻居查询与 Snapshot 写入，不含节点登记**（D20）：登记只写 `LayoutCoordinates` 引用到非 Snapshot 普通字段（不触发重组、不做矩阵运算）；矩形在查询时现算并先查 `isAttached`（CEO 第 4 节 `hold-coords-ref`）
- [x] 2.4 新增 `ui/unified/field/FieldNeighborIndex.kt`：uniform grid 分桶（桶边取 `FusionReachDp` 量级）+ 仅活跃节点触发查询 + 邻居上限 3
- [x] 2.5 新增 `LocalInteractiveFieldRegistry` CompositionLocal；确认 `ui/unified/field/` 无 `data.*` import
- [x] 2.6 把 `UnifiedInteractiveChrome.kt` L1148 起的窗口几何计算（`shape.createOutline` + 四次 `localToWindow` + `register`）**整体下沉出 composition**（D17）：composition 函数体内不得残留任何矩阵变换或 `SnapshotStateMap` 直写。回调（L1138 起的 `onGloballyPositioned`）内唯一无条件动作是登记 `LayoutCoordinates` 引用；`createOutline` 与四次 `localToWindow` 在**需求门开后的查询/注册时刻**执行（CEO 第 4 节 `hold-coords-ref`）；双消费者分发给 `HdrGlowOverlayCoordinator` 与 `InteractiveFieldRegistry`
- [x] 2.7 在 `MainActivity`、`VideoPlayerActivity`、`UnifiedPanel` 三处 Window 根注入注册表；确认无第二份实例
- [x] 2.8 打通 Host / OuterTransform / PanelHost / FormFieldHost 四个接入入口，覆盖九类可按压组件 profile；disabled 节点不登记
- [x] 2.9 GREEN：2.1 单测转绿
- [x] 2.10 BUILD：`assembleDebug` 成功
- [x] 2.11 **QA 量化硬门 —— 判定场景不适配，硬门迁移至 §5**（用户本轮决策 `close_gate`）：原判据「资讯流长列表滚动 jank / P95 不超基线」经核查**对 §2 无效**——资讯卡的来源 chip / 「仅摘要」/「播客」/「收藏」均为无 `onClick` 的 `UnifiedTag`（`isInteractive = false` → 不组合 Overlays → 不组合 PressGlow → 不登记进交互场），Feed 卡本体走 `UnifiedCard` 自有缩放同样不登记；纯 Feed 段滚动时进出 composition 的 PressGlow 组件 ≈ **0 个**，在场仅 4~5 个常驻顶栏按钮。§2 不存在制造帧耗时回归的机制，实测 ±1ms 属内容差异（相隔 7.5h 资讯流刷新 → 标题/摘要字数变化 → 文字测量属 CPU 侧）。已排除的机制、framestats CPU/GPU 拆分证据、场景核查证据链均记入 `manual-qa.md`。**滚动性能硬门推迟至 §5.14**（融球是本次唯一新增绘制与每帧邻域查询的一段，届时须在**标签密集**场景采基线与改造后）；本 task 以「判定 + 留证」完成

## 3. 光晕柔和化（需求 4 · 前移）

- [x] 3.1 RED：新增 `InteractiveChromeGlowSoftnessRegressionTest`，死断言 peak / alpha / feather / scale 各既有下限常量未被下调（mem-076 / mem-087）→ 18 项，首轮 4 红（frag 未改）
- [x] 3.2 改 `assets/shaders/fs_hdr_glow.frag`：包络叠加更宽次级 halo 层 + 极角谐波扰动（边缘非正圆）+ 沿运动方向拉伸拖尾（绒毛感）
- [x] 3.3 新增可空子对象 `GlowNeighborhood?`（D19）承载运动方向向量；`GlowPointParams` 只加这一个字段，**不平铺**；无邻域时为同一 `null` 引用、不构造新对象；`HdrGlowGLRenderer` 传对应 uniform，空值时渲染与既有行为等价
- [x] 3.4 SDR 路径同步同一包络几何（featherStops 等），仅峰值上限不同
- [x] 3.5 **三项柔化量以相对比例定义**（D14）：`GlowPolarPerturbationAmplitude` ±0.06–0.10（相对半径）、`GlowSecondaryHaloRadiusMultiplier` 1.8×、`GlowSecondaryHaloAlphaMultiplier` 0.25×、`GlowMotionTrailMaxLengthOfRadius` 1.6×；断言叠加后整体峰值不高于既有峰值（柔化不得变相提亮）
- [x] 3.6 GREEN：3.1 单测转绿（18/18）；全量 2185 tests / 0 failures；`assembleDebug` 通过且 APK 内 shader 已更新
- [x] 3.6a **真机主观 QA 否决 → 归一方向反转 + 核改柔球融合**（用户本轮决策 `unify_narrow` + `offset_blobs`）：首版把两条路径统一到**宽核**，真机反馈「以圆形为核心 / 分了三层 / 很容易照亮整个组件」。量化归因：宽核使亮核半高 0.144 → **0.487**（3.4×）、可见外缘 α>2% 由 0.50 → **1.48**（越过组件对角），t=1 处主层/次级 halo 导数拐点被看成第三层；且半径调制效果随 `t → 0` 归零，**结构上做不出非圆的核**。修正三项：① 主包络回到窄核基线（与 1.4.7.12 逐点相同，柔化只由叠加项承担）；② 新增偏心柔球场 `glowCoreFieldT`——距离场域 `glowSmoothMin` 取并集（metaball smooth union，§5 复用同一原语），smooth-min 恒 ≤ min ⇒ 中心处主球 `t=0` ⇒ 并集 ≤ 0 ⇒ **峰值与柔球取值无关、按构造锁死**（原以为需 `瓣心距/球半径 > k` 的充分条件，实为多余约束，且它把 `k` 卡在 0.10 导致核碎成四个亮点；已改为无条件断言 + 四档 `k` 扫描）；③ SDR 以 `BlendMode.Lighten`（逐通道 max）近似场域并集——`Plus` 会冲过峰值、`SrcOver` 会在球边留暗圈。④ **柔球须取有符号距离** `dist − ρ` 而非归一化 `dist / ρ`：后者只在球心一点取 0 ⇒ 四颗球各出一个孤立 α=1 尖峰、主包络在 `t=0.05` 已跌到 0.865 ⇒ α≥0.999 集合为 **4 个连通块**（`r=0.15` 环上谷/脊 0.573），核仍碎成分离亮点，与调参无关；且首轮补的那道门沿「中心→瓣心」采样（那是**脊**）故误放行。改有符号距离后内部连通、整体饱和成单一非圆平台，外圈等高线是其等距外扩 ⇒ 非圆保持到近峰值处。定值 `off/ρ/k = 0.05 / 0.07 / 0.05`：α≥0.999 连通块 **1**、峰值 1.0 逐位不变、近峰值非圆度 **1.221**、α=0.5 亮核 0.253–0.289、可见外缘 0.668–0.760、**每条**等高线偏离 ≤ 0.092 全落 D14 内。新增 `GlowContourDeviationBand = 0.06f..0.10f` 作区间真值（原断言误把运行值 0.08 当上限）；并据此发现 `nonRoundness ≥ 1.25` 在 D14 内**数学不可达**（上限 1.222），已改为按区间下限反推 1.128 + 「近峰值非圆度 > 远处」方向性断言。形态门换为 `brightCoreIsOneConnectedRegionNotSeparateHighlights`（连通块数）、`peakPlateauStaysSmallEnoughToKeepLayering`，并扩充 shader 镜像门禁止退回 `/ ρ`。全量 **2197 tests / 0 failures**；`installDebug` 已装（`versionName=1.4.7.13-debug`、`lastUpdateTime=2026-08-13 13:18:36`）
- [x] 3.6b **真机主观 QA 通过**：用户本轮对 3.6a 版（窄核基线 + 有符号距离柔球并集 `0.05 / 0.07 / 0.05`）反馈「效果挺好的」。三项否决点（圆核 / 三层 / 照亮整个组件）均不再复现，§3 视觉方向定案。用户未逐项区分核形态与拖尾，故拖尾单项按「随整体通过」记录，未另行单独确认
- [x] 3.7 **BUILD + QA 量化硬门**（STOP_5 `accept-subjective`）：主观 3.6b 已过；量化对比因改造前参考帧未采而关闭，不重建 1.4.7.12 对照
  - 主观确认部分已由 3.6b 完成；**仅剩量化对比**，卡在「改造前参考帧未在改动前采集」这一决策点（重建旧构建须动 git，属用户授权范围）

## 4. 邻域边缘光（需求 2）

- [x] 4.1 RED：新增 `EdgeLightGeometryTest`，断言受光带位于邻居轮廓内侧、仅朝向侧受光、距离衰减单调、自身轮廓外无发散光环；另锁 D14 带宽/峰值倍率、shader 镜像、SDR 色标与「中心距而非矩形间距」语义
- [x] 4.2 `GlowNeighborhood` 内承载至多 3 条 `GlowEdgeLightBand`（邻居窗口矩形 + 圆角 + 带宽 + 标量强度）；`HdrGlowGLRenderer` 逐点上传 `uEdgeRect[3]` / `uEdgeBand[3]`（空槽 strength=0 早退）。任务原文「不是 uniform 数组」按「单点一次 draw、每点自带 3 槽」落地，数组是槽位打包而非多点 batch
- [x] 4.3 改 `fs_hdr_glow.frag`：遮罩 `max(envelope * shapeMask, edgeBand)`；自身 `roundedRectSDF + shapeMask` 原样保留；受光带**不乘** shapeMask
- [x] 4.4 SDR 路径：受光节点 `drawBehind` 读 `illuminationsOf`，`clipPath(自身轮廓)` + 径向渐变（圆心=光源光晕中心）。合成用 `BlendMode.Lighten` 而非任务原文的 `Plus`——`Plus` 会在两侧同时受光时叠过光源峰值（与柔球核同一约束）
- [x] 4.5 浅色主题下受光带改用 `MaterialTheme.colorScheme.primary` tint，暗色底仍为白
- [x] 4.6 **受光带峰值用相对倍率**（D14）：`EdgeLightPeakAlphaOfSourceGlow = 0.42` ∈ 0.35–0.50；HDR 峰值真值 `GlowHdrEnvelopePeakAlpha = 0.66` 与 shader `clamp(0.66 * combined)` 共用；淡入淡出曲线收口为 `interactiveChromeGlowFadeIn/Out`
- [x] 4.7 **预选中态接入边缘光**（D15）：面板热区登记 `fusionEligible = false`，预选中时 `markActive` + 发布 emission；嵌套包含（底板包住 TAB）从邻居中剔除。融球绘制尚未落地，本字段是 §5 的结构门闩
- [x] 4.8 GREEN + BUILD + QA：单独邻居内缘带经多轮真机否决（内部小光点 / 对不齐胶囊 / 空侧虚拟组件）。**用户本轮 `auth_fusion` 拍板停掉单独边缘光**，改由 §5 融合 SDF 裁切本组件光晕，使光晕外围经融球出现在相邻组件上、松手随同一道光晕消散。本 task 以「否决 + 停画」完成，视觉验收并入 §5.14。

## 5. 液态融球（需求 1）

- [x] 5.1 RED：新增 `InteractiveFusionGeometryTest`，断言 polynomial smooth-min 曲线、`FusionReachDp = 20dp` 触发窗口、`d` 单调映射；新增 `isFusionEligible` 单测覆盖四条结构边界排除判据
- [x] 5.2 新增 `InteractiveFusionGeometry.kt` 纯函数：smooth-min 颈部、场吸引强度（相切 t=0.5、深入相交 t=1）、`isFusionEligible(a, b, dividers)`
- [x] 5.3 结构分隔矩形登记：顶栏底缘 / 底栏上缘 / 侧栏边界由既有 chrome 组件布局时登记，不要求 Screen 手写特判
- [x] 5.4 **位移上限上调**（本轮用户授权）：`UnifiedInteractiveChromePhysics` 位移上限系数 `0.26 → 0.34`；**不改** `ContentDeformReachOfShortEdge`(1.75) 与单段 tanh（mem-074）；同 task 同步更新 `LiquidGlassDeformTest`（mem-075 / mem-056）
- [x] 5.5 方案 C 亮度：Kyant 2.0 `EffectsScope` 无 `runtimeShaderEffect`；HDR 光晕走 `glowSmoothMin(selfSdf, neighborSdf, k)`。**组件本体**由按压层 [UnifiedInteractiveChromeFusionBody] 用与底板相同的玻璃/实色画出间隙桥（D9 越界、不盖邻居文字）
- [x] 5.6 方案 B Path：间隙桥四边形 + 自身圆角矩形（[fusionGapBridgeQuad]），与 HDR 共用 [fusionSmoothMin] 强度；**保留**方案 B 页 Haze 不短路
- [x] 5.7 融球颈部高光**并入被按压节点的既有光点**作为 `GlowFusionPartner` uniform（D18），**不新增独立 glow point**；亮度只在 overlay 产生
- [x] 5.7b `HdrGlowGLRenderer.drawQuad` 改为覆盖光点影响范围的局部矩形（D18）；影响范围纯函数 [glowInfluenceRect]（中心 / 半径 / 羽化 / 拖尾 / 融合邻居 AABB）
- [x] 5.8 颈部绘制归属：只取一条融合邻居；由被按压节点在自身抬升层画出间隙桥（D9）；互为邻居时 [fusionNeckOwnerId] 仍取 id 较小者避免双绘叠色
- [x] 5.9 无障碍 `ANIMATOR_DURATION_SCALE == 0` 时 `animateInteractiveChromeDeform` 取静态终态（保留视觉，去过渡动画）
- [x] 5.10 **颈宽区间用相对比例**（D14）：`FusionNeckMinWidthOfShortEdge = 0.18`（刚相切）、`FusionNeckMaxWidthOfShortEdge = 0.45`（完全融合）；同一函数供方案 B / C 共用，随组件短边自适应
- [x] 5.11 **多邻居只取被推近的最近邻居**（D16）：`approachDelta > 0` 降序取首个；等距按 id 锁死；全部未推近时回退场吸引取最近（用户停掉边缘光后轻点仍须出雏形）；密集 chip 行全场一条颈部
- [x] 5.12 **松手回弹期颈部跟随 spring 收细**（D15）：颈宽继续由实时间距驱动的 `fusionFieldStrength`，随 `animateInteractiveChromeDeform` 回弹单调收细至自然断开，禁止松手帧硬切断
- [x] 5.13 GREEN + BUILD：铁律 + field 守卫单测绿；`assembleDebug` / `installDebug` 成功，debug 包 `com.xmankevin.lightspot.debug` versionName `1.4.7.13-debug` lastUpdateTime `2026-08-14 00:34:09`
- [x] 5.14 QA：**withdrawn**（STOP_5 `close-withdrawn`）：融球真机否决后拆除，本项无对象
- [x] 5.15 **滚动性能量化硬门**：**withdrawn**（STOP_5 `close-withdrawn`）：交互场已拆，硬门失去对象

## 6. 菜单四象限对齐（需求 3-b · 前置于融球桥）

> 顺序依据 CEO 第 3 节（用户选 `swap-align-first`）：融球桥需消费本段推导的 `TransformOrigin`，故对齐先行。

- [x] 6.1 RED：新增 `MenuCornerAlignmentTest`，断言四象限映射、`TransformOrigin` 推导、`popupAlignment` 不在公开参数列表
- [x] 6.2 新增 `resolveMenuCornerAlignment(anchorRect, menuSize, windowSize, margins, gapPx, layoutDirection)` 作为全站唯一对齐决策函数，并推导 `TransformOrigin` 供缩放与融球桥共享
   - 落在 `ui/unified/menu/MenuCornerAlignment.kt`：`MenuCorner` 四值枚举 + `MenuWindowMargins` + `resolveMenuCornerAlignment` / `menuTransformOriginFor` / `menuHorizontalWrapAlignment` / `menuTopLeftFor`
   - **签名里没有 Screen / 页面 / 调用点身份**，结构上不可能按 Screen 分叉（mem-049 由此收紧而非放宽）
   - **「象限」与「余量更大的一侧」经证明同判据**（对称边距下 `roomDown > roomUp ⟺ 锚点中心 < windowH/2`），故不存在「首选象限放不下需翻面」的分支；超长菜单由位置提供者按边距 clamp，共享角不变——这是 §7 融球桥能直接复用 origin 的前提
   - 纵向落点恒为「锚点边 ± gap」，`MenuAnchorGapDp = 4.dp` 收口原先散落 27 处的 `popupOffset.y = 按钮高 + 4dp`
- [x] 6.3 从 `UnifiedMenu` 公开 API 移除 `popupAlignment` 入参（`UnifiedMenuOverlayEntry` / `UnifiedMenuOverlayHost` 同步移除；`MenuPopupPositionProvider` 改吃 `MenuCorner`；`wrapContentWidth` 的横向贴边方向由共享角推导，不再写死 `Alignment.Start`）
- [x] 6.4 走查全部现有 `UnifiedMenu` call site：**27 处 / 14 个文件**，同时移除 `popupAlignment` 与承载间距语义的 `popupOffset`，无一处保留 Screen 例外分支（mem-049）
   - `PodcastPersonalizationScreen.kt`(6) · `AiCapabilitySettingsScreen.kt`(4) · `TopicClassificationScreen.kt`(3) · `PodcastFullScreen.kt`(2) · `SummaryCard.kt`(2) · `MyAiProfileScreen.kt`(2) · 各 1 处：`UnifiedPanel.kt`、`UnifiedFilterDropdownBar.kt`、`TopicTagChipWithMenuGrid.kt`（并顺带移除已无用的 `density` 入参）、`PodcastScreen.kt`、`HomeScreen.kt`、`MoreSettingsScreen.kt`、`LlmSettingsScreen.kt`、`ArticleScreen.kt`
   - 连带清理：上述文件中因 `popupOffset` 消失而失效的 `LocalDensity.current` / `IntOffset` import
- [x] 6.5a GREEN：`:app:testReleaseUnitTest` 全量 **2212 通过 / 0 失败**
   - 期间暴露一处**既存**脆弱点（HEAD 同样存在，非本段引入）：`UnifiedInteractiveChromePressGlow` 在 composition 体里**无条件**读 `AppContainer.hdrCapabilitiesRepository`，Robolectric 下未初始化 `AppContainer` 的测试类按执行顺序偶发 `UninitializedPropertyAccessException`。修法是把两层门控改为**短路展开**（coordinator 非空 → API 34+ → 开关开 → 才查设备能力），`shouldRenderHdr` 语义不变；同时省掉 Preview / 无 overlay 宿主下每次重组的能力查询
- [x] 6.5b QA：**关闭**（STOP_5 `drop-menu-deform`）：菜单不从按压形变弹出，四象限真机确认不作本 change 验收

## 7. 菜单融球桥（需求 3-a）

- [x] 7.1 **withdrawn**（STOP_5 `drop-menu-deform`）：交互场已拆，菜单不从按压形变取 bounds
- [x] 7.2 **withdrawn**：菜单融球桥不做
- [x] 7.3 **withdrawn**
- [x] 7.4 **withdrawn**：出入场仍为 220/180ms tween
- [x] 7.5 **withdrawn**

## 8. 测试与验证

- [x] 8.1 **withdrawn**（STOP_5 `glow-only-gaps`）：融球 clip 回归无对象
- [x] 8.2 **withdrawn**：融球视觉预算无对象
- [x] 8.3 **withdrawn**：交互场状态矩阵无对象
- [x] 8.3a 新增 `HdrGlowQuadBoundsTest`（D21）：影响矩形包住羽化+拖尾
- [x] 8.3b **withdrawn**：融球几何补测无对象
- [x] 8.3c `GlowNeighborhood` 零分配：无运动为 `null`（`GlowNeighborhoodAllocationTest`）
- [x] 8.3d **withdrawn**：注册表 D20 无对象
- [x] 8.4 未触及 mem-104 所列 glass session suite，无需同步
- [x] 8.5 六项铁律回归 + `UnifiedDialogWidthRegressionTest` + `LiquidGlassDeformTest` 全绿（STOP_5 后补跑）
- [x] 8.6 `assembleDebug` + `installDebug`：`com.xmankevin.lightspot.debug` `1.4.7.13-debug` `lastUpdateTime=2026-08-14 00:57:04`
- [x] 8.7 QA 矩阵：HDR × 液态玻璃四种组合走光晕柔化；STOP_6 用户 `all-four-pass` + `user-verified-ok`
- [x] 8.8 lintRelease：error **8**（基线 8，未劣化）；Gradle 因既有 NewApi 仍非零退出
- [x] 8.9 本 task 完成

## 9. 文档

- [x] 9.1 **README 与 UPGRADE 刷新**：UPGRADE 新增 1.4.7.13 块（光晕柔化保留；融球/边缘光撤回；菜单象限对齐代码在、不从形变弹出）；不写薄摘要（mem-083）
- [x] 9.2 README 当前版本改为 1.4.7.13 并指向 UPGRADE 锚点
- [x] 9.3 自检：与撤回后实现一致
