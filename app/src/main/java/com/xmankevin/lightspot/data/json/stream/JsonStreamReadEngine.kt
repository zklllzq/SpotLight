package com.xmankevin.lightspot.data.json.stream

import java.io.Closeable
import java.io.IOException
import java.io.Reader

enum class JsonStreamToken {
    BEGIN_ARRAY,
    END_ARRAY,
    BEGIN_OBJECT,
    END_OBJECT,
    NAME,
    STRING,
    NUMBER,
    BOOLEAN,
    NULL,
    END_DOCUMENT,
}

class JsonStreamSyntaxException(message: String) : IOException(message)

/**
 * 流式 JSON 读取（不把整份文档读进内存）。用于配置导入等大文件；
 * 单个值可经 [readElement] 交给 kotlinx 解码。
 *
 * 宽松点（与旧 Gson 读法一致）：[nextString] 接受数字字面量，[nextLong]/[nextDouble]/[nextInt] 接受引号包裹的数字。
 */
class JsonStreamReadEngine(private val input: Reader) : Closeable {

    private val buffer = CharArray(8192)
    private var pos = 0
    private var limit = 0
    private var consumedBeforeBuffer = 0L

    private var stack = IntArray(32)
    private var stackSize = 0
    private var peeked: JsonStreamToken? = null

    init {
        push(SCOPE_EMPTY_DOCUMENT)
    }

    fun peek(): JsonStreamToken {
        peeked?.let { return it }
        val token = when (stack[stackSize - 1]) {
            SCOPE_EMPTY_DOCUMENT -> {
                stack[stackSize - 1] = SCOPE_NONEMPTY_DOCUMENT
                peekValue()
            }
            SCOPE_NONEMPTY_DOCUMENT -> {
                if (peekNonWhitespace() == EOF) JsonStreamToken.END_DOCUMENT
                else syntaxError("文档末尾多余内容")
            }
            SCOPE_EMPTY_ARRAY -> {
                stack[stackSize - 1] = SCOPE_NONEMPTY_ARRAY
                if (peekNonWhitespace() == ']'.code) {
                    pos++
                    JsonStreamToken.END_ARRAY
                } else {
                    peekValue()
                }
            }
            SCOPE_NONEMPTY_ARRAY -> when (peekNonWhitespace()) {
                ']'.code -> {
                    pos++
                    JsonStreamToken.END_ARRAY
                }
                ','.code -> {
                    pos++
                    peekValue()
                }
                else -> syntaxError("数组元素之间缺少逗号")
            }
            SCOPE_EMPTY_OBJECT -> when (peekNonWhitespace()) {
                '}'.code -> {
                    pos++
                    JsonStreamToken.END_OBJECT
                }
                '"'.code -> {
                    pos++
                    JsonStreamToken.NAME
                }
                else -> syntaxError("对象键须为字符串")
            }
            SCOPE_NONEMPTY_OBJECT -> when (peekNonWhitespace()) {
                '}'.code -> {
                    pos++
                    JsonStreamToken.END_OBJECT
                }
                ','.code -> {
                    pos++
                    if (peekNonWhitespace() != '"'.code) syntaxError("对象键须为字符串")
                    pos++
                    JsonStreamToken.NAME
                }
                else -> syntaxError("对象成员之间缺少逗号")
            }
            SCOPE_DANGLING_NAME -> {
                if (peekNonWhitespace() != ':'.code) syntaxError("键后缺少冒号")
                pos++
                stack[stackSize - 1] = SCOPE_NONEMPTY_OBJECT
                peekValue()
            }
            else -> throw IllegalStateException("JsonStreamReadEngine 已关闭")
        }
        peeked = token
        return token
    }

    fun hasNext(): Boolean {
        val p = peek()
        return p != JsonStreamToken.END_OBJECT && p != JsonStreamToken.END_ARRAY && p != JsonStreamToken.END_DOCUMENT
    }

    fun beginObject() {
        expect(JsonStreamToken.BEGIN_OBJECT)
        push(SCOPE_EMPTY_OBJECT)
    }

    fun endObject() {
        expect(JsonStreamToken.END_OBJECT)
        stackSize--
    }

    fun beginArray() {
        expect(JsonStreamToken.BEGIN_ARRAY)
        push(SCOPE_EMPTY_ARRAY)
    }

    fun endArray() {
        expect(JsonStreamToken.END_ARRAY)
        stackSize--
    }

    fun nextName(): String {
        expect(JsonStreamToken.NAME)
        val name = readQuoted()
        stack[stackSize - 1] = SCOPE_DANGLING_NAME
        return name
    }

    fun nextString(): String = when (peek()) {
        JsonStreamToken.STRING -> {
            peeked = null
            readQuoted()
        }
        JsonStreamToken.NUMBER -> {
            peeked = null
            readLiteral()
        }
        else -> syntaxError("期望字符串，实际 ${peek()}")
    }

    fun nextBoolean(): Boolean {
        expect(JsonStreamToken.BOOLEAN)
        return when (val literal = readLiteral()) {
            "true" -> true
            "false" -> false
            else -> syntaxError("非法布尔值 $literal")
        }
    }

    fun nextNull() {
        expect(JsonStreamToken.NULL)
        val literal = readLiteral()
        if (literal != "null") syntaxError("非法 null 字面量 $literal")
    }

    fun nextLong(): Long {
        val raw = numberText()
        raw.toLongOrNull()?.let { return it }
        val asDouble = raw.toDoubleOrNull() ?: throw NumberFormatException("期望整数，实际 $raw")
        val asLong = asDouble.toLong()
        if (asLong.toDouble() != asDouble) throw NumberFormatException("期望整数，实际 $raw")
        return asLong
    }

    fun nextInt(): Int {
        val value = nextLong()
        if (value < Int.MIN_VALUE || value > Int.MAX_VALUE) throw NumberFormatException("超出 Int 范围: $value")
        return value.toInt()
    }

    fun nextDouble(): Double {
        val raw = numberText()
        return raw.toDoubleOrNull() ?: throw NumberFormatException("期望数字，实际 $raw")
    }

    /** 跳过当前值（含整个对象/数组）；字符串只扫不建，超大 base64 也不占堆。位于键名处时只跳过键名。 */
    fun skipValue() {
        when (peek()) {
            JsonStreamToken.BEGIN_OBJECT -> {
                beginObject()
                while (hasNext()) {
                    nextName()
                    skipValue()
                }
                endObject()
            }
            JsonStreamToken.BEGIN_ARRAY -> {
                beginArray()
                while (hasNext()) skipValue()
                endArray()
            }
            JsonStreamToken.NAME -> nextName()
            JsonStreamToken.STRING -> {
                peeked = null
                skipQuoted()
            }
            JsonStreamToken.NUMBER, JsonStreamToken.BOOLEAN, JsonStreamToken.NULL -> {
                peeked = null
                readLiteral()
            }
            else -> syntaxError("此处无可跳过的值: ${peek()}")
        }
    }

    override fun close() {
        peeked = null
        stack[0] = SCOPE_CLOSED
        stackSize = 1
        input.close()
    }

    internal fun nextNumberLiteral(): String {
        expect(JsonStreamToken.NUMBER)
        return readLiteral()
    }

    private fun numberText(): String = when (peek()) {
        JsonStreamToken.NUMBER -> {
            peeked = null
            readLiteral()
        }
        JsonStreamToken.STRING -> {
            peeked = null
            readQuoted().trim()
        }
        else -> syntaxError("期望数字，实际 ${peek()}")
    }

    private fun expect(token: JsonStreamToken) {
        val actual = peek()
        if (actual != token) syntaxError("期望 $token，实际 $actual")
        peeked = null
    }

    private fun push(scope: Int) {
        if (stackSize == stack.size) stack = stack.copyOf(stackSize * 2)
        stack[stackSize++] = scope
    }

    private fun peekValue(): JsonStreamToken = when (val c = peekNonWhitespace()) {
        '"'.code -> {
            pos++
            JsonStreamToken.STRING
        }
        '{'.code -> {
            pos++
            JsonStreamToken.BEGIN_OBJECT
        }
        '['.code -> {
            pos++
            JsonStreamToken.BEGIN_ARRAY
        }
        't'.code, 'f'.code -> JsonStreamToken.BOOLEAN
        'n'.code -> JsonStreamToken.NULL
        EOF -> syntaxError("文档意外结束")
        else -> {
            if (c == '-'.code || (c >= '0'.code && c <= '9'.code)) JsonStreamToken.NUMBER
            else syntaxError("非法字符 '${c.toChar()}'")
        }
    }

    /** 跳过空白，返回下一个字符（不消费）；文件尾返回 [EOF]。 */
    private fun peekNonWhitespace(): Int {
        while (true) {
            if (pos == limit && !fill()) return EOF
            val c = buffer[pos]
            if (c == ' ' || c == '\n' || c == '\r' || c == '\t') {
                pos++
            } else {
                return c.code
            }
        }
    }

    private fun fill(): Boolean {
        consumedBeforeBuffer += limit
        pos = 0
        limit = 0
        while (true) {
            val n = input.read(buffer, 0, buffer.size)
            if (n == -1) return false
            if (n > 0) {
                limit = n
                return true
            }
        }
    }

    private fun nextChar(): Char {
        if (pos == limit && !fill()) syntaxError("字符串未闭合")
        return buffer[pos++]
    }

    private fun readQuoted(): String {
        val sb = StringBuilder()
        while (true) {
            var start = pos
            while (pos < limit) {
                val c = buffer[pos]
                if (c == '"') {
                    sb.append(buffer, start, pos - start)
                    pos++
                    return sb.toString()
                }
                if (c == '\\') {
                    sb.append(buffer, start, pos - start)
                    pos++
                    sb.append(readEscape())
                    start = pos
                    continue
                }
                pos++
            }
            sb.append(buffer, start, pos - start)
            if (!fill()) syntaxError("字符串未闭合")
        }
    }

    private fun skipQuoted() {
        while (true) {
            while (pos < limit) {
                val c = buffer[pos++]
                if (c == '"') return
                if (c == '\\') readEscape()
            }
            if (!fill()) syntaxError("字符串未闭合")
        }
    }

    private fun readEscape(): Char = when (val c = nextChar()) {
        '"', '\\', '/' -> c
        'b' -> '\b'
        'f' -> '\u000C'
        'n' -> '\n'
        'r' -> '\r'
        't' -> '\t'
        'u' -> {
            var value = 0
            repeat(4) {
                val h = nextChar()
                val digit = Character.digit(h, 16)
                if (digit < 0) syntaxError("非法 \\u 转义")
                value = (value shl 4) or digit
            }
            value.toChar()
        }
        else -> syntaxError("非法转义 \\$c")
    }

    private fun readLiteral(): String {
        val sb = StringBuilder()
        while (true) {
            if (pos == limit && !fill()) return sb.toString()
            val c = buffer[pos]
            if (c == ',' || c == ']' || c == '}' || c == ':' || c == ' ' || c == '\n' || c == '\r' || c == '\t') {
                return sb.toString()
            }
            sb.append(c)
            pos++
        }
    }

    private fun syntaxError(message: String): Nothing =
        throw JsonStreamSyntaxException("$message（偏移 ${consumedBeforeBuffer + pos}）")

    private companion object {
        const val EOF = -1
        const val SCOPE_EMPTY_ARRAY = 1
        const val SCOPE_NONEMPTY_ARRAY = 2
        const val SCOPE_EMPTY_OBJECT = 3
        const val SCOPE_DANGLING_NAME = 4
        const val SCOPE_NONEMPTY_OBJECT = 5
        const val SCOPE_EMPTY_DOCUMENT = 6
        const val SCOPE_NONEMPTY_DOCUMENT = 7
        const val SCOPE_CLOSED = 8
    }
}
