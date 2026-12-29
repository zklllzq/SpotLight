本 change 跳过视觉 mockup 审阅。

## 1. 迷你播放器

- [x] 1.1 按压与按钮同源 · type: behavior。RED：单测在圆仍只用自身放大时失败。GREEN：圆走统一按压的形变、位移、光晕和消散，按下立即开始。BUILD：`./gradlew :app:testReleaseUnitTest --tests '*MiniPlayer*'` 通过。本 task 完成
- [x] 1.2 上下缘光照外条 · type: behavior。RED：没有上下内缘光时单测失败。GREEN：缘光与底岛外条现有上下内缘光一致，源码不恢复邻居融球。BUILD：同上单测通过。本 task 完成
- [x] 1.3 跟着外条动且留在玻璃外 · type: behavior。RED：圆不读外条位移和缩放时单测失败。GREEN：手机外条的位移和缩放带动圆，圆不是玻璃层的子节点；横屏没有对应形变时不新造。BUILD：同上单测通过。本 task 完成
- [x] 1.4 手势优先级 · type: behavior。RED：单击仍直接打开全页时单测失败。GREEN：拖拽只跟着外条、双击停止并取消单击、长按且未拖拽才打开全页、单击在双击等待后切换播放。BUILD：手势单测通过。本 task 完成
- [x] 1.5 停止后留 3 秒 · type: behavior。RED：一停止圆就消失时单测失败。GREEN：3 秒内仍显示，进度环倒计时并使用全页停止按钮的颜色，单击取消停止，到点隐藏。BUILD：倒计时单测通过。本 task 完成

## 2. 进度环高动态

- [x] 2.1 已播放弧走现有一层 · type: behavior。RED：已播放弧不听高动态开关时单测失败。GREEN：已播放弧在现有高动态层上用主题色，未播放更淡；开关关闭或没有高动态时用普通主题色；不新增第二层，不把主窗口改成高动态。BUILD：进度环单测通过。本 task 完成

## 3. 深色页面底

- [x] 3.1 页面底改为深灰 · type: behavior。RED：暗色页面底仍是纯黑时单测失败。GREEN：暗色页面底为 `#121212`，卡片保持 `#1A1A1A`（比页面底更浅），全屏看图和视频窗口底仍是纯黑。BUILD：主题单测通过。本 task 完成

## 4. 收起时光晕

- [x] 4.1 三处收起更快且看得见 · type: behavior。RED：返回、关弹窗、收面板仍只用平时时长时单测失败。GREEN：这三处用现成的离开更快一档，收起开始时光晕仍在，返回不因此推迟；平时点击时长不变。BUILD：光晕时序单测通过，且 `UnifiedInteractiveChromeGlowReleaseMs` 仍是 640。本 task 完成

## 5. 横屏选中描边

- [x] 5.1 到位就开始淡 · type: behavior。RED：描边要等卸正文才开始淡时单测失败。GREEN：位移到位即开始现有淡出，文章会话的清空仍在收回播完之后。BUILD：描边时序单测通过。本 task 完成

## 6. 播客收起时长

- [x] 6.1 收到圆的整段与展开一样长 · type: behavior。RED：收到迷你播放器的内容提前淡没时单测失败。GREEN：这条路径看得见的收起与展开一样长，时长结束前不卸内容。BUILD：收起时长单测通过。本 task 完成

## 7. 命令目录

- [x] 7.1 单击和长按的命令跟上 · type: behavior。RED：目录仍把单击迷你播放器写成打开全页时守卫失败。GREEN：单击是暂停或播放，长按打开全页，竖屏和横屏都写清。BUILD：`./gradlew :app:testReleaseUnitTest --tests 'com.xmankevin.lightspot.cli.CliAdapterSourceGuardTest'` 通过。本 task 完成

## 8. 版本与文档

- [x] 8.1 版本号更新 · type: verify-build。核对当前 `versionName` 1.5.0.05、`versionCode` 15005，只把这两项写成 1.5.0.06 和 15006。BUILD：`./gradlew :app:tasks` 能读到新版本，且没有改其它版本字段。本 task 完成
- [x] 8.2 README 与 UPGRADE 刷新 · type: verify-build。UPGRADE 新增 1.5.0.06 块，README 与本 change 对齐。自检没有重复段落。本 task 完成

## 9. 回归

- [x] 9.1 玻璃和形变回归仍在 · type: verify-build。跑 `AnrNoDegradeVisualMotionRegressionTest`、`LiquidGlassBlurBackendAnrRegressionTest`、`InteractiveChromePressBlurNoTintOnlyRegressionTest`、`UnifiedTagPressTransformRegressionTest`。BUILD：四项通过，且本 change 没有为通过而关掉形变或玻璃。本 task 完成
- [x] 9.2 不劣化进页与滑动优化，不新增采样层和高动态层 · type: verify-build。对照 `docs/architecture/constraints.md` 与 Android 分册 §A10，以及 `aec0bc55`。GREEN 必须同时满足：迷你播放器不新增 `rememberLayerBackdrop` 或新的高动态 Surface；进度弧只登记到现有光晕层；描边淡出进度不作为列表项的逐帧参数；封面预热、速览快照、着色器缓存、logo 缓存的实现不被删改。BUILD：`FeedCoverViewportPrefetchPlanTest`、`FeedCoverPrefetchCoverageGuardTest`、`FeedListRecompositionGuardTest`、`ArticleInsightSnapshotTest`、`RuntimeShaderCacheGuardTest`、`UnifiedSkippableMotionTest`、`SourceLogoCacheMemoTest`、`ReadLaterSortAndGroupCacheTest`、`HdrGlowOverlayCoordinatorTest`、`HdrGlowLayerHdrPolicyTest`、`NestedGlassSampleSourceGuardTest`、`V14803GlassSampleArchGuardTest`、`BottomCapsuleIslandSamplingRegressionTest` 全部通过。本 task 完成
