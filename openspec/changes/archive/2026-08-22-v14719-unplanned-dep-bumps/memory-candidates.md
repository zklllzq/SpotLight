# Memory Candidates

- confidence: high · OkHttp 5 在 Android runtime classpath 上是 `okhttp-android`，不一定有 `okhttp`。钉点守卫要扫解析后的 `com.squareup.okhttp3:*`。
- confidence: high · AGP 9 下 `testReleaseUnitTest` 不能在根脚本里 `tasks.named` 过早取；用 `tasks.matching`.configureEach。
- confidence: high · 本仓不要并行两个 Kotlin compile（debug+release），Kotlin daemon 会 OOM。
- confidence: high · baselineprofile 插件 1.4.1 不能配 AGP 9；走 1.5.0-alpha07 线。
- confidence: high · 无 `compileReleaseAndroidTestKotlin` 时，`compileDebugAndroidTestKotlin` 即项目等价；禁 connectedAndroidTest。
- confidence: high · 覆盖安装后封面「又转圈」且 CDN `getaddrinfo`：先查 `CoilCacheCleaner` 是否和 `FeedCachePrunePolicy` 分叉（pubDate<=0 清图但条目仍在列表），不要先改 OkHttp/Coil 网络栈。
- confidence: high · 横屏分割线：限位外只许一点橡胶（`dampedAdaptivePaneWidth` / `visualWidthDp()`），滑块禁止未阻尼跟到屏边。光晕必须留在滑块内：手指局部 coerce 进手柄、禁 `allowGlowCenterOverflow`、`confineGlowToHostShape`（硬裁 + 禁窗口 HDR overlay）。勿为「跟手」把光晕画到组件外。
