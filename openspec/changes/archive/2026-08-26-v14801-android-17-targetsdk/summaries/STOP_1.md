# STOP_1 — 探索（全文）

- change: `v14801-android-17-targetsdk`
- phase: 1
- 时间: 2026-08-26

## 阶段状态

INIT 过关（用户明示从 Phase 1 实施）→ Phase 1 Explore 完成，待 Ask 轮过关进 Critic。

## explore-notes 摘要

**核心问题**：LightSpot 升 **1.4.8.01 / targetSdk 37**，满足 Android 17 行为变更，并接入 JobDebugInfo（文章自动缓存）、AlarmManager 看门狗（预向量化）、xHE-AAC 播客编码（128 kbps 不降码率）、古典 v3 签名（不做 v3.2 PQC）。

**graphify**：`graphify-out/graph.json` 已存在；query 收敛到 `PreVecScheduler`、`ArticleContentAutoCache`、`PodcastPlaybackService`、`AudioEncoder`、`AppContainer`。

**investigator**：skipped（计划 + graphify 已收敛，≤8 主模块）。

**历史记忆**：mem-004 / mem-076 / mem-043 / mem-098 已核对适用；大屏/ANR 铁律约束实现。

**风险 Top3**：MemoryLimiter 杀进程、WebView/ECH 外链、keystore 误换导致覆盖安装失败（SHA-256 验收）。

**建议 surface**：见 `explore-notes.md` 表；方向 A = 单 change 全量交付（与用户意图一致）。

## 产出路径

| 文件 | 路径 |
|------|------|
| state | `openspec/changes/v14801-android-17-targetsdk/.req-deliver-state.json` |
| explore-notes | `openspec/changes/v14801-android-17-targetsdk/explore-notes.md` |
| 计划（会话） | `.cursor/plans/v14801_android_17_430c0eb5.plan.md` |
| INIT | `openspec/changes/.init-summary.md` |

## 待决策项（Ask 轮）

1. `stop1-d-1` — 开发分支名：`feature/v14801-android-17-targetsdk` / 其他
2. `stop1-d-2` — 版本钉点：`V14801` 新增 + 保留 `V14720` / 替换 `V14720`
3. `stop1-d-3` — Desktop recreateOnConfigChanges：真机后再定 / 首版 preemptive 加
4. `stop1-gate`（最后）— 过关：探索完成，选下一步
