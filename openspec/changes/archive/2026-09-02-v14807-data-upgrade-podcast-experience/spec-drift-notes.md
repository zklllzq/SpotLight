# Spec Drift Notes

格式：`- [capability] 当前主规格与本 change 最终行为的差异 → Phase 7 处理结论`

- [android-build-toolchain] 主规格仍写 1.4.8.03 的 `V14803VersionPinGuardTest` 必须钉当前 `app/build.gradle.kts` 的 versionName/versionCode。本 change Task 1.3 已把该守卫改为锁 UPGRADE `{#upgrade-14803}` 与 `glass-sample-unified-page-source` 等历史能力，不再要求当前包装停在 14803。V14805 同理（主规格若无 14805 钉点则仅测试侧）。→ Phase 7 归档时把「已发版的 version pin 守卫」改成历史文档/能力钉点，当前包装只由当版授权 bump 守卫负责。
- [android-build-toolchain] 主规格与 `V14718ToolchainPinGuardTest` 原钉 Gradle Wrapper **9.5.0**。本 change 为实现 `lintDebug` 零警告，按用户选择把 Wrapper 升到 **9.7.1**，AGP 仍为 9.3.1；守卫改为锁 9.7.1。→ Phase 7 把主规格当前钉点从 9.5.0 改为 9.7.1，并保留 9.5.0 为 14718 历史记录。
- [unified-interactive-chrome] 按压行程原先用 `Configuration.screenWidthDp/HeightDp`。本 change 按用户选择改为 `LocalWindowInfo.current.containerSize`（分屏/刘海时饱和距离跟窗口走）。→ Phase 7 若主规格写死 Configuration 则改为 WindowInfo。
- [podcast-dynamic-audio] 规格要求正文期间循环且接点无爆音，未写死短小节裁切。实现已改为源曲 8 秒至渐隐前整段、末尾 0.35 秒交叉。→ Phase 7 已写回 delta：循环余量 + 0.35 秒末尾交叉。
- [podcast-playback-state] 自动续播在曲尾 `pauseAtEndOfMediaItems` 后须仍倒计时进下一首。→ Phase 7 已写回 delta。
- [android-build-toolchain] 当前包装 1.4.8.07 / Gradle Wrapper 9.7.1；14803 守卫改钉 UPGRADE 历史锚点。→ Phase 7 已新增 delta。
- [feed-refresh-visibility] 内存列表超前时禁止旧快照整表替换；启动自动刷新与手动刷新共用 Job。→ Phase 7 已新增 delta。
- [unified-interactive-chrome] 按压行程改 `LocalWindowInfo`：主规格无同名 capability，本 change 不新建该 delta（skipped）。

