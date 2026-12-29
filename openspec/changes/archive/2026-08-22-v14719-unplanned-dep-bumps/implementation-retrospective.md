# Implementation Retrospective

## Bug 修复链

- writeV14719OkHttpClasspath：`tasks.named("testReleaseUnitTest")` 在 AGP 配置完成前找不到任务 → `tasks.matching { name == testReleaseUnitTest }.configureEach`。轮数 1。
- 并行 `:app:compileDebugKotlin` + `compileReleaseKotlin`：Kotlin daemon OOM。改为单任务 `--no-parallel`。轮数 1。勿再犯：本仓不要一次拉两个 Kotlin compile。
- STOP_6 Ars 封面重载：`CoilCacheCleaner` 把 pubDate 解析失败（<=0）当成该删，feed 列表却保留该条。覆盖安装强制裁剪后列表还在、图被 evict。改为 `FeedCachePrunePolicy.shouldRemoveForAgePrune`。轮数 1。
- STOP_6 平板横屏：拖分割线松手/横竖切换正文图闪空 — preview 键含栏宽 + HD 缓存被清。改为 URL hold painter，栏宽变化不再 remove HD。轮数 1。
- STOP_6 分割线限位 — 误把滑块改成未阻尼跟手到屏边。已改回：滑块与内容栏共用 `visualWidthDp()` 橡胶；禁 `overlayFollowWidthDp`。轮数 3。
- STOP_6 滑块光晕仍出手柄 — 窗口 HDR overlay 与 12dp 手柄平移错位 + 父级 `clip=false`。改为 `confineGlowToHostShape`：光晕硬裁进胶囊，禁窗口 HDR。不降形变、不关玻璃。轮数 4。
- STOP_6 误允许 `allowGlowCenterOverflow` / 光晕中心超出 0..1 — 用户看见光晕从组件外消散。已禁。勿再开。

## 组件回归风险

- OkHttp 5 在 Android 解析为 `okhttp-android:5.4.0`，classpath 上没有 `okhttp` 坐标。守卫必须认平台 artifact，不能只 grep `okhttp:5.4.0`。
- Coil 网络栈被 force 到 5.4.0；图片路径须真机冒烟，单测不能代替。
- media3 1.10：`TrackSelectionParameters.Builder(Context)` 弃用警告，未改调用方（非红灯）。
- Window 1.5.1：未改 `RotationPageStatePreserver`；折叠/分屏标未测。

## 反复修改与试错

- baselineprofile 插件 1.4.1 与 AGP 9 不兼容（仓库注释）。G 批保持 `1.5.0-alpha07`，只升 macro/profileinstaller 1.4.1。勿把插件退回 1.4.1。
- `:app:compileReleaseAndroidTestKotlin` 不存在；F 批用 `compileDebugAndroidTestKotlin` 作项目等价。勿再强求 release androidTest 任务名。

## 最终行为

- catalog A–G 钉点 + versionName `1.4.7.19` / versionCode `14719`。
- OkHttp 5.4.0 force：`okhttp` / `okhttp-android` / `okhttp-jvm` + logging-interceptor；解析后无 4.x。
- HDR 两份 PlayerView XML Robolectric inflate 绿。
- Haze `2.0.0-alpha03` / Backdrop `2.0.0` / AGP 9.3.1 / BOM 2026.08.00 / Coil 3.5.0 未升。
- STOP_6 `user-verified-ok`（2026-08-22 23:11）。折叠铰链 `skip-no-device`（无折叠屏，本发不测，不得勾 PASS）。
- 图 prune 与 feed prune 对齐；正文图 URL hold；播客关能力门禁 + toast；底栏全选走 `adaptiveTabSelectedColor`。
