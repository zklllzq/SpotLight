package com.xmankevin.lightspot.data.llm

import com.xmankevin.lightspot.data.json.LightSpotJsonEngine
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.llm.favoritesummary.FavoriteEmptyShellRecoveryPolicy
import com.xmankevin.lightspot.data.llm.favoritesummary.extractFavoriteSummaryFromJson
import com.xmankevin.lightspot.data.llm.favoritesummary.extractFavoriteTagsFromJson
import com.xmankevin.lightspot.data.llm.favoritesummary.extractTopLevelJsonObjects
import com.xmankevin.lightspot.data.llm.favoritesummary.isFavoriteEmptyShellOrRefusalRaw
import com.xmankevin.lightspot.data.llm.favoritesummary.isInsightEmptyShellOrRefusalRaw
import com.xmankevin.lightspot.data.llm.favoritesummary.isProfileEmptyShellOrRefusalRaw
import com.xmankevin.lightspot.data.llm.favoritesummary.looksLikeFavoriteTag
import com.xmankevin.lightspot.data.llm.favoritesummary.mergeAdjacentFavoriteJsonObjects
import com.xmankevin.lightspot.data.llm.favoritesummary.profileRawHasUsableReaderSummary
import com.xmankevin.lightspot.data.llm.favoritesummary.repairFavoriteFullwidthFieldSplit
import com.xmankevin.lightspot.data.llm.favoritesummary.repairJsonStructuralSymbols
import com.xmankevin.lightspot.data.llm.favoritesummary.clipSalvagedFavoriteSummary
import com.xmankevin.lightspot.data.llm.favoritesummary.favoriteRetryPromptAfterEcho
import com.xmankevin.lightspot.data.llm.favoritesummary.isFavoriteInstructionEchoRaw
import com.xmankevin.lightspot.data.llm.favoritesummary.repairEscapedFavoriteFieldBoundary
import com.xmankevin.lightspot.data.llm.favoritesummary.salvageFavoriteResultFromRaw
import com.xmankevin.lightspot.data.llm.favoritesummary.salvageFavoriteTagsOnlyFromRaw
import com.xmankevin.lightspot.data.llm.favoritesummary.sanitizeFavoriteJsonCandidate
class FavoriteJsonRepairTest {

    @Test
    fun `正常 JSON 不应被改坏`() {
        val raw = """{"summary":"普通摘要","tags":["AI","汽车"]}"""
        assertEquals(raw, sanitizeFavoriteJsonCandidate(raw))
        val obj = LightSpotJsonEngine.lenient.parseToJsonElement(sanitizeFavoriteJsonCandidate(raw)).jsonObject
        assertEquals("普通摘要", obj.getValue("summary").jsonPrimitive.content)
    }

    @Test
    fun `summary 内中文习惯半角引号应转义后可解析`() {
        val raw = """{"summary":"OpenAI 以"有限预览"形式推出新功能","tags":["AI","产品"]}"""
        val obj = LightSpotJsonEngine.lenient.parseToJsonElement(sanitizeFavoriteJsonCandidate(raw)).jsonObject
        assertEquals("""OpenAI 以"有限预览"形式推出新功能""", obj.getValue("summary").jsonPrimitive.content)
        assertEquals("AI", obj.getValue("tags").jsonArray[0].jsonPrimitive.content)
    }

    @Test
    fun `尾逗号与中文引号可同时修复`() {
        val raw = """{"summary":"以"灰度测试"方式发布","tags":["发布","产品",],}"""
        val obj = LightSpotJsonEngine.lenient.parseToJsonElement(sanitizeFavoriteJsonCandidate(raw)).jsonObject
        assertEquals("""以"灰度测试"方式发布""", obj.getValue("summary").jsonPrimitive.content)
        assertEquals(2, obj.getValue("tags").jsonArray.size)
    }

    @Test
    fun `summary 内引号后冒号应按正文处理`() {
        val raw = """{"summary":"官方强调"有限预览":只向部分用户开放","tags":["AI"]}"""
        val obj = LightSpotJsonEngine.lenient.parseToJsonElement(sanitizeFavoriteJsonCandidate(raw)).jsonObject
        assertEquals("""官方强调"有限预览":只向部分用户开放""", obj.getValue("summary").jsonPrimitive.content)
    }

    // ---- 结构符修复：端侧模型写反或截断时不得触发整篇重跑 ----

    @Test
    fun `对象被全角逗号拆开后标签仍能解析`() {
        val raw = """{"摘要":"野人先生完成首轮融资。"}，"标签":["野人先生","黑蚁资本","融资"]}"""
        val joined = repairFavoriteFullwidthFieldSplit(raw)
        assertEquals(joined, extractTopLevelJsonObjects(joined).singleOrNull())
        val obj = LightSpotJsonEngine.lenient.parseToJsonElement(joined).jsonObject
        assertEquals("野人先生完成首轮融资。", obj.getValue("摘要").jsonPrimitive.content)
        assertEquals(3, obj.getValue("标签").jsonArray.size)
        assertEquals("融资", obj.getValue("标签").jsonArray[2].jsonPrimitive.content)
    }

    @Test
    fun `结构符写反的 tags 数组应可解析且不丢标签`() {
        // 实测原文：模型把收尾写成 `"地缘政治"}]}`（} 与 ] 颠倒）
        val raw = """{"summary":"镓锗稀土正从矿产变为战略资源","tags":["战略资源","稀土","地缘政治"}]}"""
        val obj = LightSpotJsonEngine.lenient.parseToJsonElement(sanitizeFavoriteJsonCandidate(raw)).jsonObject
        assertEquals("镓锗稀土正从矿产变为战略资源", obj.getValue("summary").jsonPrimitive.content)
        assertEquals(3, obj.getValue("tags").jsonArray.size)
        assertEquals("地缘政治", obj.getValue("tags").jsonArray[2].jsonPrimitive.content)
    }

    @Test
    fun `在数组中途被截断应补全并保留已生成标签`() {
        val raw = """{"summary":"摘要正文","tags":["战略资源","稀土""""
        val obj = LightSpotJsonEngine.lenient.parseToJsonElement(sanitizeFavoriteJsonCandidate(raw)).jsonObject
        assertEquals("摘要正文", obj.getValue("summary").jsonPrimitive.content)
        assertEquals(2, obj.getValue("tags").jsonArray.size)
    }

    @Test
    fun `在字符串中途被截断应补全引号并保留 summary`() {
        val raw = """{"summary":"这条摘要写到一半就没了"""
        val obj = LightSpotJsonEngine.lenient.parseToJsonElement(sanitizeFavoriteJsonCandidate(raw)).jsonObject
        assertEquals("这条摘要写到一半就没了", obj.getValue("summary").jsonPrimitive.content)
    }

    @Test
    fun `多余的闭合符应被丢弃而非导致解析失败`() {
        val raw = """{"summary":"摘要","tags":["AI"]}]}"""
        val obj = LightSpotJsonEngine.lenient.parseToJsonElement(sanitizeFavoriteJsonCandidate(raw)).jsonObject
        assertEquals("摘要", obj.getValue("summary").jsonPrimitive.content)
        assertEquals(1, obj.getValue("tags").jsonArray.size)
    }

    @Test
    fun `结构合法的 JSON 经结构修复应为恒等变换`() {
        val raw = """{"a":{"b":["c",{"d":"e"}]},"f":"g"}"""
        assertEquals(raw, repairJsonStructuralSymbols(raw))
    }

    @Test
    fun `字符串内的括号不应参与结构配对`() {
        val raw = """{"summary":"他说：这是一个 [重要] 的 {转折}","tags":["AI"]}"""
        val obj = LightSpotJsonEngine.lenient.parseToJsonElement(sanitizeFavoriteJsonCandidate(raw)).jsonObject
        assertEquals("他说：这是一个 [重要] 的 {转折}", obj.getValue("summary").jsonPrimitive.content)
        assertEquals(1, obj.getValue("tags").jsonArray.size)
    }

    @Test
    fun `转义引号不应被误判为字符串结束`() {
        val raw = """{"summary":"他说\"你好\"就走了","tags":["AI"]}"""
        val obj = LightSpotJsonEngine.lenient.parseToJsonElement(sanitizeFavoriteJsonCandidate(raw)).jsonObject
        assertEquals("""他说"你好"就走了""", obj.getValue("summary").jsonPrimitive.content)
        assertEquals(1, obj.getValue("tags").jsonArray.size)
    }

    // ---- 中文 key：模型在中文语境下会把 key 一并中文化，不得因此整条失败 ----

    @Test
    fun `中英文 key 都应能取到摘要`() {
        val english = LightSpotJsonEngine.lenient.parseToJsonElement("""{"summary":"英文 key"}""").jsonObject
        assertEquals("英文 key", extractFavoriteSummaryFromJson(english))
        val chinese = LightSpotJsonEngine.lenient.parseToJsonElement("""{"摘要":"中文 key"}""").jsonObject
        assertEquals("中文 key", extractFavoriteSummaryFromJson(chinese))
    }

    @Test
    fun `中英文 key 都应能取到标签`() {
        val english = LightSpotJsonEngine.lenient.parseToJsonElement("""{"tags":["AI","汽车"]}""").jsonObject
        assertEquals(listOf("AI", "汽车"), extractFavoriteTagsFromJson(english))
        val chinese = LightSpotJsonEngine.lenient.parseToJsonElement("""{"标签":["AI","汽车"]}""").jsonObject
        assertEquals(listOf("AI", "汽车"), extractFavoriteTagsFromJson(chinese))
    }

    @Test
    fun `重复标签应去重且上限 10 个`() {
        val obj = LightSpotJsonEngine.lenient.parseToJsonElement(
            """{"标签":["稀土","稀土","a","b","c","d","e","f","g","h","i","j"]}""",
        ).jsonObject
        val tags = extractFavoriteTagsFromJson(obj)
        assertEquals(10, tags.size)
        assertEquals(1, tags.count { it == "稀土" })
    }

    @Test
    fun `缺少任一已知 key 时返回 null 而非空串`() {
        val obj = LightSpotJsonEngine.lenient.parseToJsonElement("""{"foo":"bar"}""").jsonObject
        assertNull(extractFavoriteSummaryFromJson(obj))
        assertEquals(emptyList<String>(), extractFavoriteTagsFromJson(obj))
    }

    // ---- 兜底打捞：JSON 语法坏掉但内容完好时不得触发整条重试链 ----

    @Test
    fun `真机实测的畸形输出应被打捞回来`() {
        // 08-07 01:05 SM8845P/mnn_cpu 实测原文：标签数组丢了 key 又被引号整体包住，
        // 任何括号级修复都救不回来，但摘要与 5 个标签本身完全正确。
        val raw = """{"摘要":"李卫铳于2014年起致力于推动中国具身智能发展，成功推出'里掂'人形机器人及多款相关产品。",""" +
            """"['具身智能','机器人','李卫铃','里工实业','国际竞争']}"}"""
        val salvaged = salvageFavoriteResultFromRaw(raw)
        assertNotNull(salvaged)
        val (summary, tags) = salvaged!!
        assertTrue(summary.startsWith("李卫铳于2014年起"))
        assertEquals(listOf("具身智能", "机器人", "李卫铃", "里工实业", "国际竞争"), tags)
    }

    @Test
    fun `摘要未闭合导致标签 key 带反斜杠时仍应打捞标签`() {
        // 01:49 真机：摘要未闭合，模型写出 \"标签\":[...]
        val raw = "{\"摘要\":\"德系最大 SUV 奥迪 Q9 于广州车展首秀\",\\\"标签\\\":[\\\"奥迪 Q9\\\",\\\"德系 SUV\\\",\\\"广州车展\\\",\\\"六座布局\\\"]}"
        val salvaged = salvageFavoriteResultFromRaw(raw)
        assertNotNull(salvaged)
        val (summary, tags) = salvaged!!
        assertTrue(summary.contains("奥迪 Q9"))
        assertFalse("摘要不得吞进标签字段", summary.contains("标签"))
        assertEquals(listOf("奥迪 Q9", "德系 SUV", "广州车展", "六座布局"), tags)
    }

    @Test
    fun `句号后直接接转义标签字段时摘要不吞标签`() {
        val raw = """```  [理解用户任务，分析给定内容，提取关键信息，生成符合要求的摘要和标签。   {"摘要":"算法工资实验使护理行业不稳定，员工无法确定收入，行业面临连锁影响。\"标签\":[\"工资波动\",\"算法管理\",\"护理人员\",\"收入不确定\",\"行业连锁反应\"]}"""
        val salvaged = salvageFavoriteResultFromRaw(raw)
        assertNotNull(salvaged)
        val (summary, tags) = salvaged!!
        assertEquals("算法工资实验使护理行业不稳定，员工无法确定收入，行业面临连锁影响。", summary)
        assertEquals(listOf("工资波动", "算法管理", "护理人员", "收入不确定", "行业连锁反应"), tags)
    }

    @Test
    fun `vivo 摘要转义未闭合时不得把标签 JSON 并进摘要`() {
        // 11-30 12:12 真机：调色盘。\",\"标签\":[…] — salvage 曾把尾巴写进用户可见摘要
        val raw = """```json {"摘要":"vivo S70 新增\"闪光定格 Live\"，暗光下按快门即可定格最好看的一帧，实现人物立起后再自动环绕运镜，由清晰人像生成真实空间感知。同时\"趣贴\"功能自动识别画面主体生成动态贴纸，保留 Live 调色盘。\",\"标签\":[\"vivo S70\",\"闪光定格 Live\",\"暗光人像\",\"空间影像\",\"趣贴\",\"Live 调色盘\"]}" ```"""
        val boundaryFixed = repairEscapedFavoriteFieldBoundary(raw)
        assertTrue("须还原成 \",\"标签\":（含摘要闭合引号）", boundaryFixed.contains("\",\"标签\":"))
        assertFalse("不得只修成 ,\"标签\": 而丢掉摘要闭合引号", Regex("""。,"标签":""").containsMatchIn(boundaryFixed))
        val salvaged = salvageFavoriteResultFromRaw(raw)
        assertNotNull(salvaged)
        val (summary, tags) = salvaged!!
        assertTrue(summary.contains("闪光定格 Live"))
        assertTrue(summary.contains("调色盘"))
        assertFalse(summary.contains("\"标签\""))
        assertFalse(summary.contains("暗光人像"))
        assertFalse("摘要末不得残留字段分隔逗号", summary.endsWith(","))
        assertEquals(
            listOf("vivo S70", "闪光定格 Live", "暗光人像", "空间影像", "趣贴", "Live 调色盘"),
            tags,
        )
        assertTrue(summary.endsWith("调色盘。"))
    }

    @Test
    fun `clipSalvagedFavoriteSummary 截断标签残片`() {
        val dirty = """正文结束。","标签":["A","B"]}"""
        assertEquals("正文结束。", clipSalvagedFavoriteSummary(dirty))
    }

    @Test
    fun `instruction-echo 占位输出可识别`() {
        assertTrue(isFavoriteInstructionEchoRaw("{摘要描述} 标签：[简短标签短语]"))
        assertTrue(isFavoriteInstructionEchoRaw("{摘要，标签}"))
        assertTrue(
            isFavoriteInstructionEchoRaw(
                "``` [提取核心事实、时间、人物、事件、影响、意义等关键信息，按重要性排序] ``` （已为您生成符合要求的摘要和标签）",
            ),
        )
        assertFalse(
            "提示词回声不得算空壳，否则强制档会跳过重装",
            isFavoriteEmptyShellOrRefusalRaw("{摘要描述}"),
        )
        assertTrue(
            isFavoriteInstructionEchoRaw(
                """{"摘要":"[在关注主题中隐藏的内容，体现正文信息增量，约100-200字]","标签":["关键词1","关键词2"]}""",
            ),
        )
        assertTrue(isFavoriteInstructionEchoRaw("""{"摘要":"...","标签":["...","..."]}"""))
        assertTrue(isFavoriteInstructionEchoRaw("```python\n[提取标题、摘要、标签等结构化信息]\n```\n[最终输出为 JSON 格式]"))
        assertFalse(isFavoriteEmptyShellOrRefusalRaw("""{"摘要":"...","标签":["...","..."]}"""))
        val echoed = """{"摘要":"[100-200字，体现正文信息增量]","标签":["最多10项"]}"""
        val retried = favoriteRetryPromptAfterEcho("原提示", echoed)
        assertTrue(retried.startsWith("原提示"))
        assertTrue(retried.contains("禁止省略号"))
        assertEquals("原提示", favoriteRetryPromptAfterEcho("原提示", """{"摘要":"护理薪酬不稳定","标签":["零工"]}"""))
        assertFalse(isFavoriteInstructionEchoRaw("""{"摘要":"稀土价格波动","标签":["稀土"]}"""))
        assertFalse(isFavoriteInstructionEchoRaw("""{"摘要":"关键词研究的十年变化","标签":["关键词"]}"""))
    }

    @Test
    fun `带 key 的标签数组优先于裸数组`() {
        val raw = """{"摘要":"正文提到 ['干扰项'] 这样的写法","标签":["真标签A","真标签B"]}"""
        val (_, tags) = salvageFavoriteResultFromRaw(raw)!!
        assertEquals(listOf("真标签A", "真标签B"), tags)
    }

    @Test
    fun `摘要正文里的方括号不得被当成标签`() {
        // 单项裸数组不满足最少 2 项，且位置在摘要之内，须原样忽略
        val raw = """{"摘要":"他说：这是一个 [重要] 的转折"}"""
        val (summary, tags) = salvageFavoriteResultFromRaw(raw)!!
        assertEquals("他说：这是一个 [重要] 的转折", summary)
        assertEquals(emptyList<String>(), tags)
    }

    @Test
    fun `含标点的长片段不得被当成标签`() {
        val raw = """{"摘要":"摘要正文","['这是一句很长的话，明显不是标签','另一段正文。']}"}"""
        val (_, tags) = salvageFavoriteResultFromRaw(raw)!!
        assertEquals(emptyList<String>(), tags)
    }

    @Test
    fun `捞不到摘要时返回 null 交由重试处理`() {
        assertNull(salvageFavoriteResultFromRaw("""完全不是 JSON 的一段话"""))
        assertNull(salvageFavoriteResultFromRaw("""{"foo":"bar"}"""))
    }

    @Test
    fun `两段拼接的摘要与标签对象应合并解析`() {
        val raw = """{"摘要":"岚图追光 S 上市，其大回环设计吸引注意，FUV概念被重新诠释，性能故事难以讲。"}{"标签":["FUV概念","大回环设计","性能故事难讲","新命名"]}"""
        val merged = mergeAdjacentFavoriteJsonObjects(raw)
        assertNotNull(merged)
        val obj = LightSpotJsonEngine.lenient.parseToJsonElement(merged!!).jsonObject
        assertEquals("岚图追光 S 上市，其大回环设计吸引注意，FUV概念被重新诠释，性能故事难以讲。", extractFavoriteSummaryFromJson(obj))
        assertEquals(
            listOf("FUV概念", "大回环设计", "性能故事难讲", "新命名"),
            extractFavoriteTagsFromJson(obj),
        )
        assertEquals(2, extractTopLevelJsonObjects(raw).size)
    }

    @Test
    fun `仅标签路径两段拼接也应合并出标签`() {
        val raw = """{"摘要":"一段摘要"}{"标签":["FUV概念","大回环设计"]}"""
        val merged = mergeAdjacentFavoriteJsonObjects(raw)
        assertNotNull(merged)
        val obj = LightSpotJsonEngine.lenient.parseToJsonElement(merged!!).jsonObject
        assertEquals(listOf("FUV概念", "大回环设计"), extractFavoriteTagsFromJson(obj))
    }

    // ---- 「仅标签」兜底：无摘要锚点，必须比「一句话+标签」更保守 ----

    @Test
    fun `仅标签路径应认中英文 key 的数组`() {
        assertEquals(
            listOf("AI", "汽车"),
            salvageFavoriteTagsOnlyFromRaw("""{"标签":["AI","汽车"]"""),
        )
        assertEquals(
            listOf("AI", "汽车"),
            salvageFavoriteTagsOnlyFromRaw("""{"tags":['AI','汽车']"""),
        )
    }

    @Test
    fun `仅标签路径不得打捞无 key 的裸数组`() {
        // 没有摘要当锚点，裸数组无法与正文片段区分，宁可返回空走原有重试
        assertEquals(emptyList<String>(), salvageFavoriteTagsOnlyFromRaw("""{"['AI','汽车']}"}"""))
        assertEquals(emptyList<String>(), salvageFavoriteTagsOnlyFromRaw("""正文提到 ["AI","汽车"] 这样的写法"""))
    }

    @Test
    fun `仅标签路径上限 10 个`() {
        val raw = """{"标签":["a","b","c","d","e","f","g","h","i","j","k","l"]}"""
        assertEquals(10, salvageFavoriteTagsOnlyFromRaw(raw).size)
    }

    @Test
    fun `标签特征校验`() {
        assertTrue(looksLikeFavoriteTag("具身智能"))
        assertTrue(looksLikeFavoriteTag("AI"))
        assertFalse("含逗号的不是标签", looksLikeFavoriteTag("具身智能，机器人"))
        assertFalse("过长的不是标签", looksLikeFavoriteTag("这是一个明显超出标签长度上限的句子"))
        assertFalse("含空格的不是标签", looksLikeFavoriteTag("a b"))
        assertFalse(looksLikeFavoriteTag(""))
    }

    @Test
    fun `OpenCL 空壳与拒答 raw 可识别`() {
        assertTrue(isFavoriteEmptyShellOrRefusalRaw("""{"摘要":"","标签":[]}"""))
        assertTrue(isFavoriteEmptyShellOrRefusalRaw("""{"错误": "未收到待分析文章"}"""))
        assertTrue(isFavoriteEmptyShellOrRefusalRaw("""{"error":"missing article"}"""))
        assertFalse(isFavoriteEmptyShellOrRefusalRaw("""{"摘要":"稀土价格波动","标签":["稀土"]}"""))
    }

    @Test
    fun `空壳恢复不得把成功路径推进重试`() {
        val good = """{"摘要":"稀土价格波动","标签":["稀土"]}"""
        assertFalse(FavoriteEmptyShellRecoveryPolicy.shouldEnterRecovery(firstParseSucceeded = true))
        assertTrue(FavoriteEmptyShellRecoveryPolicy.shouldEnterRecovery(firstParseSucceeded = false))
        assertEquals(1, FavoriteEmptyShellRecoveryPolicy.MAX_CHEAP_SAME_SESSION_RETRIES)
        val empty = """{"摘要":"","标签":[]}"""
        val truncated = """{"摘要": "DeepSeek-V4 已开源，性能显著提升。"}"""
        assertTrue(FavoriteEmptyShellRecoveryPolicy.shouldSkipExpensiveReload(empty))
        assertFalse(FavoriteEmptyShellRecoveryPolicy.shouldSkipExpensiveReload(good))
        assertFalse(FavoriteEmptyShellRecoveryPolicy.shouldSkipExpensiveReload(truncated))
        assertFalse(FavoriteEmptyShellRecoveryPolicy.isEmptyShell(good))
        assertTrue(FavoriteEmptyShellRecoveryPolicy.shouldSkipExpensiveReloadAfterCheapRetry(empty, null))
        assertTrue(FavoriteEmptyShellRecoveryPolicy.shouldSkipExpensiveReloadAfterCheapRetry(empty, empty))
        assertFalse(FavoriteEmptyShellRecoveryPolicy.shouldSkipExpensiveReloadAfterCheapRetry(empty, truncated))
        assertFalse(FavoriteEmptyShellRecoveryPolicy.shouldSkipExpensiveReloadAfterCheapRetry(truncated, truncated))
    }

    @Test
    fun `速览与画像空壳判定及重装边界`() {
        val insightEmpty = """{"narrativeBody":"","quickConclusion":""}"""
        val insightBody = """{"narrativeBody":"模型已开源，基准测试提升明显。","quickConclusion":"开源且变强"}"""
        val insightTruncated = """{"narrativeBody": "DeepSeek-V4 已开源，性能显著提升。"}"""
        val profileEmpty = """{"readerSummary":"","notInterestedThemes":[]}"""
        val profileOk = """{"readerSummary":"你常看科技与汽车。","notInterestedThemes":["娱乐八卦"]}"""
        assertTrue(isInsightEmptyShellOrRefusalRaw(insightEmpty))
        assertTrue(isInsightEmptyShellOrRefusalRaw("""{"错误":"未收到待分析文章"}"""))
        assertFalse(isInsightEmptyShellOrRefusalRaw(insightBody))
        assertTrue(isProfileEmptyShellOrRefusalRaw(profileEmpty))
        assertFalse(isProfileEmptyShellOrRefusalRaw(profileOk))
        assertTrue(profileRawHasUsableReaderSummary(profileOk))
        assertFalse(profileRawHasUsableReaderSummary(profileEmpty))
        assertTrue(
            FavoriteEmptyShellRecoveryPolicy.shouldSkipExpensiveReloadAfterCheapRetry(
                insightEmpty,
                insightEmpty,
                ::isInsightEmptyShellOrRefusalRaw,
            ),
        )
        assertFalse(
            FavoriteEmptyShellRecoveryPolicy.shouldSkipExpensiveReloadAfterCheapRetry(
                insightEmpty,
                insightTruncated,
                ::isInsightEmptyShellOrRefusalRaw,
            ),
        )
        assertTrue(
            FavoriteEmptyShellRecoveryPolicy.shouldSkipExpensiveReloadAfterCheapRetry(
                profileEmpty,
                profileEmpty,
                ::isProfileEmptyShellOrRefusalRaw,
            ),
        )
        assertFalse(
            FavoriteEmptyShellRecoveryPolicy.shouldSkipExpensiveReloadAfterCheapRetry(
                profileEmpty,
                profileOk,
                ::isProfileEmptyShellOrRefusalRaw,
            ),
        )
    }
}
