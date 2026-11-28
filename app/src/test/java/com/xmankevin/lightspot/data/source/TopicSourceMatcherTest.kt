package com.xmankevin.lightspot.data.source

import com.xmankevin.lightspot.data.llm.engine.OnDeviceEmbedding
import com.xmankevin.lightspot.data.llm.summary.SummaryInferenceStages
import com.xmankevin.lightspot.data.llm.prevec.StubVectorStore
import com.xmankevin.lightspot.data.llm.prevec.VectorStore
import com.xmankevin.lightspot.data.model.FeedItem
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.insight.topic.TopicSourceMatcher
class TopicSourceMatcherTest {

    private fun item(link: String, title: String, pub: String = "Wed, 11 Jun 2025 10:00:00 GMT") = FeedItem(
        title = title,
        link = link,
        description = "desc about $title",
        pubDate = pub,
        source = "src",
    )

    private val stubEmbedding = object : OnDeviceEmbedding {
        override fun isLoaded(): Boolean = false
        override suspend fun loadModel(modelPath: String): Boolean = false
        override suspend fun unloadModel() {}
        override suspend fun encode(text: String): FloatArray? = null
        override suspend fun encodeBatch(texts: List<String>): List<FloatArray>? = null
    }

    private class TestVectorStore(
        private val dimension: Int,
        private val searchResults: List<Pair<String, Float>> = emptyList(),
    ) : VectorStore {
        override suspend fun insert(id: String, vector: FloatArray) {}
        override suspend fun search(queryVector: FloatArray, k: Int): List<Pair<String, Float>> =
            searchResults.take(k)
        override suspend fun getDimension(): Int = dimension
        override suspend fun getVectorsByIds(ids: Set<String>): Map<String, FloatArray> = emptyMap()
        override suspend fun containsIds(ids: Set<String>): Set<String> = emptySet()
        override suspend fun getAllIds(): Set<String> = emptySet()
        override suspend fun removeIds(ids: Set<String>) {}
        override suspend fun clear() {}
        override fun isAvailable(): Boolean = true
    }

    @Test
    fun normalizeTokens_filtersShortAndDedupes() {
        val tokens = TopicSourceMatcher.normalizeTokens(listOf("AI", "人工智能", "ai", "  "))
        assertEquals(listOf("AI", "人工智能"), tokens)
    }

    @Test
    fun parseMatchTokensFromQueryAndTags_mergesQueryAndTags() {
        val tokens = TopicSourceMatcher.parseMatchTokensFromQueryAndTags("大模型 应用", listOf("AI", "芯片"))
        assertTrue(tokens.any { it.equals("大模型", ignoreCase = true) })
        assertTrue(tokens.contains("AI"))
        assertTrue(tokens.contains("芯片"))
    }

    @Test
    fun buildEmbedQuery_tokenJoin_withExtraTerms() {
        val query = TopicSourceMatcher.buildEmbedQuery(
            matchTokens = TopicSourceMatcher.parseMatchTokensFromQueryAndTags("AI,大模型", listOf("芯片")),
            embedExtraTerms = listOf("收藏标签"),
        )
        assertEquals("AI 大模型 芯片 收藏标签", query)
    }

    @Test
    fun keywordMatches_findsInTitleOrDescription() {
        val feed = item("1", "OpenAI 发布新模型")
        assertTrue(TopicSourceMatcher.keywordMatches(feed, listOf("OpenAI")))
    }

    @Test
    fun keywordMatches_usesTopicTagsTokenInDescription() {
        val feedItem = item("x", "无关标题", "Wed, 11 Jun 2025 10:00:00 GMT").copy(description = "关于芯片产业的描述")
        val tokens = TopicSourceMatcher.parseMatchTokensFromQueryAndTags("", listOf("芯片"))
        assertTrue(tokens.contains("芯片"))
        assertTrue(TopicSourceMatcher.keywordMatches(feedItem, tokens))
    }

    @Test
    fun select_withoutVector_keywordAndCap() = runBlocking {
        val items = listOf(
            item("a", "苹果发布会", "Wed, 11 Jun 2025 12:00:00 GMT"),
            item("b", "谷歌 I/O", "Wed, 11 Jun 2025 11:00:00 GMT"),
            item("c", "苹果供应链", "Wed, 11 Jun 2025 10:00:00 GMT"),
        )
        val result = TopicSourceMatcher.select(
            candidates = items,
            tokens = listOf("苹果"),
            vectorStore = StubVectorStore(),
            embedding = stubEmbedding,
            cap = 2,
        )
        assertEquals(2, result.size)
        assertEquals("a", result[0].link)
        assertEquals("c", result[1].link)
    }

    @Test
    fun select_noMatch_returnsEmpty() = runBlocking {
        val items = listOf(item("a", "无关标题"))
        val result = TopicSourceMatcher.select(
            candidates = items,
            tokens = listOf("不存在的关键词"),
            vectorStore = StubVectorStore(),
            embedding = stubEmbedding,
            cap = 50,
        )
        assertTrue(result.isEmpty())
    }

    @Test
    fun select_withVector_usesKnnNotKeywordOnly() = runBlocking {
        var encodeCalled = false
        var capturedEmbedQuery: String? = null
        val loadedEmbedding = object : OnDeviceEmbedding {
            override fun isLoaded(): Boolean = true
            override suspend fun loadModel(modelPath: String): Boolean = true
            override suspend fun unloadModel() {}
            override suspend fun encode(text: String): FloatArray? {
                encodeCalled = true
                capturedEmbedQuery = text
                return floatArrayOf(1f, 0f, 0f, 0f)
            }
            override suspend fun encodeBatch(texts: List<String>): List<FloatArray>? = null
        }
        val items = listOf(
            item("knn-only", "语义相关但无关键词命中"),
            item("keyword", "苹果新闻"),
        )
        val vectorStore = TestVectorStore(
            dimension = 4,
            searchResults = listOf("knn-only" to 0.95f, "keyword" to 0.5f),
        )
        val stages = mutableListOf<String>()
        val result = TopicSourceMatcher.select(
            candidates = items,
            tokens = listOf("苹果"),
            embedExtraTerms = listOf("半导体"),
            vectorStore = vectorStore,
            embedding = loadedEmbedding,
            cap = 10,
            stageRecorder = { stageId, _, _ -> stages.add(stageId) },
        )
        assertTrue(encodeCalled)
        assertEquals("苹果 半导体", capturedEmbedQuery)
        assertEquals(
            listOf(
                SummaryInferenceStages.STAGE_EMBED_ENCODE,
                SummaryInferenceStages.STAGE_EMBED_KNN,
            ),
            stages,
        )
        assertEquals(2, result.size)
        assertEquals("knn-only", result[0].link)
    }

    @Test
    fun select_withVector_encodeFailure_fallsBackToKeyword() = runBlocking {
        val loadedEmbedding = object : OnDeviceEmbedding {
            override fun isLoaded(): Boolean = true
            override suspend fun loadModel(modelPath: String): Boolean = true
            override suspend fun unloadModel() {}
            override suspend fun encode(text: String): FloatArray? = null
            override suspend fun encodeBatch(texts: List<String>): List<FloatArray>? = null
        }
        val items = listOf(item("a", "苹果新闻"))
        val result = TopicSourceMatcher.select(
            candidates = items,
            tokens = listOf("苹果"),
            vectorStore = TestVectorStore(dimension = 4),
            embedding = loadedEmbedding,
            cap = 10,
        )
        assertEquals(1, result.size)
        assertEquals("a", result[0].link)
    }

    @Test
    fun select_keywordOnlyIncludedWithKnn() = runBlocking {
        val loadedEmbedding = object : OnDeviceEmbedding {
            override fun isLoaded(): Boolean = true
            override suspend fun loadModel(modelPath: String): Boolean = true
            override suspend fun unloadModel() {}
            override suspend fun encode(text: String): FloatArray? = floatArrayOf(1f, 0f, 0f, 0f)
            override suspend fun encodeBatch(texts: List<String>): List<FloatArray>? = null
        }
        val items = listOf(
            item("knn-only", "语义相关"),
            item("keyword-only", "苹果独家", "Wed, 11 Jun 2025 12:00:00 GMT"),
        )
        val vectorStore = TestVectorStore(
            dimension = 4,
            searchResults = listOf("knn-only" to 0.9f),
        )
        val result = TopicSourceMatcher.select(
            candidates = items,
            tokens = listOf("苹果"),
            vectorStore = vectorStore,
            embedding = loadedEmbedding,
            cap = 10,
        )
        assertEquals(2, result.size)
        assertEquals("knn-only", result[0].link)
        assertEquals("keyword-only", result[1].link)
    }

    @Test
    fun select_withoutVector_keywordOnlySortedByPubDate() = runBlocking {
        val older = item("a", "AI 旧闻", "Wed, 11 Jun 2025 08:00:00 GMT")
        val newer = item("b", "AI 新闻", "Wed, 11 Jun 2025 12:00:00 GMT")
        val unrelated = item("c", "体育", "Wed, 11 Jun 2025 10:00:00 GMT").copy(description = "足球")
        val matched = TopicSourceMatcher.select(
            candidates = listOf(older, newer, unrelated),
            tokens = listOf("AI"),
            vectorStore = StubVectorStore(),
            embedding = stubEmbedding,
            cap = 50,
        )
        assertEquals(listOf("b", "a"), matched.map { it.link })
    }

    @Test
    fun select_withVector_sortsByCosineScore() = runBlocking {
        val low = item("low", "x")
        val high = item("high", "y")
        val mid = item("mid", "z")
        val vectorStore = object : VectorStore {
            override suspend fun insert(id: String, vector: FloatArray) {}
            override suspend fun search(queryVector: FloatArray, k: Int): List<Pair<String, Float>> =
                listOf("high" to 0.9f, "mid" to 0.5f, "low" to 0.1f).take(k)
            override suspend fun getDimension(): Int = 4
            override suspend fun getVectorsByIds(ids: Set<String>): Map<String, FloatArray> = emptyMap()
            override suspend fun containsIds(ids: Set<String>): Set<String> = emptySet()
            override suspend fun getAllIds(): Set<String> = emptySet()
            override suspend fun removeIds(ids: Set<String>) {}
            override suspend fun clear() {}
            override fun isAvailable(): Boolean = true
        }
        val embedding = object : OnDeviceEmbedding {
            override fun isLoaded(): Boolean = true
            override suspend fun loadModel(modelPath: String): Boolean = true
            override suspend fun unloadModel() {}
            override suspend fun encode(text: String): FloatArray = floatArrayOf(1f, 0f, 0f, 0f)
            override suspend fun encodeBatch(texts: List<String>): List<FloatArray>? = null
        }
        val matched = TopicSourceMatcher.select(
            candidates = listOf(low, mid, high),
            tokens = listOf("话题"),
            vectorStore = vectorStore,
            embedding = embedding,
            cap = 50,
        )
        assertEquals(listOf("high", "mid", "low"), matched.map { it.link })
    }
}
