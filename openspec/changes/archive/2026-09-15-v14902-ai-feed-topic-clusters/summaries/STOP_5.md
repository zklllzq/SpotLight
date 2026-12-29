# STOP_5 全文 — v14902-ai-feed-topic-clusters

**写入时间**：2026-09-15  
**phase**：5  
**HARD_STOP**：STOP_5  
**G1**：本文件为总结轮 A 落盘全文；聊天仅 lite。**未问** `stop5-gate`（硬门禁未齐）。

## VERDICT

实现任务 38/38 已勾。用户在 Release 上确认最近两处卡死（云端租约、预向量化误让路）已修好，并书面「先这样吧」停掉后续两项优化。手测清单 **1/46** 勾选，后加的「查看更多」L2 等未进清单。调试/发布 Kotlin 编译各 **0 error / 1 warning**（统一面板抑制内部动画，修掉有额外风险）。**三条件未齐，禁止过关题。**

## 阶段状态

- change：`v14902-ai-feed-topic-clusters`
- 分支：`req/v14902-ai-feed-topic-clusters`（非 main/master/develop）
- 版本：`1.4.9.02` / `14902`（INIT 已授权，本轮未再 bump）
- state：`openspec/changes/v14902-ai-feed-topic-clusters/.req-deliver-state.json`
- `visual_preview.enabled: false`

## 进度

`tasks.md` 组 1–9 全部 `[x]`（38 项）。本关增量（仍 Phase 5，未进 Phase 7）：

- 议题集合 + 去掉分流卡 + 横屏摘要钻玻璃 + 命令同批
- 异常去忽略、按组已读/到期
- 组内「查看更多」专题 L2、三档标签、增量优先关注
- 稍后读/速览经 `HomeViewModel`；删除空壳 `home.anomaly.open` / `expand`
- 云端 skip-merge 放租约；预向量化让路只认 JNI；stall 日志拆字段
- 本轮清 4 条 KTLC-288 函数返回类型告警；README / UPGRADE 对齐去忽略、L2、三档标签

## 完成任务

组 1 分流解析/快照/争用；组 2 模式与可见堆；组 3 集合 UI；组 4 异常块；组 5 横屏钻玻璃 + 禁降视觉四件套；组 6 命令目录；组 7 版本与文档；组 8 守卫与 manual-qa 底稿；组 9 审查扩范围（协调器、目录、关注、异常动作、under-rail、命令）。

## 测试

- Phase 4 全量 `testReleaseUnitTest`：3653 通过 / 0 失败（当时记录）。**本关未整包重跑全量。**
- 本关相关：`AiInsightCloudLeasePreemptGuardTest`、`PreVecAiSummaryYieldTest`、`PreVectorizationStallDiagnosticsTest`、`HomeForegroundPipelineTest`、`HomeScreenSubscriptionGuardTest`、`CliAdapterSourceGuardTest` 已绿（最近一次 `BUILD SUCCESSFUL`）。
- 禁降视觉四件套未为卡顿拆 Backdrop / tint-only / Tag 形变。

## 双构建门禁

串行（mem-151），`--warning-mode all` + `compile*Kotlin --rerun-tasks`：

| 构建 | 命令 | 错误 | 警告 |
|---|---|---|---|
| 调试 | `./gradlew :app:compileDebugKotlin --rerun-tasks --warning-mode all` 后 `assembleDebug` | 0 | 1 |
| 发布 | `./gradlew :app:compileReleaseKotlin --rerun-tasks --warning-mode all` 后 `assembleRelease` | 0 | 1 |

产物：`app/build/outputs/apk/debug/app-debug.apk`、`app/build/outputs/apk/release/app-release.apk`。  
包名：Debug `com.xmankevin.lightspot.debug`；Release `com.xmankevin.lightspot`。

本轮另清 4 条 KTLC-288（`FavoriteSummaryRunner` / `TranslationRunner` 补显式 `Unit`）。Gradle `Task.project` 弃用提示未计入 Kotlin 警告（与 v14901 口径一致）。

### 缓清风险项（1 条 · 尚未在本 change 决策）

`UnifiedPanel.kt:236` `@Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")` 覆盖 M3 `showMotionSpec`。编译器对抑制出 UNSPECIFIED 元警告。去掉抑制会立刻编不过（m3 仍 internal）；改反射更脆。v14901 曾 accept-risk，**本 change 须再问** `stop5-d-build-risk-panel-suppress`。未接受前不得出现 `stop5-gate`。

## 文档刷新

- `README.md`：版本 1.4.9.02；去掉「忽略」；补查看更多 L2、三档标签。
- `UPGRADE.md` `{#upgrade-14902}`：同上；命令去掉 `ignore` / 空壳 `open`/`expand`。

## 版本

`versionName 1.4.9.02` / `versionCode 14902`。14901→14902 有存储变更：列表模式、堆快照、异常已读签名。

## manual-qa

`manual-qa.md`：**Q16 ✅**（`lsctl serial --id home-ai-heaps`），其余 Q1–Q15、Q17–Q46 **⬜**（1/46）。  
后加场景（查看更多 L2、三档标签、目录已关注分组、云端租约、预向量化）**未写入该表**。

用户真机：Release 点测贯穿 Phase 5；2026-09-15 确认云端卡死与预向量化卡死已修好；「先这样吧」停掉协调器级放租约、单篇摘要能力门禁。

## 未关闭缺陷

无助手已知未修的崩溃/卡死工单。清单未系统勾选，不能宣布产品面全清。

## 门禁三项

| 项 | 状态 |
|---|---|
| 真机/等价验证完成 | **未齐**（清单 1/46；后加场景未进表；用户只书面确认最近两处卡死） |
| 无未关 BUG | **未齐**（同上，不能代选「全没问题」） |
| 无新增修改需求 | 用户「先这样吧」停掉本轮后续两项；**不能**把未勾清单当成已验收 |

因此 **禁止** `stop5-gate`。

## 真机环轮次

`implementation-retrospective.md` §Bug 修复链 **35 轮**（1–25 集合/冷启动/动画/分组；26–35 范围回退、Release log、停止、未分类门槛、异常组、L2、租约、预向量化、stall 日志）。来回 ≥2 的条目已写现象/根因/勿再犯。**回顾已定稿**（本关质量门）。

## memory-candidates

本关追加：skip-merge 必须放云端租约；预向量化让路只认 JNI；禁止空壳 `home.anomaly.open`/`expand`。已在 `.cursor/rules` 的铁律未重复写。

## G-MEM（本条）

域包 delivery / llm / feed + RAG `--phase 5`。遵守：mem-180 不提前做 Phase 7 digest；mem-188 本条先读记忆；mem-181 无同 scene 覆盖；mem-042 未回滚；mem-010 未截 prompt；mem-034 让路仍走争用政策；mem-076 未降视觉；mem-011/090 未把筛选写入异步缓存、未早标 lastLoaded。

## 待决策（Ask 轮 B · 下一用户回复后才弹）

1. **统一面板那条编译告警**：修掉要动系统内部动画，可能编不过或更脆。还是先清掉 / 接受风险先带着 / 这次不碰。id=`stop5-d-build-risk-panel-suppress`
2. **手测清单大部分没勾**，后来加的「查看更多」等也没写进表。继续按清单补测 / 你认为主路径已经看过、表不用全勾 / 先停。id=`stop5-d-manual-qa`

过关题 **本关不得出现**。
