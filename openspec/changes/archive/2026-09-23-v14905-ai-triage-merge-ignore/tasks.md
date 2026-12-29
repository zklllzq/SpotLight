# Tasks — v14905-ai-triage-merge-ignore

> 默认 `type: behavior`（RED→GREEN→BUILD）；`verify-build` 走 Verify→BUILD。触 mem-002/003/004/007/076/090/231/083/042/255 的步骤须在完成标准里自检。禁止关玻璃/关回弹、禁止改 chip 边距、禁止页面直读总容器、禁止涨 HomeScreen/UnifiedPanel、禁止往 Router 加能力入口。
>
> 版本号与 README/UPGRADE **最后**做。本 change 跳过视觉 mockup 审阅（用户已选不要出图）。

## 1. 正文 PNG 不再露底矩形 · type: behavior

- [x] 1.1 **RED** 透明 PNG 仍按 HTML/16:9 盒子露出底部空矩形。**GREEN**：布局盒跟解码内容尺寸；同一 link 再进仍正确；升级路径不清图片缓存；Cached 仍直出无 crossfade；GIF 仍走动图路径。单测：`ArticleBodyPngLayoutTest`（或同等）断言透明 PNG 高度不保留 16:9 空底。**BUILD** 该类通过。mem-002

## 2. Overlay 背后糊从 0 收到 0 · type: behavior

- [x] 2.1 **RED** `overlayBackdropBlurIntensityFromProgress` 任意 >0 至少 1/8，隐藏立刻写 0。**GREEN**：打开从 0 升到满；收起降到 0；隐藏前强度必须先到 0；有 Backdrop 仍方案 C。单测改/补 `UnifiedOverlayBackdrop*Test`：progress 0→ε 不得跳到 1/8 作为打开起点；从满降到 0 的采样点不含中途跳 0。**BUILD** 通过。禁降视觉四件套仍绿。mem-003/015/066

## 3. 组标签双按钮 · type: behavior

- [x] 3.1 **RED** `UnifiedSectionLabelItem` 只有一个 trailing。**GREEN**：第二枚 trailing；普通组合并在关注左、骤增忽略在已读左；标题可换行；冻结 dp 不变。守卫 `HomeAiHeapUiGuardTest` / `SettingsCardRowConventionTest` 不因私有 SpaceBetween 红。**BUILD** 通过。mem-004。`HomeScreen.kt` ≤1071

## 4. 合并与忽略规则 · type: behavior

- [x] 4.1 **RED** 无用户合并/忽略店。**GREEN**：规则写入 inbox triage 店；禁止未分类/异常/自己；允许链与多源；组装层解析规则；增量仍只 merge pending。单测：`InboxTriageHeapMergeIgnoreTest`。**BUILD** 通过。mem-255/231
- [x] 4.2 **RED** 议题目录无底部分组。**GREEN**：`HeapIndexPanelContent` 最底合并规则、其下已忽略骤增话题；统一卡片行 + 取消按钮；取消合并/忽略行为符合 spec。**BUILD** 通过。`UnifiedPanel.kt` ≤1016
- [x] 4.3 **RED** 列表合并后卡片瞬移。**GREEN**：源组消失与卡片进目标组走现有 `animateItem`。单测或守卫断言调用方未另写一套位移。**BUILD** 通过

## 5. 冷启动第一屏完整组 · type: behavior

- [x] 5.1 **RED** peek 切片可让 `heapRecords` 空、只拼异常组。**GREEN**：首屏快照含完整普通组与异常证据；第一帧 AI 列表有普通组；列表模式恢复杀掉前。单测：`ColdStartFirstScreenStoreTest` / `HomeInboxHeaps*` 增加「空 heapRecords 不得只出异常组」。**BUILD** 通过。mem-090/007
- [x] 5.2 **RED** 稳定窗仍约 8 秒或会推迟刷新。**GREEN**：窗 1 秒且只挡整表替换；刷新/分流/预向量化不额外延后。单测：`ColdStartWorkPolicyTest`。**BUILD** 通过

## 6. Debug 分组调试 · type: behavior

- [x] 6.1 **RED** 文案仍是异常 TIPS / 分流卡。**GREEN**：AI 分流分组调试；注入现网 SURGE/普通组 chrome；注入不落盘。设置五钮仍 FlowRow 8.dp。**BUILD** 对应设置守卫通过

## 7. CLI · type: behavior

- [x] 7.1 **RED** 无合并/忽略命令，仍是 `debug.anomaly` 主名。**GREEN**：`CliProductSurface` 生成合并/忽略/取消/heap debug；竖屏+横屏链；`CliAdapterSourceGuardTest` 绿。**BUILD** 通过。mem-249

## 8. 导入导出与迁移 · type: behavior

- [x] 8.1 **RED** 配置 ZIP 无合并/忽略键。**GREEN**：导出含规则；旧包缺键当空规则；导入走同一转换引擎。单测：`ConfigExportImport*` 或分流店导出测。**BUILD** 通过
- [x] 8.2 **RED** 无 14905 迁移声明。**GREEN**：`LightSpotV14905Migration.declaration()` 登记 `inbox_triage_merge_ignore_v14905`；覆盖安装保留快照；缺键空规则。**BUILD** 迁移测通过

## 9. 全仓死代码 · type: verify-build

- [x] 9.1 **Verify** 用现有源码守卫 + 全仓未引用扫描列出零调用/错误实现（含旧 tip 调试）。**改**：删除确认未引用的枝；CLI/测试/反射/Graph 装配引用必须留下。**BUILD**：相关 Guard 全绿；本版未清完不得宣称过关（scan-blocks-ship）

## 10. 禁降视觉与分层回归 · type: verify-build

- [x] 10.1 跑通 `AnrNoDegradeVisualMotionRegressionTest`、`LiquidGlassBlurBackendAnrRegressionTest`、`InteractiveChromePressBlurNoTintOnlyRegressionTest`、`UnifiedTagPressTransformRegressionTest`、`UnifiedDialogWidthRegressionTest`、`SettingsCardRowConventionTest`、`HomeScreenSubscriptionGuardTest`、`SettingsScreenNoAppContainerGuardTest`、`DataLayerNoAppContainerGuardTest`、`LlmTaskRouterFacadeGuardTest`、`NavigationSingleOwnerGuardTest`、`CliAdapterSourceGuardTest`。失败不得靠关玻璃/改边距做绿

## 11. 版本号更新 · type: verify-build

- [x] 11.1 **Verify** 现状 `versionName=1.4.9.04` / `versionCode=14904`。行为与死代码任务绿后写入 `1.4.9.05` / `14905`。**BUILD**：`app/build.gradle.kts` 与 `ToolchainPinGuardTest` 钉 14905

## 12. README 与 UPGRADE 刷新 · type: verify-build

- [x] 12.1 UPGRADE 新开 1.4.9.05 块：PNG、糊从 0 到 0、Debug 分组调试、冷启动完整组、350ms/1秒、合并、忽略、CLI、死代码、有存储变化与覆盖安装。禁止一句「修复与优化」（mem-083）
- [x] 12.2 README 同步 1.4.9.05。自检无重复、与实现一致
- [x] 12.3 本 task 完成：两文件均出现 1.4.9.05 且主题写全

## 13. 验收底稿 · type: verify-build

- [x] 13.1 写 `manual-qa.md`：透明 PNG 新旧数据与再进同一篇、面板/弹窗打开糊从 0、收起糊收到 0 不闪、Debug 注入现网组且杀进程消失、AI 模式杀进程后第一屏有普通组、合并/链条/多源/取消、忽略/取消、导入导出、350ms 观感与关联任务仍跑、玻璃与按压回弹仍在。表含场景/步骤/期望/证据/状态
