package com.xmankevin.lightspot.data.llm.prevec

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/**
 * 向量存储抽象（可对接 sqlite-vec / SQLite-Vector 等）。
 * 用于本地缓存向量化与 KNN 检索、语义搜索。
 */
interface VectorStore {

    /**
     * 插入或更新一条向量。
     * @param id 业务 ID（如 FeedItem.link）
     * @param vector 向量
     */
    suspend fun insert(id: String, vector: FloatArray)

    /**
     * KNN 检索：按与 queryVector 的相似度返回最相近的 k 个 id 及分数。
     * @param queryVector 查询向量
     * @param k 返回数量
     * @return 列表 (id, score)，按 score 降序；未实现时返回空列表
     */
    suspend fun search(queryVector: FloatArray, k: Int): List<Pair<String, Float>>

    /**
     * 当前存储的向量维度；用于配置导出时序列化。未初始化时为 0。
     */
    suspend fun getDimension(): Int

    /**
     * 批量获取指定 id 的向量；用于个人配置导出（仅导出收藏文章对应的预向量化数据）。
     * 未实现或不可用时返回空 Map。
     */
    suspend fun getVectorsByIds(ids: Set<String>): Map<String, FloatArray>

    /**
     * 批量查询：返回参数中已存在向量记录的 id 子集。
     * 未实现时返回空集合。
     */
    suspend fun containsIds(ids: Set<String>): Set<String>

    /**
     * 向量行的写入时间。没有记录或时间为 0 的 id 不出现在结果里。
     * 用来判断收藏一句话 / 译文是不是在这条向量之后才出现。
     */
    suspend fun updatedAtByIds(ids: Set<String>): Map<String, Long> = emptyMap()

    /**
     * 已存向量增删改时递增。对照向量平均靠这个在后台重算，不在打开页面时现场编码。
     * 默认实现不变化，占位库与测试替身可沿用。
     */
    fun contentRevisionFlow(): Flow<Long> = flowOf(0L)

    /**
     * 返回当前存储的全部向量 id；用于升级迁移（VectorStore → VectorizedLinksDataStore）。
     * 未实现时返回空集合。
     */
    suspend fun getAllIds(): Set<String>

    /**
     * 删除指定 id 的向量记录；用于文章缓存删除/自动清理时同步移除预向量化数据。
     */
    suspend fun removeIds(ids: Set<String>)

    /**
     * 清空存储的向量（含维度元信息），用于 Embedding 模型维度变化时重建缓存。
     */
    suspend fun clear()

    /** 是否可用（已打开库）。不得因此全量打包内存索引。 */
    fun isAvailable(): Boolean

    /**
     * 升级 inspect：packed 格式/维度/行数/快照均有效时不得重建。
     * 默认不重建（空实现/Stub）。
     */
    fun packedNeedsRebuildForUpgrade(): Boolean = false

    /**
     * 版本升级弹窗内全量建立连续块索引并写入同库 vec_packed。
     * 新安装空库由升级管理器直接打标，不必扫库。
     */
    suspend fun rebuildPackedIndexForUpgrade() {}

    /**
     * 后续冷启动首帧之后：优先读同库已落盘的连续块；对不齐才从 vec_rows 重灌并写回。
     * 不得在 Application.init / 第一帧调用。
     */
    suspend fun hydratePackedIndexAfterFirstFrame() {}
}
