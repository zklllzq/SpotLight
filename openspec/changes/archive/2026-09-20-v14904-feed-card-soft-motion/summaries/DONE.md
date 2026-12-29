# DONE — v14904-feed-card-soft-motion（1.4.9.04 资讯卡列表柔和档）

## 交付

- 版本：versionName `1.4.9.04` / versionCode `14904`；分支 `req/v14904-feed-card-soft-motion`。
- 真机：PMA120、OPD2515。Debug `com.xmankevin.lightspot.debug`、Release `com.xmankevin.lightspot`。用户声明真机都看过、没问题。`manual-qa.md` 未逐格改「通过」，以口头为准。
- 范围：资讯卡柔和进出（450ms 入 / 300ms 出缩到 0.94 / MediumBouncy 留下）、新卡最多 8 张错开、搜索打断、冷启动第一次无入场、首页与搜索同一列、全量结果与查看更多同一档；关注主题 / 稍后阅读 / 推理 / 播客 / RSS 共用 `CardListSoft*`。14904 日期筛选落盘、冷启动日期回到全部。文章验证 tip 全文已在收口。组成员标题只认快照 DCS。Ars 人机验证两条门控。禁止关玻璃/关回弹/改 chip 边距。
- 用户 STOP_5：真机看过没问题。正式包无 lsctl。

## spec-reconcile

- 对齐写回 6 份 delta：`home-feed-list-motion`、`ai-search-semantic`、`home-ai-feed-topic-clusters`、`version-aware-data-migration`、`article-content-rendering`、`display-copy-system`。
- drift_items_applied=7，skipped=0。
- 归档：`openspec archive` sync-now，主 spec added 14 / modified 0；归档目录 `openspec/changes/archive/2026-09-20-v14904-feed-card-soft-motion/`。
- 校验：归档前 `--strict` 通过；归档后本 change valid；历史债 8 个不挡本单。

## 记忆与知识

- `session-memory-digest.md` 四节全。
- project-memory 合并 +7 / ~2 / -0（mem-266~270、mem-272~273；mem-213 并入组成员 DCS；mem-192 并入 Debug 落盘 log）。index 240 条 / 11 域包。
- OKF：memory 240、capabilities 61、change artifacts 4；RAG 392 chunks，stale=false。

## graphify

- Auto 档位 subagent：39064 节点 / 63853 边 / 3265 社区；`./scripts/graphify-export-html.sh` 写出聚合版 `graph.html`（3178 社区节点）；日期备份已删。

## Git 提交

| 笔 | 范围 | commit |
|---|---|---|
| A | 实现代码 + 测试 + 回退铁律 | `48ed9723` feat: ship 1.4.9.04 card-list soft motion |
| B | README / UPGRADE | `3971d310` docs: refresh README and UPGRADE for 1.4.9.04 |
| C | openspec specs/archive/memory/OKF | `4e60658a` chore(openspec): archive v14904 soft motion |
| D | 代码图主产物 | `5bd09985` chore: refresh code graph for 1.4.9.04 |

构建：debug/release Kotlin 0 错 / 0 警。

DONE 门禁：本 change 相关工作区在 D 类提交后应干净（忽略 RAG 索引、`.memory-candidates-draft.md` 探索草稿、无关 SOURCES 时间戳）；RAG stale=false。
