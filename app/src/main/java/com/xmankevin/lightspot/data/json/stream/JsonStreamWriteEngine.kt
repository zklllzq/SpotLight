package com.xmankevin.lightspot.data.json.stream

import java.io.Closeable
import java.io.Flushable
import java.io.Writer

/**
 * 流式 JSON 写出，直接写入底层 [Writer]（自身不缓冲）。
 * [jsonValue] 写原始片段：传空串时只落 `"key":`，调用方随后可向同一 [Writer] 流式写入大值（如 base64）。
 */
class JsonStreamWriteEngine(private val out: Writer) : Closeable, Flushable {

    /** false 时 `name(..).nullValue()` 整个键值对都不写。 */
    var serializeNulls: Boolean = true

    private var stack = IntArray(32)
    private var stackSize = 0
    private var deferredName: String? = null

    init {
        push(SCOPE_EMPTY_DOCUMENT)
    }

    fun beginObject(): JsonStreamWriteEngine = open(SCOPE_EMPTY_OBJECT, '{')

    fun endObject(): JsonStreamWriteEngine = close(SCOPE_EMPTY_OBJECT, SCOPE_NONEMPTY_OBJECT, '}')

    fun beginArray(): JsonStreamWriteEngine = open(SCOPE_EMPTY_ARRAY, '[')

    fun endArray(): JsonStreamWriteEngine = close(SCOPE_EMPTY_ARRAY, SCOPE_NONEMPTY_ARRAY, ']')

    fun name(name: String): JsonStreamWriteEngine {
        check(deferredName == null) { "上一个键 $deferredName 还没写值" }
        val top = stack[stackSize - 1]
        check(top == SCOPE_EMPTY_OBJECT || top == SCOPE_NONEMPTY_OBJECT) { "键只能写在对象内" }
        deferredName = name
        return this
    }

    fun value(value: String?): JsonStreamWriteEngine {
        if (value == null) return nullValue()
        writeDeferredName()
        beforeValue()
        writeQuoted(value)
        return this
    }

    fun value(value: Boolean): JsonStreamWriteEngine = raw(if (value) "true" else "false")

    fun value(value: Boolean?): JsonStreamWriteEngine = if (value == null) nullValue() else value(value)

    fun value(value: Long): JsonStreamWriteEngine = raw(value.toString())

    fun value(value: Double): JsonStreamWriteEngine = raw(value.toString())

    fun value(value: Number?): JsonStreamWriteEngine {
        if (value == null) return nullValue()
        return raw(value.toString())
    }

    fun nullValue(): JsonStreamWriteEngine {
        if (deferredName != null) {
            if (!serializeNulls) {
                deferredName = null
                return this
            }
            writeDeferredName()
        }
        beforeValue()
        out.write("null")
        return this
    }

    fun jsonValue(raw: String): JsonStreamWriteEngine = raw(raw)

    override fun flush() {
        out.flush()
    }

    override fun close() {
        out.close()
    }

    private fun raw(text: String): JsonStreamWriteEngine {
        writeDeferredName()
        beforeValue()
        out.write(text)
        return this
    }

    private fun open(scope: Int, bracket: Char): JsonStreamWriteEngine {
        writeDeferredName()
        beforeValue()
        push(scope)
        out.write(bracket.code)
        return this
    }

    private fun close(empty: Int, nonEmpty: Int, bracket: Char): JsonStreamWriteEngine {
        val top = stack[stackSize - 1]
        check(top == empty || top == nonEmpty) { "括号不匹配" }
        check(deferredName == null) { "键 $deferredName 还没写值" }
        stackSize--
        out.write(bracket.code)
        return this
    }

    private fun push(scope: Int) {
        if (stackSize == stack.size) stack = stack.copyOf(stackSize * 2)
        stack[stackSize++] = scope
    }

    private fun writeDeferredName() {
        val name = deferredName ?: return
        if (stack[stackSize - 1] == SCOPE_NONEMPTY_OBJECT) out.write(','.code)
        stack[stackSize - 1] = SCOPE_DANGLING_NAME
        writeQuoted(name)
        deferredName = null
    }

    private fun beforeValue() {
        when (stack[stackSize - 1]) {
            SCOPE_EMPTY_DOCUMENT -> stack[stackSize - 1] = SCOPE_NONEMPTY_DOCUMENT
            SCOPE_NONEMPTY_DOCUMENT -> throw IllegalStateException("JSON 文档只能有一个顶层值")
            SCOPE_EMPTY_ARRAY -> stack[stackSize - 1] = SCOPE_NONEMPTY_ARRAY
            SCOPE_NONEMPTY_ARRAY -> out.write(','.code)
            SCOPE_DANGLING_NAME -> {
                out.write(':'.code)
                stack[stackSize - 1] = SCOPE_NONEMPTY_OBJECT
            }
            else -> throw IllegalStateException("对象内写值前须先写键")
        }
    }

    private fun writeQuoted(value: String) {
        out.write('"'.code)
        var last = 0
        val length = value.length
        for (i in 0 until length) {
            val c = value[i]
            val replacement: String = when {
                c == '"' -> "\\\""
                c == '\\' -> "\\\\"
                c == '\n' -> "\\n"
                c == '\r' -> "\\r"
                c == '\t' -> "\\t"
                c == '\b' -> "\\b"
                c == '\u000C' -> "\\f"
                c < ' ' -> "\\u%04x".format(c.code)
                c == '\u2028' -> "\\u2028"
                c == '\u2029' -> "\\u2029"
                else -> continue
            }
            if (last < i) out.write(value, last, i - last)
            out.write(replacement)
            last = i + 1
        }
        if (last < length) out.write(value, last, length - last)
        out.write('"'.code)
    }

    private companion object {
        const val SCOPE_EMPTY_ARRAY = 1
        const val SCOPE_NONEMPTY_ARRAY = 2
        const val SCOPE_EMPTY_OBJECT = 3
        const val SCOPE_DANGLING_NAME = 4
        const val SCOPE_NONEMPTY_OBJECT = 5
        const val SCOPE_EMPTY_DOCUMENT = 6
        const val SCOPE_NONEMPTY_DOCUMENT = 7
    }
}
