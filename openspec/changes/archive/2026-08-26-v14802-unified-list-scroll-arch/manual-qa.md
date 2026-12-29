# Manual QA — v14802-unified-list-scroll-arch

包名：`com.xmankevin.lightspot.debug` · 版本期望：`1.4.8.02`

成功标准：列表会话对齐 + 设置补齐 + WIP 收编 + **大屏密度中点冻结**；**不**要求「完全不顿」（顶栏玻璃 2B 全精度保留）。

> STOP_5 `qa-pass-tested-paths`（mem-187）：已测勾通过；**未测不得勾 PASS**。

| 场景 | 步骤 | 期望 | 证据 | 状态 |
|------|------|------|------|------|
| 资讯主列表 | 竖屏资讯 Tab 连续滑 ~10s | 可滑；顶栏玻璃仍跟手；无明显整表闪动 | Diag `surface=news` + 用户滑测 | 通过 |
| 播客主列表 | 竖屏播客 Tab 连续滑 ~10s | 同上；播放卡行为不回归 | Diag `surface=podcast` + 用户滑测 | 通过 |
| 设置主列表 | 竖屏设置 Tab 连续滑 ~10s | 有 FastScrolling 体感；方案 C 下卡玻璃仍在 | Diag `surface=settings_main` | 通过 |
| 非 Lazy：端侧模型 | 打开 LLM 设置子页上下滑 | 滚动跟手；松手后无卡住的「滚动中」副作用 | Diag `settings_sub_column`（未按页名区分） | 通过（列桥） |
| 非 Lazy：AI 能力 | AI 能力设置子页上下滑 | 同上 | 同上 | 通过（列桥） |
| 非 Lazy：云侧 LLM | 云侧 LLM 设置子页上下滑 | 同上 | 同上 | 通过（列桥） |
| 非 Lazy：DeepSeek | DeepSeek 设置子页上下滑 | 同上 | 同上 | 通过（列桥） |
| Lazy 子页 | 更多设置 / RSS 设置滑 | 与统一入口一致、无回归 | Diag `settings_sub_lazy` | 通过 |
| 底栏 | 竖屏三 Tab 滑列表 | 底栏仍按现有显隐；未误改 haze | 用户三 Tab 滑测观感 | 通过 |
| 冷启 | 杀进程冷启后滑资讯 | 冷启稳定窗行为不坏；后台刷新不被滚动接线取消 | 15:33/15:39 冷启后滑测 + Diag | 通过 |
| 密度/玻璃 | 大屏对照 | sw>600 约 0.938 体感可接受；顶栏未 hold/未 tint-only | 用户选定 A/B 中点并确认 | 通过 |
| 横屏抽测 | 横屏滑一页列表 | 无明显崩/错栏（mem-080 低风险） | — | **未测（缺口）** |


## 安装证据（2026-08-26）

- 包名：`com.xmankevin.lightspot.debug`
- `versionCode=14802` / `versionName=1.4.8.02-debug`
- `lastUpdateTime=2026-08-26 15:13:02`
- `pm path`：已安装
- 人工滑测表：STOP_5 `qa-pass-tested-paths` 已勾；**横屏 = 未测缺口**（见上表）


## Log 掉帧核查（2026-08-26 15:17）

- 全量落盘：`~/Desktop/adb-logs/v14802-list-scroll-20260826-151709.log`（`-d -v threadtime -b all`）
- 安装后窗（≥15:13）：`Skipped N frames` = **0**；`Davey!` = **0**
- 整份 buffer 同样 0
- 有应用活动：15:13:23 冷启 MainActivity；15:16:38 `PodcastScrollPerf` listScroll/recompose 有采样
- 无 lightspot ANR / Fatal


## Log 核查（2026-08-26 15:34）— 缓冲截断

- 全量：`~/Desktop/adb-logs/v14802-unified-diag-20260826-153446.log`
- `UnifiedListScrollDiag` 命中：**0**（含 main 段）
- 原因：ColorOS `beginning of main` 仅从 **15:34:23** 起；15:33:22 冷启后的应用 DEBUG 被冲掉
- 残留佐证（pid 3292）：`ArticleDebug listScroll`、`UniImgFix … isFastScrolling=true`、大量 `LivePhotoDetector` hex（冲刷主因）
- `Skipped`/`Davey`（15:25 后）：0
- 已将 UnifiedListScrollDiag 的 listScroll/columnScroll 升为 Log.i，需清缓冲后复测


## Log 核查（2026-08-26 15:41）— 实时采通过

- 文件：`~/Desktop/adb-logs/v14802-unified-diag-live-20260826-153712.log`（8.1MB）
- `UnifiedListScrollDiag`：**502**（attach 8 / session 82 / listScroll 172 / columnScroll 21 / fastScrolling 129 / jankFrame 90）
- surface 全覆盖：news / podcast / settings_main / settings_sub_lazy / settings_sub_column
- jankFrame：news n=66 max=191；podcast n=11 max=41；settings_sub_lazy n=13 max=49；settings_main/column 无 jank 采样
- Choreographer Skipped：**1** 次（37 frames @15:39:50 回资讯 attach，非滑动中）
- Davey：0
