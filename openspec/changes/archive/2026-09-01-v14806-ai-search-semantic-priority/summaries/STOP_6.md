# STOP_6 全文 — v14806-ai-search-semantic-priority

## 阶段

phase=6 · last_hard_stop=STOP_6 · visual_preview.enabled=false（不出图、无 verify 链）

## 测试

```
./gradlew :app:testReleaseUnitTest \
  --tests 'com.xmankevin.lightspot.data.llm.aisearch.*' \
  --tests 'com.xmankevin.lightspot.ui.screens.HomeSectionsDateMapTest' \
  --tests 'com.xmankevin.lightspot.data.llm.ForegroundTaskExecutorLeaseTest' \
  --tests 'com.xmankevin.lightspot.ui.unified.SettingsCardRowConventionTest' \
  --tests 'com.xmankevin.lightspot.ui.unified.AnrNoDegradeVisualMotionRegressionTest' \
  --tests 'com.xmankevin.lightspot.ui.unified.LiquidGlassBlurBackendAnrRegressionTest' \
  --tests 'com.xmankevin.lightspot.ui.unified.InteractiveChromePressBlurNoTintOnlyRegressionTest' \
  --tests 'com.xmankevin.lightspot.ui.unified.UnifiedTagPressTransformRegressionTest'
```

结果：BUILD SUCCESSFUL（36 tasks，既有绿缓存复跑）。未跑 androidTest。

## 真机安装（mem-043）

- 设备：PMA120 / `3B164D00Z7M00000`（曾 unauthorized，adb 重启后已授权）
- `./gradlew :app:installDebug` → BUILD SUCCESSFUL
- `adb install -r app/build/outputs/apk/debug/app-debug.apk` → `Performing Streamed Install` / `Success`
- 包名：`com.xmankevin.lightspot.debug`（禁止用 release 包名验收）
- `versionCode=14806`
- `versionName=1.4.8.06-debug`
- `lastUpdateTime=2026-08-31 15:50:53`（预向量化息屏/退后台修复后重装）

## 手测清单（范围=proposal / STOP_1，mem-184）

1. 首页点 AI 搜索：立刻开始，不要干等当前摘要队排完。
2. 正在生成摘要时再搜：生成不被打断；任务列表可同时有 1 张生成 + 1 张 AI 搜索，不崩。
3. 端侧仅向量：组标题「端侧语义搜索结果」。
4. 端侧向量+扩词且本次扩词成功：组标题「端侧增强语义搜索结果」。
5. 云端：组标题「云侧搜索结果」；不进端侧 SUMMARY 队。
6. 没有可用落盘向量：组标题「关键词匹配搜索结果」。
7. 设置 → AI 能力：端侧一个选项两个值 Embedding / Embedding + Main；未部署选端侧被挡住并短 toast；卸掉端侧模型后改为始终云侧。
8. 搜的时候后台预计算不得和前台生成或本次搜索向量同时 encode。
9. 玻璃/按压/标签形变未被这次改坏（本 change 未改这些）。

## 门禁三项

| 项 | 状态 |
|----|------|
| 真机/等价交付验证 | 安装完成；**用户手测未确认** |
| 无 BUG | 助手侧未关闭缺陷为空 |
| 无新增修改需求 | 无 |

## Retrospective

已定稿：`implementation-retrospective.md`。`memory-candidates.md` / `spec-drift-notes.md` 无验收新增。

## Phase 6 缺陷（已修，待你再验）

预向量化息屏/退后台不实际 encode。修：系统广播导出、暂停窗实查屏幕、NotStarted 即保活、让路只认仍在跑的前台任务。

## 未关闭缺陷

无（待你再验上述修复）。
