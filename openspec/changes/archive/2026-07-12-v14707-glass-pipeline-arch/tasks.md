## 1. 架构契约固化（RED 优先）

- [x] 1.1 写 `GlassSampleSession` 矩阵角色单测（RED：断言每个角色 × marks 组合的 resolve 结果 == 现有 `resolve*` 结果）
- [x] 1.2 写 z-band 契约单测（RED：断言 Menu 94 / Chrome 95 / Dialog 96 / Freeze 100 顺序；spring-back 期持续 elevate）
- [x] 1.3 写 B↔C 切换帧句柄迁移单测（RED：切换时无 double-sample / 漏 blur）
- [x] 1.4 写嵌套浮层 OverlayCapture 栈单测（RED：深度 ≤2 glass-on-glass-on-glass；深度 3 TintOnly + warning）
- [x] 1.5 写 Article 画廊角色单测（RED：Gallery 角色覆盖 TopBar）
- [x] 1.6 写 API 31 钳制单测（RED：API < 33 时 LocalLiquidGlassEnabled=false 即使 DataStore=true）
- [x] 1.7 写「玻璃无推理订阅」单测（RED：ui/unified 内无 LlmTaskRouter/PreVec/onDevice 订阅）

## 2. GlassSampleSession 收敛（GREEN）

- [x] 2.1 新增 `GlassSampleSession.kt` + `GlassSampleRole` 枚举（Page/TopBarList/MenuSample/Card/OverlayExport/Gallery）+ marks（InsidePageSource/InsideTopBarSource/OverlayChromeHost）
- [x] 2.2 Session.resolve 薄委托现有 CompositionLocal；保持树位置语义
- [x] 2.3 `FrostedChrome.kt` 十余 `resolve*Haze*` 改薄委托 Session；删重复实现
- [x] 2.4 `LiquidGlassBackdrop.kt` `resolve*Backdrop*` 改薄委托 Session
- [x] 2.5 `UnifiedGlassSurface.kt` `resolveUnifiedChromeHazeState` / `UnifiedChromeGlassBackground` 内联 when 改走 Session
- [x] 2.6 跑矩阵等价性单测 → GREEN
- [x] 2.7 跑铁律四件套（`AnrNoDegradeVisualMotionRegressionTest` / `LiquidGlassBlurBackendAnrRegressionTest` / `InteractiveChromePressBlurNoTintOnlyRegressionTest` / `UnifiedTagPressTransformRegressionTest`）→ GREEN

## 3. 场景补全（STOP_2 must-fix）

- [x] 3.1 B↔C 切换帧句柄迁移实现：Session 持双句柄；切换时 L3 按 mode 选用；hazeSource 在 C 下仍注册
- [x] 3.2 嵌套浮层 OverlayCapture 栈实现：栈式捕获；内层采外层背板；深度 ≤2
- [x] 3.3 Panel 拖拽 + Tag 按压叠加：拖拽置保护窗；Tag 采 OverlayExport；z 带不变；不降形变
- [x] 3.4 NPU 同档 + 浮层保护窗：浮层/横滑置 `uiPerformanceProtected`；PreVec 缩批/gap；不暂停主 LLM
- [x] 3.5 Article 画廊源纳入 Session：新增 Gallery 角色；覆盖 TopBar Local
- [x] 3.6 API 31 钳制：MainActivity 注入按 `SDK_INT >= 33` 钳制；DataStore 注释同步
- [x] 3.7 每项场景单测 → GREEN

## 4. 性能与观感（故事 B + C）

- [x] 4.1 扩 `uiPerformanceProtected` 至浮层开关/横滑快滑；定义上界（visible + fling + 280ms tail）
- [x] 4.2 PreVec 饥饿退让策略：缩批/gap 不暂停主 LLM；窗口关后一 tick 恢复全批
- [x] 4.3 修采样缺口：顶栏上缘 blur 丢失（mem-088）；MenuSample 含筛选行；glass-on-glass 可见
- [x] 4.4 Panel snapshotFlow 观察范围收窄：只观察 sheet offset fraction，不整 content state
- [x] 4.5 方案 C 误挂 hazeEffect 审查清零
- [x] 4.6 不抬 SolutionC 风格参数表；不改 chip 冻结边距（mem-004/089）

## 5. L4 Host 接线（可分批）

- [x] 5.1 扩展 `UnifiedInteractiveChromeHost` 吸收 Tag ClipEscape 路径
- [x] 5.2 扩展 Host 吸收 CircleButton/CapsuleButton hit-visual 分盒
- [x] 5.3 UnifiedTag 改调 Host；`chipPressPopup` 参数标 `@Deprecated` no-op
- [x] 5.4 UnifiedButton (Capsule/Circle) 改调 Host
- [x] 5.5 删生产 `InteractiveChipPressPopup` 调用；保留仅测符号
- [x] 5.6 跑 `UnifiedTagPressTransformRegressionTest` + `UnifiedInteractiveChromeElevateTest` → GREEN
- [x] 5.7 跑 `InteractiveChipPressPopupMountTest`（遗留时序守卫）→ GREEN

## 6. 版本号更新（STOP_1 授权 bump）

- [x] 6.1 核对当前 `versionName=1.4.7.06` / `versionCode`
- [x] 6.2 写入目标 `versionName=1.4.7.07`（仅改授权字段；UPGRADE 正文归文档 Task）
- [x] 6.3 BUILD：产物版本与目标一致
- [x] 6.4 本 task 完成

## 7. README 与 UPGRADE 刷新（mem-083 全会话摘要）

- [x] 7.1 UPGRADE：新 1.4.7.07 块，覆盖本 change 全主题（玻璃管线架构收敛 + Session + z 带契约 + Host 接线 + 保护窗 + API31 钳制）
- [x] 7.2 README：与本 change 对齐
- [x] 7.3 自检：无重复、与实现一致
- [x] 7.4 本 task 完成

## 8. 回归与真机验收

- [x] 8.1 跑铁律四件套 + `LiquidGlassSolutionCScrimTest` + `LiquidGlassDispatchTest` + `ResolveIndependentOverlayBackdropTest` + `UnifiedDialogBackdropAndPressOverflowRegressionTest` → 全绿
- [x] 8.2 跑新增矩阵/角色/切换/嵌套/画廊/API31 单测 → 全绿
- [x] 8.3 debug 真机：Home 滚动 / 顶栏 Tag 按压 / 开 Menu / 开 Dialog / 开 Panel / 拖 Panel+按 Tag / B↔C 切换 视觉 + 帧时对比
- [x] 8.4 debug 真机：端侧推理并行（NPU 同档）+ 开 Dialog 视觉不变 + PreVec 让路
- [x] 8.5 manual-qa.md 落盘（场景/步骤/期望/证据/状态）
