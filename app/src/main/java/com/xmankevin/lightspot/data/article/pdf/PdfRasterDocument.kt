package com.xmankevin.lightspot.data.article.pdf

import java.io.OutputStream
import java.util.zip.Deflater
import java.util.zip.DeflaterOutputStream
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * 单向写出 PDF 1.4。平台 PdfDocument 会记录所有页面的绘制指令，直到 writeTo 才能释放图像；
 * 此处每页只写一个无损 RGB 图像，长度对象后置，内存只留下交叉引用偏移与源页号。
 * 文件中不插入任何来自文档的字符串。流的关闭与文件发布由外层负责。
 */
internal class PdfRasterPageStore(
    output: OutputStream,
    private val onPageWritten: (width: Int, height: Int) -> Unit = { _, _ -> },
) {
    private val sink = object : OutputStream() {
        var position = 0L

        override fun write(b: Int) {
            output.write(b)
            position++
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            output.write(b, off, len)
            position += len
        }
    }
    private val offsets = mutableListOf(0L, 0L, 0L)
    private val sources = mutableListOf<Int>()

    init {
        ascii("%PDF-1.4\n")
        sink.write(byteArrayOf(37, -1, -1, -1, -1, 10))
        begin(1)
        ascii("<< /Type /Catalog /Pages 2 0 R >>\nendobj\n")
    }

    suspend fun appendPage(
        sourcePage: Int,
        width: Int,
        height: Int,
        pixelWidth: Int,
        pixelHeight: Int,
        readRow: (Int, IntArray) -> Unit,
    ) {
        val context = currentCoroutineContext()
        context.ensureActive()
        val page = offsets.size
        begin(page)
        ascii("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 $width $height] " +
            "/Resources << /XObject << /Im ${page + 2} 0 R >> >> /Contents ${page + 1} 0 R >>\nendobj\n")
        val commands = "q\n$width 0 0 $height 0 0 cm\n/Im Do\nQ\n"
        begin(page + 1)
        ascii("<< /Length ${commands.length} >>\nstream\n${commands}endstream\nendobj\n")
        begin(page + 2)
        ascii("<< /Type /XObject /Subtype /Image /Width $pixelWidth /Height $pixelHeight " +
            "/ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /FlateDecode " +
            "/Length ${page + 3} 0 R >>\nstream\n")
        val start = sink.position
        val pixels = IntArray(pixelWidth)
        val rgb = ByteArray(pixelWidth * 3)
        val deflater = Deflater(Deflater.BEST_SPEED)
        try {
            val compressed = DeflaterOutputStream(sink, deflater, 32 * 1024)
            repeat(pixelHeight) { y ->
                if (y % 32 == 0) context.ensureActive()
                readRow(y, pixels)
                var i = 0
                for (color in pixels) {
                    rgb[i++] = (color ushr 16).toByte()
                    rgb[i++] = (color ushr 8).toByte()
                    rgb[i++] = color.toByte()
                }
                compressed.write(rgb)
            }
            context.ensureActive()
            compressed.finish()
        } finally {
            deflater.end()
        }
        val length = sink.position - start
        ascii("\nendstream\nendobj\n")
        begin(page + 3)
        ascii("$length\nendobj\n")
        sources.add(sourcePage)
        onPageWritten(width, height)
    }

    fun finish(): List<Int> {
        check(sources.isNotEmpty())
        begin(2)
        ascii("<< /Type /Pages /Count ${sources.size} /Kids [")
        for (page in 3 until offsets.size step 4) ascii("$page 0 R ")
        ascii("] >>\nendobj\n")
        val xref = sink.position
        check(xref < 10_000_000_000L) { "PDF exceeds classic xref limit" }
        ascii("xref\n0 ${offsets.size}\n0000000000 65535 f \n")
        for (i in 1 until offsets.size) ascii("${offsets[i].toString().padStart(10, '0')} 00000 n \n")
        ascii("trailer\n<< /Size ${offsets.size} /Root 1 0 R >>\nstartxref\n$xref\n%%EOF\n")
        return sources
    }

    private fun begin(id: Int) {
        if (id == offsets.size) offsets.add(sink.position) else offsets[id] = sink.position
        ascii("$id 0 obj\n")
    }

    private fun ascii(text: String) = sink.write(text.toByteArray(Charsets.US_ASCII))
}
