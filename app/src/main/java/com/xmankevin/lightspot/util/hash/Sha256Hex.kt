package com.xmankevin.lightspot.util.hash

import java.security.MessageDigest

private val sha256 = ThreadLocal.withInitial { MessageDigest.getInstance("SHA-256") }
private val HEX_DIGITS = "0123456789abcdef".toCharArray()

/** 落盘的指纹与文件名都用这份结果，必须与旧写法 `joinToString("") { "%02x".format(it) }` 逐字相同。 */
fun sha256Hex(text: String): String = sha256Hex(text.toByteArray(Charsets.UTF_8))

fun sha256Hex(bytes: ByteArray): String {
    val md = sha256.get() ?: MessageDigest.getInstance("SHA-256")
    md.reset()
    return md.digest(bytes).toLowerHex()
}

fun ByteArray.toLowerHex(): String {
    val out = CharArray(size * 2)
    for (i in indices) {
        val v = this[i].toInt() and 0xff
        out[i * 2] = HEX_DIGITS[v ushr 4]
        out[i * 2 + 1] = HEX_DIGITS[v and 0x0f]
    }
    return String(out)
}
