## 1. 分流提示 · type: behavior

- [x] 1.1 RED：单测断言前面真有任务且分流未跑时文案为「将在其他任务完成后刷新分流」，且不是「正在刷新分流」；没有别的任务且未跑时两句都不出现；分流正在跑时为「正在刷新分流」。命令：`./gradlew :app:testReleaseUnitTest --tests '*InboxTriage*Tip*'`（测试名以新建测试类为准），失败断言对得上这三句。
- [x] 1.2 GREEN：同一测试通过。提示改接队列的「前面有任务 / 分流正在跑」，不再用入队前的 running 旗标。
- [x] 1.3 BUILD：`./gradlew :app:compileReleaseKotlin` 通过。
- [x] 1.4 本 task 完成：三句文案与队列状态一致，空列表与有组时同一规则。

## 2. 议题目录排序和筛选 · type: behavior

- [x] 2.1 RED：单测断言已关注段内部按标题首字母，其他段内部按首字母，异常组仍在两段之前。第一颗标签是「全部」且显示全部分组；点另一个标签时列表只剩该组。
- [x] 2.2 GREEN：面板按上述排序；顶部横滑标签的选中状态与播客 TAB 筛选标签相同。16/8/6/40/10 的常量无 diff。
- [x] 2.3 BUILD：`./gradlew :app:compileReleaseKotlin` 通过。对照 `UnifiedTagPressTransformRegressionTest` 仍过。
- [x] 2.4 本 task 完成：目录不用上滑才能找到分组，边距和按压形变未改。

## 3. 右滑更换分组 · type: behavior

- [x] 3.1 RED：单测断言普通组或未分类卡片右滑出现「更换分组」；点击后偏移先回到 0 再打开议题目录；右滑展开时其他卡片收回；目标卡有「更换到这里」；取消后成员仍在原组；确认后成员只在目标组；异常组卡片没有该动作；异常组和原组不能当目标。
- [x] 3.2 GREEN：左滑收藏卡片扩成 `SwipeActionCard`，右滑打开现有议题目录面板（不另做弹窗、不截短列表）。目标判断在 `InboxTriageHeapUserPolicy.canMoveMember` / `moveMember`，Screen 只转发。写入现有 `InboxTriageDataStore` heap 成员，并重写冷启动首屏快照。组序走 `mergeHeapsInPlace(memberMove = true)`，不重排资讯页组序。不新增表、不出现 Room。
- [x] 3.3 BUILD：`./gradlew :app:compileReleaseKotlin` 通过。`InboxTriageHeapMoveMemberTest`、`HomeAiHeapUiGuardTest` 通过。
- [x] 3.4 本 task 完成：取消留在原组，确认后只存在于目标组，重启后仍在目标组。

## 4. 组内档优先 · type: behavior

- [x] 4.1 RED：单测断言同一组里较旧的现在读排在较新的可跳过前面；同一档内新的在前；组与组仍按 24 小时 / 7 天 / 更早，旧的现在读组不会因为档位排到更新的组前面。
- [x] 4.2 GREEN：只改组内比较器。组序函数保持时间档。
- [x] 4.3 BUILD：`./gradlew :app:compileReleaseKotlin` 通过。
- [x] 4.4 本 task 完成：组内顺序与规格场景一致，组序与 mem-254 的组间条款一致。

## 5. 有画像时用画像摘要 · type: behavior

- [x] 5.1 RED：单测断言已有画像时，分流输入用画像摘要，不再另挂实时关注主题和标签、不感兴趣链接、向量贴近度，也不再列一遍阅读标题；没有画像时这些仍在。
- [x] 5.2 GREEN：`AiUserProfileConsumer` 按「有无画像」切换。不新增数据种类。
- [x] 5.3 BUILD：`./gradlew :app:compileReleaseKotlin` 通过。`LlmTaskRouterFacadeGuardTest` 仍过，Router 无新能力入口。
- [x] 5.4 本 task 完成：有画像只用摘要，无画像才用原始附加数据。

## 6. 阅读深度 500 字并重算 · type: behavior

- [x] 6.1 RED：单测断言新事实按每分钟 500 字计算；给定旧的停留和字数，重算结果与 500 字公式一致，而不是留下 350 字的旧比例。
- [x] 6.2 GREEN：常量改为 500。迁移步骤 `reading_depth_500_v14907` 在覆盖升级和个人配置导入后（`runAfterConfigImport`）用已存停留和字数重算；读画像时不顺手重算。
- [x] 6.3 BUILD：`./gradlew :app:compileReleaseKotlin` 通过。`LightSpotV14907MigrationTest` 通过。
- [x] 6.4 本 task 完成：新记录和已存记录都按 500 字/分钟。

## 7. 播客全屏收起和段落模糊 · type: behavior

- [x] 7.1 RED：单测或源码锁断言收起可见时长与展开相同，淡出不得先于滑动结束把页面藏没；非高亮行有模糊且切换时过渡；高亮行不模糊；源码无 Haze。
- [x] 7.2 GREEN：滑层与字幕按规格改。不关 Backdrop，不关按压形变。
- [x] 7.3 BUILD：`./gradlew :app:testReleaseUnitTest --tests 'com.xmankevin.lightspot.ui.unified.LiquidGlassBlurBackendAnrRegressionTest' --tests 'com.xmankevin.lightspot.ui.unified.AnrNoDegradeVisualMotionRegressionTest'` 通过，且 `./gradlew :app:compileReleaseKotlin` 通过。
- [x] 7.4 本 task 完成：收起看起来不比展开短，非高亮模糊有渐变。

## 8. 摘要高度带动分页点和列表 · type: behavior

- [x] 8.1 RED：测试或源码锁断言摘要高度变化时，分页点与下方列表使用同一次高度动画，不存在点先完成、列表再跟的第二套时钟。
- [x] 8.2 GREEN：横滑换页、内容变化、展开收起都走这一次位移。
- [x] 8.3 BUILD：`./gradlew :app:compileReleaseKotlin` 通过。
- [x] 8.4 本 task 完成：三种高度变化下点和列表一起动。

## 9. 亮色按压光改为浅蓝 · type: behavior

- [x] 9.1 RED：单测断言亮色按压光为 `#4080FF`，暗色仍为白；140ms 按入和 640ms 普通消散常量未改；缘光和底栏 rim 源码无本次颜色替换。
- [x] 9.2 GREEN：只改按压 HDR/SDR 光的亮色。
- [x] 9.3 BUILD：`./gradlew :app:testReleaseUnitTest --tests 'com.xmankevin.lightspot.ui.unified.InteractiveChromePressBlurNoTintOnlyRegressionTest' --tests 'com.xmankevin.lightspot.ui.unified.AnrNoDegradeVisualMotionRegressionTest'` 通过。
- [x] 9.4 本 task 完成：亮色光为浅蓝主题色，暗色和时长未改。

## 10. Backdrop 2.0.1 · type: verify-build

- [x] 10.1 Verify：读 `gradle/libs.versions.toml`，backdrop 现为 `2.0.0`；发布说明仅 Compose 1.12；本仓 Compose BOM 为 `2026.08.00`。
- [x] 10.2 将 backdrop 改为 `2.0.1` 后 `./gradlew :app:compileReleaseKotlin`。失败则保持失败，不拆 Backdrop、不加 Haze。
- [x] 10.3 BUILD：编译通过，且 `LiquidGlassBlurBackendAnrRegressionTest` 通过。
- [x] 10.4 本 task 完成：坐标为 2.0.1，玻璃仍是方案 C。

## 11. 版本号更新 · type: verify-build

- [x] 11.1 核对当前 `versionName` `1.4.9.06`、`versionCode` `14906`。
- [x] 11.2 只写入 `1.4.9.07` 与 `14907`。不改其他版本字段。
- [x] 11.3 BUILD：`./gradlew :app:compileReleaseKotlin` 后构建文件中的两个字段与目标一致。
- [x] 11.4 本 task 完成。

## 12. README 与 UPGRADE 刷新 · type: verify-build

- [x] 12.1 UPGRADE 新增 `1.4.9.07` 块，覆盖本变更的用户可见项和 Backdrop、阅读深度重算。不并进 1.4.9.06。
- [x] 12.2 README 与 1.4.9.07 对齐。
- [x] 12.3 自检：无重复版本块，句子与规格一致。
- [x] 12.4 本 task 完成。

## 13. 命令目录 · type: behavior

- [x] 13.1 RED：`CliAdapterSourceGuardTest` 或目录对照在缺「更换分组」（`home.article.move_out`）、「更换到这里」（`panel.heap.move_here`）和目录筛选（`panel.heap.filter`）命令时失败。
- [x] 13.2 GREEN：竖屏链和横屏链都登记新的可点操作。适配器不写 `selectedTab`、`openSubPage`、`scrollToItem`。
- [x] 13.3 BUILD：`./gradlew :app:testReleaseUnitTest --tests 'com.xmankevin.lightspot.cli.CliAdapterSourceGuardTest'` 通过。
- [x] 13.4 本 task 完成：新入口在目录里，旧入口没有被删成僵尸命令。

## 14. 真机实测修正 · type: behavior

- [x] 14.1 议题目录筛选行与内容之间固定 8dp 间隔，不随列表滚动。
- [x] 14.2 统一面板高度跟随内容高度，有过渡且内容按动画高度裁切（`clipToAnimatedHeight = true`），不出现内容先到、面板后到。
- [x] 14.3 面板高度变化时 HDR 按压光晕跟随标签位置重画；不改快照、不降玻璃、不拆回弹。
- [x] 14.4 筛选标签按压/拖拽形变不被标题栏和内容区裁切（ClipEscape + 抬 zIndex），chip 冻结边距不动。
- [x] 14.5 面板内横滑、纵滑渐隐改为透出面板真实背板（DstIn），不再叠第二层玻璃；不用 Haze。
- [x] 14.6 议题目录列表最大高度计入筛选行（`heapIndexFilterHeaderFixedHeight`），能滑到最底。
- [x] 14.7 切换 AI 分流 / 普通列表不重排组别（`allowReorder = false`）。
- [x] 14.8 播客非高亮行模糊调弱，字仍可辨认。
- [x] 14.9 架构对照修正：`FileSizeBudgetGuardTest` 通过；目录分段改名 `HeapIndexCatalogPolicy`；更换分组目标判断收进 Policy；保序只留 `mergeHeapsInPlace` 一套。
- [x] 14.10 分流刷新提示离开时不再先缩小停住：显示、动效 key、回顶与组定位下标统一读 `InboxTriageUiState.refreshTip`，不看 `running`。

本 change 跳过视觉 mockup 审阅。
