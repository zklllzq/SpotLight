package com.xmankevin.lightspot.data.json.stream

import com.xmankevin.lightspot.data.json.LightSpotJsonEngine
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.StringReader
import java.io.StringWriter

class JsonStreamTest {

    @Serializable
    private data class Item(val title: String, val count: Int = 0, val note: String? = null)

    @Test
    fun writer_escapesAndProducesParseableJson() {
        val sw = StringWriter()
        JsonStreamWriteEngine(sw).apply {
            beginObject()
            name("s").value("引号\" 反斜杠\\ 换行\n 制表\t 控制\u0001 分隔\u2028")
            name("n").value(42L)
            name("d").value(2.5)
            name("b").value(true)
            name("nil").nullValue()
            name("arr").beginArray().value("a").value(1 as Number).endArray()
            endObject()
        }
        val text = sw.toString()
        assertTrue(text.contains("\\u0001"))
        assertTrue(text.contains("\\u2028"))
        val obj = LightSpotJsonEngine.shared.parseToJsonElement(text).jsonObject
        assertEquals("引号\" 反斜杠\\ 换行\n 制表\t 控制\u0001 分隔\u2028", obj.getValue("s").jsonPrimitive.content)
        assertEquals("42", obj.getValue("n").jsonPrimitive.content)
        assertTrue("nil" in obj)
    }

    @Test
    fun writer_serializeNullsFalse_dropsNullMembers() {
        val sw = StringWriter()
        JsonStreamWriteEngine(sw).apply {
            serializeNulls = false
            beginObject()
            name("a").nullValue()
            name("b").value("x")
            endObject()
        }
        assertEquals("""{"b":"x"}""", sw.toString())
    }

    @Test
    fun writer_jsonValueEmpty_letsCallerStreamRawValue() {
        val sw = StringWriter()
        val writer = JsonStreamWriteEngine(sw)
        writer.beginObject()
        writer.name("k1")
        writer.jsonValue("")
        sw.write("\"AAAA\"")
        writer.name("k2")
        writer.jsonValue("")
        sw.write("\"BBBB\"")
        writer.endObject()
        assertEquals("""{"k1":"AAAA","k2":"BBBB"}""", sw.toString())
    }

    @Test
    fun reader_walksTokensAndSkipsHugeValues() {
        val huge = "x".repeat(200_000)
        val json = """{"skip":{"nested":["$huge",1,true,null]},"keep":"v","n":"12","f":3.0,"list":[1,2]}"""
        val reader = JsonStreamReadEngine(StringReader(json))
        reader.beginObject()
        val seen = mutableMapOf<String, Any?>()
        while (reader.hasNext()) {
            when (val name = reader.nextName()) {
                "keep" -> seen[name] = reader.nextString()
                "n" -> seen[name] = reader.nextLong()
                "f" -> seen[name] = reader.nextLong()
                "list" -> {
                    reader.beginArray()
                    var sum = 0
                    while (reader.hasNext()) sum += reader.nextInt()
                    reader.endArray()
                    seen[name] = sum
                }
                else -> reader.skipValue()
            }
        }
        reader.endObject()
        assertEquals(JsonStreamToken.END_DOCUMENT, reader.peek())
        assertEquals(mapOf("keep" to "v", "n" to 12L, "f" to 3L, "list" to 3), seen)
    }

    @Test
    fun reader_decodesElementsViaKotlinx() {
        val json = """[{"title":"a","count":2,"extra":"ignored"},{"title":"b"}]"""
        val reader = JsonStreamReadEngine(StringReader(json))
        reader.beginArray()
        val items = buildList { while (reader.hasNext()) add(reader.decode(Item.serializer())) }
        reader.endArray()
        assertEquals(listOf(Item("a", 2), Item("b")), items)
    }

    @Test
    fun reader_numberLiteralSurvivesAsLong() {
        val reader = JsonStreamReadEngine(StringReader("""{"big":9007199254740993}"""))
        val element = reader.readElement().jsonObject
        assertEquals("9007199254740993", element.getValue("big").jsonPrimitive.content)
    }

    @Test
    fun encodeThenStreamDecode_roundTrips() {
        val sw = StringWriter()
        JsonStreamWriteEngine(sw).apply {
            serializeNulls = false
            beginArray()
            encode(Item.serializer(), Item("t", 1, null))
            encode(Item.serializer(), Item("u", 0, "n"))
            endArray()
        }
        assertFalse(sw.toString().contains("null"))
        val reader = JsonStreamReadEngine(StringReader(sw.toString()))
        reader.beginArray()
        val out = buildList { while (reader.hasNext()) add(reader.decode(Item.serializer())) }
        assertEquals(listOf(Item("t", 1, null), Item("u", 0, "n")), out)
    }
}
