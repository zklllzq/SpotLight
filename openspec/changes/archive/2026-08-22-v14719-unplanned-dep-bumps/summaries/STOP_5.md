# STOP_5 全文 · v14719-unplanned-dep-bumps

聊天仅 lite。RED/GREEN/BUILD 证据只在 `phase5-evidence.md`。

## 阶段状态

phase=5 / change=`v14719-unplanned-dep-bumps` / HARD_STOP=`STOP_5` / `dev-gate=start-apply`

## 产出文件

| 路径 | 说明 |
|------|------|
| `openspec/changes/v14719-unplanned-dep-bumps/tasks.md` | 0–10 节均已勾完 |
| `openspec/changes/v14719-unplanned-dep-bumps/phase5-evidence.md` | 各批 RED/GREEN/BUILD 三行 |
| `openspec/changes/v14719-unplanned-dep-bumps/manual-qa.md` | 折叠行「未测」；其余待 Phase 6 |
| `gradle/libs.versions.toml` | A–G 钉点 |
| `app/build.gradle.kts` | versionName `1.4.7.19` / versionCode `14719`；OkHttp force |
| `README.md` / `UPGRADE.md` | 1.4.7.19 块 |
| `app/src/test/.../V14719UnplannedDepPinGuardTest.kt` | 分批 + classpath 守卫 |
| `app/src/test/.../Media3HdrPlayerViewInflateTest.kt` | HDR XML inflate |
| git `3cfa37ff` | 批次 A–D（不含 Retrofit/OkHttp） |
| git `7e26326b` | 批次 E Retrofit 3 + OkHttp 5.4.0 |

## 查阅包 lite（展开）

**进度：** Phase 5 Apply 任务清单全部勾完。

**完成任务：** 守卫骨架；A DataStore/lifecycle/core-ktx/coroutines；B jsoup+IthomeTable；C window（未改旋转树）；D media3 1.10.1 + HDR inflate + Release；E Retrofit 3 / OkHttp 5.4.0 classpath + Release（独立 commit）；F 测试栈 + compileDebugAndroidTestKotlin；G macro 1.4.1 + profileinstaller 1.4.1（插件保持 1.5.0-alpha07）；版本 1.4.7.19/14719；README/UPGRADE。

**测试：** 每批 `assembleDebug` 绿；D/E/G/版本 `assembleRelease` 绿；V14719/V14718 守卫绿；玻璃五件套 + DialogWidth 每批结束绿；debug APK `versionCode=14719` / `versionName=1.4.7.19-debug`。未跑 connectedAndroidTest。未跑全量 `:app:testReleaseUnitTest`。

**manual-qa 完成度：** 折叠/分屏 = **未测**（无折叠屏，未勾 PASS）。资讯正文/播客/网络/玻璃方案 B/C/版本展示仍 **待测**（Phase 6）。

**红灯：** 无（无未完成 task；无接受失败项）。

**提交隔离：** D 与 E 已分 commit。F/G/版本号/文档尚未单独 commit。

## 待决策项

| ID | 问题 | 当前假设 | 建议选项 |
|----|------|----------|----------|
| `stop5-d-open` | 未完成 task / 红灯是否接受 | 无未完成、无红灯 | `confirm`（下轮 Ask） |
| `stop5-gate` | **过关：**实现是否完成，选下一步 | unanswered | `next-deliver-qa` / `more-tasks` / `abort` |

过关题下轮：选 deliver QA 后进入 pre-qa Ask。
