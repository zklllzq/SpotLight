# Tasks

## 1. 超长图打开必须清楚 · type: behavior

- [x] **RED**：写测试，超级长图已有糊缓存时不得把糊结果当最终图；未就绪时是加载中；就绪后再次打开仍清楚。禁止只对单个链接写分支。期望红。
- [x] **GREEN**：所有超级长图走同一条缓存路径换成清楚结果，不按每个像素宽度新增缓存键。删掉若有的单链接特例。同一测试绿。
- [x] **BUILD**：`./gradlew :app:compileReleaseKotlin` 通过，且第 10 条四条硬边界的测试仍通过。
- [x] 本 task 完成

## 2. 刷新状态与回到前台 · type: behavior

- [x] **RED**：写测试，切走栏目再回来时刷新状态不悬挂；驻留生效且超过 30 分钟仍会自动刷新；搜索模式仍不能下拉。期望红。
- [x] **GREEN**：实现上述三条，且不关闭驻留、不拆玻璃和按压，自动与手动仍共用一趟刷新。测试绿。
- [x] **BUILD**：`./gradlew :app:compileReleaseKotlin` 通过，且第 10 条的测试仍通过。
- [x] 本 task 完成

## 3. 冷启动后回到顶部 · type: behavior

- [x] **RED**：写测试，冷启动后立刻上滑超过现有阈值时回到顶部必须出现，且不改阈值。期望红。
- [x] **GREEN**：显隐补上首帧高度尚未量到的情况。不改回顶动画。测试绿。
- [x] **BUILD**：`./gradlew :app:compileReleaseKotlin` 通过，且第 10 条的测试仍通过。
- [x] 本 task 完成

## 4. 统一图标 · type: behavior

- [x] **RED**：写守卫，页面和业务不得直接引用 Material 图标，调用处不得写死尺寸字面量；「全部状态」四项仍无前置图标。期望红。
- [x] **GREEN**：图标表并入三份小集，现有引用改走档位，每个位置仍是原来那张图。实心/线性与同义不同图逐项写入 `docs/architecture/design-change-ledger.md`。测试绿。
- [x] **BUILD**：`./gradlew :app:compileReleaseKotlin` 通过，且第 10 条的测试仍通过。
- [x] 本 task 完成

## 5. 调试读屏再点 · type: behavior

- [x] **RED**：`CliScreenReadGuardTest` 不存在或断言失败。目录每条命令恰好一类；文字、图像、视频、形状登记；观察含当帧矩形与状态；控件命令有前置条件；按下不接受坐标、不用截图像素。
- [x] **GREEN**：调试包实现当帧读屏与按可点区域点按。位置走坐标链。正式包钩子不安装。删掉旧的错误路径，不留空分支。第 10 条列出的读屏、玻璃、高动态和进页滑动测试通过。
- [x] **BUILD**：`./gradlew :app:compileDebugKotlin :app:compileReleaseKotlin` 通过。
- [x] 本 task 完成

## 6. 资讯顶栏搜索圆钮 · type: behavior

- [x] **RED**：写测试或守卫，未搜索时顶栏是「聚光」加大标题右侧搜索圆钮，「选择标签」不在默认顶栏；点开后出现搜索框；退出仍用实测顶栏高度。期望红。
- [x] **GREEN**：按听见页的标题加圆钮做过渡，不改芯片边距，过渡中裁切、展开后不裁。测试绿。
- [x] **BUILD**：`./gradlew :app:compileReleaseKotlin` 通过，且第 10 条的测试仍通过。
- [x] 本 task 完成

## 7. 版本号更新 · type: verify-build

- [x] **Verify**：`app/build.gradle.kts` 现为 versionName `1.5.0.08`、versionCode `15008`。
- [x] 写入 versionName `1.5.0.09`、versionCode `15009`。不改其它版本字段。
- [x] **BUILD**：产物版本与上述目标一致。
- [x] 本 task 完成

## 8. README 与 UPGRADE 刷新 · type: verify-build

- [x] **Verify**：`UPGRADE.md` 当前块是 `1.5.0.08`。
- [x] 新增 `1.5.0.09` 块，写入本版用户可见变更。`README.md` 与之对齐。无重复段落。
- [x] **BUILD**：文档与 `app/build.gradle.kts` 版本一致。
- [x] 本 task 完成

## 9. 读屏的架构说明和说明书 · type: verify-build

- [x] **Verify**：`docs/architecture/constraints.md` 还没有读屏条目；`docs/architecture/constraints-android.md` 还没有对应分册；`.cursor/rules/app-cli-sync.mdc`、`.cursor/rules/development-defaults.mdc`、`docs/architecture/agent-process.md`、命令说明书和 `.cursor/skills/lightspot-cli/SKILL.md` 还没有「先读当前屏的文字、位置、状态和含义」。
- [x] 按规格把这句写进上述文件。新条目必须带已经存在的测试类。不新增玻璃采样层，不改正式包采集。
- [x] **BUILD**：`./gradlew :app:testReleaseUnitTest --tests 'com.xmankevin.lightspot.test.guard.ArchitectureDocGuardTest' --tests 'com.xmankevin.lightspot.cli.CliScreenReadGuardTest'` 通过。
- [x] 本 task 完成

## 10. 四条硬边界 · type: verify-build

- [x] **Verify**：改动前，封面预热、列表重组、速览快照、着色器缓存、来源标志缓存、液态玻璃和单一高动态层的现有测试是通过的。记下 `layerBackdrop`、高动态光晕和运行时着色器的构造点数量。
- [x] 本版全部任务做完后，这些测试仍然通过。构造点只许保持或减少。没有为单个链接、空条件或未调用重载留下的分支。没有把已作废的「四项不齐不能升版本」写回。
- [x] **BUILD**：下面这组测试通过。

```bash
./gradlew :app:testReleaseUnitTest \
  --tests 'com.xmankevin.lightspot.ui.business.feed.FeedCoverPrefetchCoverageGuardTest' \
  --tests 'com.xmankevin.lightspot.ui.business.feed.FeedListRecompositionGuardTest' \
  --tests 'com.xmankevin.lightspot.ui.business.feed.FeedCoverViewportPrefetchPlanTest' \
  --tests 'com.xmankevin.lightspot.ui.unified.RuntimeShaderCacheGuardTest' \
  --tests 'com.xmankevin.lightspot.ui.unified.UnifiedSkippableMotionTest' \
  --tests 'com.xmankevin.lightspot.util.source.SourceLogoCacheMemoTest' \
  --tests 'com.xmankevin.lightspot.data.prefs.ArticleInsightSnapshotTest' \
  --tests 'com.xmankevin.lightspot.ui.unified.LiquidGlassBlurBackendAnrRegressionTest' \
  --tests 'com.xmankevin.lightspot.ui.unified.NestedGlassSampleSourceGuardTest' \
  --tests 'com.xmankevin.lightspot.ui.unified.V14803GlassSampleArchGuardTest' \
  --tests 'com.xmankevin.lightspot.ui.unified.hdr.HdrGlowOverlayCoordinatorTest' \
  --tests 'com.xmankevin.lightspot.ui.unified.hdr.HdrGlowLayerHdrPolicyTest' \
  --tests 'com.xmankevin.lightspot.ui.unified.AnrNoDegradeVisualMotionRegressionTest'
```

- [x] 本 task 完成

本 change 跳过视觉 mockup 审阅。
