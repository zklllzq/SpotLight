# STOP_5 — 实现

## 阶段状态

- change：`v14807-data-upgrade-podcast-experience`
- phase：5
- last_hard_stop：STOP_5（本关 Ask 未过）
- status：in_progress
- branch：`main`
- baseline commit：`6f1c7390`
- completed_at：`2026-09-02T10:35:43+08:00`
- git_committed：false（工作区大量未提交实现，本关未 commit）

## 结论

产品代码主路径已落地：版本感知迁移引擎、冷启动门闩与升级壳、播客单一事实源、分类片头与动态 BGM、设置与配置导入、README/UPGRADE、授权版本 `1.4.8.07` / `14807`。

OpenSpec apply 进度 **56 / 65**。未勾 **9** 项全部是真机证据或发版门禁，不是缺类/缺引擎。用户本轮说「暂时没发现问题、走下阶段」——按 mem-187 **不得**把 `manual-qa.md` 未测行勾成通过。

## 进度

| 组 | 完成 | 未勾 |
|---|---|---|
| 1 视觉/基线/lint | 1.1、1.3、1.4 | 1.2 相邻升级第一帧百分比未采 |
| 2 迁移核心 | 2.1–2.7 全勾 | — |
| 3 存储清单与遗留桥 | 3.1–3.8 全勾 | — |
| 4 冷启动壳 | 4.1–4.3、4.5–4.7 | 4.4 逐帧录像；4.8 真机读屏/字体/旋转 |
| 5 播客进度 | 5.1–5.7 全勾 | — |
| 6 片头来源 | 6.1–6.4 全勾 | — |
| 7 动态 BGM | 7.1–7.5 全勾 | — |
| 8 BGM 设置/导入 | 8.1–8.5 全勾 | — |
| 9 音频资产 | 9.1–9.3 | 9.4 扬声器/耳机试听 |
| 10 回归 | 10.1–10.5 | 10.6 真机严格性能 30 分钟 |
| 11 手工验收 | 11.1 已装 debug | 11.2–11.4 清单全 PENDING |
| 12 版本文档 | 12.1、12.2 | 12.3 发版门禁 |

代码已写、因缺真机证据故意不勾：4.4（系统 Splash 接到升级壳/首页首帧）、4.8（TalkBack 语义单测已绿）。

## 测试

落盘证据见 `apply-evidence.md`。本关已记录且通过的代表项：

- `:app:lintDebug`：0 error / 0 warning / 0 hint
- 迁移/冷启动/播客/配置/音频相关 release unit tests：exit 0
- ANR/液态玻璃四件套：28 tests，failures=0（mem-076/098）
- `SettingsCardRowConventionTest` 与 DCS/config 回归：32 tests，failures=0
- `ColdStartAccessibilityPolicyTest`：2 tests，failures=0
- 未跑 connectedAndroidTest / androidTest APK（mem-153）

本会话后补（未单独成 task，已装包）：

- OpenCL 预编译：禁止把 JNI warmup 残留写入推理历史；加载阶段文案「加载模型中」
- 资讯 TAB 离屏 skip-draw + 访问后 keepAlive；可见层仍完整玻璃与形变（mem-076）

## 真机与 manual-qa

设备：OPPO PMA120 `3B164D00Z7M00000`。

| 包 | versionName | 本会话末次 lastUpdateTime（用户反馈前） |
|---|---|---|
| `com.xmankevin.lightspot.debug` | `1.4.8.07-debug` | `2026-09-02 10:22:24` |
| `com.xmankevin.lightspot` | `1.4.8.07` | `2026-09-02 10:23:42` |

- Task 11.1：已装 debug 主应用，未装 androidTest。
- `manual-qa.md`：**全部行仍 PENDING**。用户口头「暂时没问题」不能改状态。
- 1.2：14806 改前基线部分已采（播放/暂停/切歌、卡顿、重组、CPU/PSS/underrun）；相邻升级第一帧百分比因当时机已迁完、未授权改 `last_version_code` 而未录像。
- 10.6：无 30 分钟 underrun/CPU/PSS 对照基线的完整门禁记录。
- 9.4：无扬声器/耳机试听记录。
- 问题分析 log：`~/Desktop/adb-logs/news-tab-stutter-20260902.log`（`-d -b all`，未用 UID/pid）。

## 文档与版本

- 授权 bump：`1.4.8.06`/`14806` → `1.4.8.07`/`14807`（`version_bump.authorized=true`）。
- `UPGRADE.md`：`{#upgrade-14807}` 五主题（升级进度、播客进度、片头与 BGM）+ 版本字段。
- `README.md`：随 12.2 已勾刷新。
- 视觉预览：已豁免（普通冷启动复用现有品牌）。

## 实现期事故（须带进验收）

1. **OpenCL 预编译写推理历史**：完成路径把 JNI warmup 残留当任务指标写入 `InferenceTaskHistoryDataStore`，解析失败曾写成空表盖掉旧记录。已改为预编译不采残留 MNN；解析失败禁止空表覆盖。已盖空的旧记录无法找回。
2. **资讯→播客→设置再回资讯卡一下**：资讯 TAB 离屏整棵卸树，切回等于重挂 Feed。已改为访问后 keepAlive，完全离屏 skip-draw，不关可见玻璃/形变。

## Memory 核对（Phase 5 必读节）

| 节 | 本关对照 |
|---|---|
| 边界与禁区 | mem-042 未 git restore / 未对照 HEAD；mem-076 资讯 TAB 用 skip-draw 而非拆 Backdrop/tint-only；mem-211/212 DCS 无变化不重写；升级壳无 Dialog/Panel/Backdrop |
| 实现陷阱 | mem-035/189 进度 tick 最小订阅；mem-107 未改播客 LazyListState 共用约定；mem-151 未并行第二 Kotlin compile；mem-207 相关：warmup 残留不得污染任务历史 |
| 测试与验证 | mem-043 debug 包名验证；mem-153 禁 androidTest；mem-187 未测行不勾 PASS；mem-192 问题 log `-b all` 落盘 |
| 用户强调 | mem-058 DisplayText；mem-083 UPGRADE 非薄摘要；mem-047 候选写入本 change，Phase 7 再入库；mem-180 整段会话 digest 留 Phase 7 |

未触：HDR 角标 portal、Haze、弹窗拉满、chip 边距铁律。

## 规格漂移 / 回顾

- `spec-drift-notes.md`：历史 version-pin 守卫改为锁文档/能力（Task 1.3）。
- `implementation-retrospective.md`：本关补 OpenCL 历史表、资讯 TAB skip-draw。
- `memory-candidates.md`：同上两条，待 Phase 7 晋升（mem-181：同 scene 矛盾须 Ask）。

## 待决策（Ask 轮再用表中 id）

| 建议 id | 人话问题 | 选项（人话） |
|---|---|---|
| `stop5-d-splash-first-frame` | 开机画面接到第一帧还没拍录像，怎么办？ | 先带到验收 / 必须先拍完再过关 / 先停下 |
| `stop5-d-talkback-device` | 读屏、大字体、旋转、切主题还没在手机上走，怎么办？ | 先带到验收 / 必须先做完再过关 / 先停下 |
| `stop5-d-upgrade-first-percent` | 相邻升级第一帧进度没采到，怎么办？ | 先带到验收 / 必须先采完再过关 / 先停下 |
| `stop5-d-formal-device-qa` | 片头试听、30 分钟性能、升级/播客/BGM 正式清单都还没勾，怎么办？ | 下一关按清单验 / 必须先在本关做完 / 先停下 |
| `stop5-gate` | 过关：代码写得差不多了，去验收吗？ | 可以，去验收（建议） / 还有活要做 / 先停，这次不做了 |

选「可以，去验收」后进入 pre-qa Ask，不直接改 phase=6。
