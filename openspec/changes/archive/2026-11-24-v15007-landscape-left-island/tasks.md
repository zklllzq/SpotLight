## 1. 竖向底岛替换满高左栏 · type: behavior

- [x] RED：宽屏左栏仍绘制满高底板时测试失败；断言左栏改为竖直底岛且满高底板不绘制
- [x] GREEN：宽屏只组合现有底岛胶囊的竖直布局，沿用它已有的兄弟采样和统一光晕层；删掉满高底板调用，不留空分支，不新增 `rememberLayerBackdrop`
- [x] Gradle Wrapper 9.8.2 → 9.9.1（用户 2026-11-22 选「正式升级」）；`ToolchainPinGuardTest`、README、UPGRADE 同步
- [x] 工具链正本经本变更 `android-build-toolchain` 增量同步：当前钉点改为 1.5.0.07 / Gradle 9.9.1，1.4.9.14 改为历史记录
- [x] BUILD：`:app:testReleaseUnitTest` 中该测试通过
- [x] 本 task 完成

## 2. 播放器在上端并且岛让位 · type: behavior

- [x] RED：播放器不在竖岛上端，或出现时岛不让位、按压缩放时播放器自身被放大，测试失败
- [x] GREEN：播放器作为岛的兄弟放在上端；出现时岛让开且间距不变，消失后岛回位；按下只跟岛的上缘平移，播放器不缩放（mem-296）
- [x] BUILD：`:app:testReleaseUnitTest` 中该测试通过
- [x] 本 task 完成

## 3. 摄像头只让开选项 · type: behavior

- [x] RED：选项盖住摄像头挖孔，或岛、光晕、滑块被挖孔拆成两截，测试失败
- [x] GREEN：选项图标和文字让开挖孔；岛的玻璃、光晕和滑块连续并覆盖空档
- [x] BUILD：`:app:testReleaseUnitTest` 中该测试通过
- [x] 本 task 完成

## 4. 上下留白复用竖屏算法 · type: behavior

- [x] RED：竖岛上下留白被写成固定 16，或宽屏被 96 截断，测试失败
- [x] GREEN：上下留白走 `computeBottomToolbarCapsuleLayout`，容器长度为竖直可用高度
- [x] BUILD：`:app:testReleaseUnitTest` 中该测试通过
- [x] 本 task 完成

## 5. 卡片从岛和播放器下面穿过 · type: behavior

- [x] RED：资讯卡、摘要卡、播客卡左滑另画一张，或被盖住的像素不在页面采样里，或空白处仍被满高板挡住，测试失败
- [x] GREEN：同一张卡伸进左栏带；岛和播放器盖住的部分留在现有页面采样；空白处露出卡片（mem-224）
- [x] BUILD：`:app:testReleaseUnitTest` 中 `ListUnderNavigationRailTest` 与本 task 的测试通过
- [x] 本 task 完成

## 6. 父栏顶板铺到左边缘并在岛前收掉模糊 · type: behavior

- [x] RED：父栏顶板仍从左栏右缘开始，或延伸段在岛和播放器的右缘之前模糊未收到 0，或新增了采样层，测试失败
- [x] GREEN：现有顶板这一层延伸到屏幕左边缘，内容位置不变；从原左栏带靠内容的一侧开始变淡，在竖岛与播放器更靠右的边之前模糊和液态玻璃为 0；不新增采样层、高动态层或着色器；右栏顶板不越过分割线
- [x] BUILD：`:app:testReleaseUnitTest` 中该测试通过
- [x] 本 task 完成

## 7. 版本号更新 · type: verify-build

- [x] 核对当前 `app/build.gradle.kts` 为 versionName 1.5.0.06、versionCode 15006
- [x] 写入 versionName 1.5.0.07、versionCode 15007，不改其它版本字段
- [x] BUILD：产物版本与 1.5.0.07 / 15007 一致
- [x] 本 task 完成

## 8. README 与 UPGRADE 刷新 · type: verify-build

- [x] UPGRADE：新增 1.5.0.07 一节，写明竖向左栏、播放器让位、父栏顶板延伸
- [x] README：与本 change 对齐
- [x] 自检：无重复、与实现一致
- [x] 本 task 完成

本 change 跳过视觉 mockup 审阅。

## 9. 不新增采样层、不破坏单一高动态层、不劣化 aec0bc55 · type: verify-build

- [x] Verify：对照架构分册 A9、A10，竖岛与顶板渐隐的实现计划不新增采样源、不嵌套双采、不新开 `HdrGlowOverlayCoordinator` 以外的光晕层
- [x] 改完后这些测试仍按原断言通过，禁止改断言放行：`NestedGlassSampleSourceGuardTest`、`V14803GlassSampleArchGuardTest`、`BottomCapsuleIslandSamplingRegressionTest`、`HdrGlowOverlayCoordinatorTest`、`HdrGlowLayerHdrPolicyTest`、`RuntimeShaderCacheGuardTest`、`FeedCoverPrefetchCoverageGuardTest`、`FeedCoverViewportPrefetchPlanTest`、`FeedListRecompositionGuardTest`、`ArticleInsightSnapshotTest`、`SourceLogoCacheMemoTest`、`UnifiedSkippableMotionTest`、`ListScrollSignalsGuardTest`
- [x] 确认未改 `FeedCoverViewportPrefetch`、速览共用快照、`UnifiedRuntimeShaderCache`、`SourceLogoCache` 的行为
- [x] 本 task 完成

## 10. 设计变更登记 · type: verify-build

- [x] Verify：`docs/architecture/design-change-ledger.md` 尚无竖向左栏与父栏顶板延伸这一行
- [x] 补一行：只加竖直布局与现有顶板强度，不换底岛玻璃配方、采样方式和 HDR 光晕；顶板渐隐不是新光效
- [x] 本 task 完成

## 11. 按真机测试反馈修订 · type: behavior

- [x] 岛贴底、离底边 32dp；播放器在岛上方，岛不让位（取代第 2 条的「岛让位」）
- [x] 选项只在本格内避让摄像头，矮横屏不避让（取代第 3 条的「岛盖住空档」）
- [x] 父栏顶板硬镂空并跟随岛和播放器的按压形变，不留渐隐带（取代第 6 条的「渐隐到 0」）；遮罩着色器在 `ui/unified/`、经 `UnifiedRuntimeShaderCache`
- [x] 换 TAB 时伸进左栏的内容跟随换栏动画，不被裁剪；伸缩写法统一到 `ListUnderNavigationRail.kt`
- [x] 删除旧满高左栏残留（样式、tint 常量、tuning 预设、底色函数、高亮拉长协调器）及其测试，不留空分支
- [x] BUILD：debug / release 编译无错误无警告，全量 `:app:testReleaseUnitTest` 通过
- [x] 本 task 完成
