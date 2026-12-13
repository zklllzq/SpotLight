package com.xmankevin.lightspot.data.llm.translate

import com.xmankevin.lightspot.data.llm.CloudEmptyResponseException
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudTranslationEngineTest {
    private val source = "The researchers published their findings after reviewing the initial set of results."
    private val translation = "研究人员在仔细审查首批样本的分析结果之后，正式公布了这次研究的主要发现。"
    private val citation = "A study of the long term effects of sunlight on the growth of trees"

    private fun pieces(input: String) = Json.parseToJsonElement(input).jsonObject.getValue("items").jsonArray.map {
        val row = it.jsonObject
        CloudTranslationPiece(row.getValue("id").jsonPrimitive.int, row.getValue("text").jsonPrimitive.content)
    }

    private fun answer(rows: List<CloudTranslationPiece>, transform: (CloudTranslationPiece) -> String) =
        Result.success(cloudTranslationInput(rows.reversed().map { it.copy(text = transform(it)) }))

    @Test
    fun plainAndLinked_keepTailTitleOrderAndSimilarParagraphs() = runBlocking {
        for (linked in listOf(false, true)) {
            val lines = (1..170).map { "$source $it" }
            val observed = mutableListOf<String>()
            val result = CloudTranslationEngine.translate(
                "Study results", lines.joinToString("\n\n"), "zh", false, linked, { error(it.toString()) },
            ) { _, input ->
                val batch = pieces(input)
                assertTrue(batch.size <= CloudTranslationEngine.MAX_ITEMS)
                assertTrue(batch.sumOf { it.text.length } <= CloudTranslationEngine.MAX_WEIGHT)
                observed += batch.map { it.text }
                answer(batch) { if (it.id == 0) "研究结果" else "$translation${it.id}" }
            }.getOrThrow()
            assertEquals(listOf("Study results") + lines, observed)
            assertEquals("研究结果", result.title)
            assertEquals((1..170).joinToString("\n\n") { "$translation$it" }, result.body)
            assertFalse(result.partialSuccess)
        }
    }

    @Test
    fun firstRoundRunsTwoBatchesAtOnceAndRecoveryOneAtATime() = runBlocking {
        val lines = (1..170).map { "$source $it" }
        var inFlight = 0
        var peak = 0
        var recoveryInFlight = 0
        var recoveryPeak = 0
        val result = CloudTranslationEngine.translate(
            "", lines.joinToString("\n\n"), "zh", false, false, {},
        ) { instruction, input ->
            val retry = instruction != cloudTranslationInstruction("zh", false)
            inFlight++
            peak = maxOf(peak, inFlight)
            if (retry) recoveryPeak = maxOf(recoveryPeak, ++recoveryInFlight)
            delay(5)
            inFlight--
            if (retry) recoveryInFlight--
            val batch = pieces(input)
            // 每批首段先失败一次，逼出各批的恢复请求。
            answer(batch) { if (!retry && it == batch.first()) "" else "$translation${it.id}" }
        }.getOrThrow()
        assertEquals(2, peak)
        assertEquals(1, recoveryPeak)
        assertEquals(lines.indices.joinToString("\n\n") { "$translation$it" }, result.body)
    }

    @Test
    fun oversizedParagraph_keepsUnicodeAndOriginalBreaks() = runBlocking {
        val body = "a".repeat(3599) + "🌿" + "b".repeat(8800) + "\n\n2\n\nEnd"
        val observed = mutableListOf<String>()
        val result = CloudTranslationEngine.translate("", body, "en", false, false, { error(it.toString()) }) { _, input ->
            val batch = pieces(input)
            observed += batch.map { it.text }
            answer(batch) { it.text.uppercase() }
        }.getOrThrow()
        assertTrue(observed.size >= 5)
        assertTrue(observed.none { it.first().isLowSurrogate() || it.last().isHighSurrogate() })
        assertEquals(body.uppercase(), result.body)
    }

    @Test
    fun rejectedLongSingleParagraph_recoversWithSmallerRequestsAndNoExtraParagraphs() = runBlocking {
        val body = (1..14).joinToString(" ") { "$it. $source" }
        val seen = mutableListOf<String>()
        val result = CloudTranslationEngine.translate("", body, "en", false, false, {
            assertEquals("EMPTY_RESPONSE", it.metric)
        }) { _, input ->
            val row = pieces(input).single()
            seen += row.text
            if (seen.size == 1) Result.failure(CloudEmptyResponseException())
            else answer(listOf(row)) { it.text.uppercase() }
        }.getOrThrow()
        assertEquals(body, seen.first())
        assertTrue(seen.size > 2 && seen.drop(1).all { it.length < body.length })
        assertEquals(body.uppercase(), result.body)
    }

    @Test
    fun linkedInput_preservesTextOutsideInlineAnchorsAndTrailingBlocks() {
        val parsed = HtmlLinkParser.extractLinksAndReplaceWithPlaceholders(
            """Before <a href="https://example.org">the reference</a> after.<p>$source</p>Final notes.""",
        )
        assertEquals("Before the reference after.\n\n$source\n\nFinal notes.", parsed.textWithPlaceholders)
        assertEquals("the reference", parsed.links.single().first)
    }

    @Test
    fun html_rebuildsOriginalNodesWithoutAcceptingModelTags() = runBlocking {
        val html = "<h2>Findings</h2>" + (1..160).joinToString("") {
            """<p><strong data-n="$it">Item $it</strong> $source $it</p>"""
        }
        val result = CloudTranslationEngine.translate("", html, "zh", true, false, { error(it.toString()) }) { _, input ->
            val batch = pieces(input)
            assertTrue(batch.none { '<' in it.text })
            answer(batch) {
                when {
                    it.text == "Findings" -> "研究发现"
                    it.text.startsWith("Item") -> "项目 ${it.text.substringAfterLast(' ')}"
                    else -> "$translation ${it.text.substringAfterLast(' ')}"
                }
            }
        }.getOrThrow()
        val doc = Jsoup.parseBodyFragment(result.body)
        assertTrue(result.isHtml)
        assertEquals(160, doc.select("p").size)
        assertEquals("项目 160", doc.select("strong[data-n=160]").text())
        assertTrue(doc.body().text().endsWith("$translation 160"))
        assertNull(TranslationBodyHealth.evaluateCloudBody(html, result.body, html = true, linked = false))
    }

    @Test
    fun citationRequiresContiguousEvidenceInSameParagraphAndIsNotPolishedAway() = runBlocking {
        val src = "$source “$citation”\n\n$source"
        val dest = "$translation《$citation》\n\n$translation"
        val result = CloudTranslationEngine.translate("", src, "zh", false, true, { error(it.toString()) }) { _, input ->
            answer(pieces(input)) { dest.split("\n\n")[it.id] }
        }.getOrThrow()
        assertEquals(dest, result.body)
        assertNull(TranslationBodyHealth.evaluateCloudBody(src, result.body, html = false, linked = true))
        val expected = TranslationBodyHealth.UnhealthyMetric.ENGLISH_CONTINUATION
        assertEquals(expected, TranslationBodyHealth.evaluateCloudBody("$source\n\n$source “$citation”", dest, false, true))
        assertEquals(expected, TranslationBodyHealth.paragraphMetric(src, "$translation《$citation》《$citation》"))
        assertEquals(expected, TranslationBodyHealth.paragraphMetric(src, dest.replace("trees", "birds")))
    }

    @Test
    fun unsourcedContinuation_retranslatesOnlyAffectedParagraph() = runBlocking {
        val calls = mutableListOf<List<Int>>()
        val result = CloudTranslationEngine.translate("", "$source\n\n$source", "zh", false, true, {
            assertEquals("ENGLISH_CONTINUATION", it.metric)
        }) { _, input ->
            val rows = pieces(input)
            calls += rows.map { it.id }
            answer(rows) { if (calls.size == 1 && it.id == 1) "$translation$citation" else "$translation${it.id}" }
        }.getOrThrow()
        assertEquals(listOf(listOf(0, 1), listOf(1)), calls)
        assertEquals("${translation}0\n\n${translation}1", result.body)
    }

    @Test
    fun badAndMissingItems_retryOnlyThoseIdsAndKeepOtherResults() = runBlocking {
        val requests = mutableListOf<List<Int>>()
        val rejections = mutableListOf<CloudTranslationRejection>()
        val result = CloudTranslationEngine.translate(
            "", (1..4).joinToString("\n\n") { "$source $it" }, "zh", false, true, rejections::add,
        ) { _, input ->
            val rows = pieces(input)
            requests += rows.map { it.id }
            if (requests.size == 1) {
                answer(rows.filterNot { it.id == 3 }) { if (it.id == 1) "火火火火" else "$translation${it.id}" }
            } else answer(rows) { "$translation${it.id}" }
        }.getOrThrow()
        assertEquals(listOf(listOf(0, 1, 2, 3), listOf(1), listOf(3)), requests)
        assertEquals(listOf("CHAR_REPEAT", "MISSING_ITEM"), rejections.map { it.metric })
        assertTrue(rejections.none { it.toString().contains("火") || it.toString().contains(source) })
        assertEquals((0..3).joinToString("\n\n") { "$translation$it" }, result.body)
    }

    @Test
    fun malformedResponse_splitsBatchAndDoesNotAcceptDuplicateIds() = runBlocking {
        val sizes = mutableListOf<Int>()
        val result = CloudTranslationEngine.translate("", "$source\n\n$source", "zh", false, false, {
            assertEquals("INVALID_BATCH", it.metric)
        }) { _, input ->
            val rows = pieces(input)
            sizes += rows.size
            if (rows.size > 1) Result.success("{\"items\":[")
            else answer(rows) { "$translation${it.id}" }
        }.getOrThrow()
        assertEquals(listOf(2, 1, 1), sizes)
        assertEquals("${translation}0\n\n${translation}1", result.body)
        val row = CloudTranslationPiece(7, "invalid")
        assertNull(decodeCloudTranslation(listOf(row), cloudTranslationInput(listOf(row, row))))
        assertNull(decodeCloudTranslation(listOf(row), cloudTranslationInput(listOf(row.copy(id = 8)))))
    }

    @Test
    fun repeatedSingleCharacter_remainsFailureAndNeverReportsPartialSuccess() = runBlocking {
        val rejections = mutableListOf<CloudTranslationRejection>()
        val calls = mutableSetOf<String>()
        val result = CloudTranslationEngine.translate("", source, "zh", false, true, rejections::add) { instruction, input ->
            assertTrue(calls.add(instruction + input))
            answer(pieces(input)) { "火" }
        }
        assertTrue(result.isFailure)
        assertEquals(2, calls.size)
        assertEquals(listOf("SINGLE_CHAR", "SINGLE_CHAR"), rejections.map { it.metric })
        assertNull(TranslationBodyHealth.paragraphMetric("火", "火"))
        assertEquals(TranslationBodyHealth.UnhealthyMetric.PROMPT_LEAK, TranslationBodyHealth.paragraphMetric(source, "我无法翻译"))
        assertEquals(TranslationBodyHealth.UnhealthyMetric.LINE_REPEAT,
            TranslationBodyHealth.evaluateCloudBody("$source\n\nAnother line", "$translation\n\n$translation", false, true))
    }

    @Test
    fun failureAndCancellation_doNotTriggerQualityRetry() = runBlocking {
        var calls = 0
        val network = IOException("network")
        val result = CloudTranslationEngine.translate("", source, "zh", false, false, { error(it.toString()) }) { _, _ ->
            calls++
            Result.failure(network)
        }
        assertSame(network, result.exceptionOrNull())
        val cancelled = CancellationException("cancelled")
        try {
            CloudTranslationEngine.translate("", source, "zh", false, false, { error(it.toString()) }) { _, _ ->
                calls++
                Result.failure(cancelled)
            }
            error("Cancellation must propagate")
        } catch (e: CancellationException) {
            assertSame(cancelled, e)
        }
        assertEquals(2, calls)
    }
}
