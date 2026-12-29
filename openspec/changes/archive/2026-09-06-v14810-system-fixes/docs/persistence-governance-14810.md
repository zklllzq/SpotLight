# 持久层治理 — 1.4.8.10（v14810-system-fixes）

> 「架构优化 2」交付物：存储总表、查询/写入/快照、清理联动与缺口处置。

## 1. 存储总表

> Room 已从运行时主路径迁出（`lightspot.db` 仅迁移残留）。主存储 = Preferences DataStore×41 + JSON 分片 + 2×SQLite 向量库 + 文件目录。

| 存储 | 内容 | 读取热点 | 清理点 |
|---|---|---|---|
| `feed_cache` DataStore + `feed_cache_items_v2.json` | 资讯列表 | 冷启动 Factory、Home init | CacheCleaner prune、清理页 |
| `article_block_cache_v2/` | 正文块（LRU 1600） | openArticle | feed prune 联动、CacheCleaner |
| `article_translations_v2/` | 译文 | openArticle earlyIO | 清理页、CacheCleaner |
| `article_detail_snapshots/` | 详情快照（≤1200） | openArticle / warmRead | prune 联动 |
| `feed_display_copy/`、`article_display_copy/`、`article_media_sidecar_v1/` | DCS/媒体 sidecar | 列表/文章渲染 | feed prune 联动 |
| `vector_store.db` | 主向量（语义搜索/预向量化） | 首帧后 hydrate、KNN | 清理页、prune 联动 |
| `not_interested_vectors/vector_store.db` | 不感兴趣向量 | AI 分流负样本 | **独立**：仅清理页「不感兴趣数据」卡片（9.3 新增）；feed prune 不动它（删资讯不得影响画像） |
| 41 个 `*DataStore` | 设置/收藏/稍后读/推理历史/播客等 | 各 VM Flow | 清理页各分支、导入导出 |
| `app_ai_data/datastore/` | AI 结果（画像/简报等） | AI 能力页 | **仅「清除数据」**（有意归类：AI 生成物属个人数据，见 §3） |
| `mnn_data/`、`cache/mmap`、`cache/prefixcache` | 模型本体 / 推理加速缓存 | 推理 load | 清理页、版本迁移；系统清缓存可删后者（会重建） |
| Coil `cacheDir` | 图片/视频帧（仓库字节的镜像） | 列表/文章 | CoilCacheCleaner、CacheCleaner；系统清缓存可删（从仓库灌回） |
| `shared_prefs`、`migration_ledger/` | 版本水位/迁移账本 | 冷启动 | 覆盖安装维护 |

## 2. 查询/写入/快照

- **Feed 快照**：`feed_cache_items_v2.json` + revision；warmup/冷启动 bootstrap；内存列表领先磁盘快照时禁止整表替换（mem-227）。
- **详情快照**：block 写后 `scheduleRebuild` 异步；UI 保护窗 defer；9.5 治理积压。
- **配置快照**：导入导出流式 JSON；导入后封面缓存态登记（5.2）。
- **正文命中**：统一 `ArticleBlockCachePolicy`（5.3）：当前版本命中 / 旧版本迁移升级重存 / 空才 miss。

## 3. 清理联动与语义边界（本轮明确）

1. **不感兴趣向量库独立**（用户确认）：feed prune 不碰；清理数据页新增独立「不感兴趣数据」卡片（9.3）。
2. **Coil 清理与列表 prune 同口径**（mem-154）：清理先算 doomed links → Coil evict → sidecar/向量同步删；不得「列表在、图被删」。
3. **AI 结果目录**：仅「清除数据」清——有意为之（AI 生成物=个人数据，「清除缓存」语义是可再生的临时文件）。不是 bug，勿改归类。
4. **系统「清除缓存」**：只能删 `cacheDir`（Coil 镜像、MNN mmap/prefixcache、临时文件）；`filesDir`（资讯本体、设置、向量库、模型）系统碰不到。用户在系统里清缓存后占用没少多少是**系统机制**，不是「清理没生效」的 bug。
5. **导入后缓存态**：导入保留的封面 URL 登记 repositoryCached（5.2），不再首屏联网。

## 4. 缺口处置

| 缺口 | 处置 |
|---|---|
| NI 向量库无独立清理入口 | **修复（9.3）**：清理数据页新卡片 |
| 导入后封面缓存态丢失 | **修复（5.2）** |
| 正文旧版本缓存直接判 miss | **修复（5.3）**：迁移升级 |
| 快照重建队列积压 | **修复（9.5）** |
| 覆盖安装 aggressive prune | 既有（OverlayInstallMaintenance），不动 |
