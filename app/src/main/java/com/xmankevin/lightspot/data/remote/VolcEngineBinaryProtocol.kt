package com.xmankevin.lightspot.data.remote

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * 火山引擎播客 WebSocket 二进制协议（与官方 Java SDK volcengine_podcasts_demo 一致）。
 * 协议：4 字节头 (version|headerSize, type|flag, serialization|compression, padding)，
 * 随后按 flag 与 event 解析 event/sessionId/connectId/errorCode/payload，多字节整数为大端序。
 */
internal object VolcEngineBinaryProtocol {
    // 协议头
    private const val VERSION = 1
    private const val HEADER_SIZE_UNITS = 1  // 4 bytes
    private const val MSG_TYPE_FULL_CLIENT_REQUEST = 1
    private const val MSG_TYPE_FULL_SERVER_RESPONSE = 9
    private const val MSG_TYPE_AUDIO_ONLY_SERVER = 11
    private const val MSG_TYPE_ERROR = 15
    private const val FLAG_WITH_EVENT = 4
    private const val SERIALIZATION_JSON = 1

    // 事件码（与 SDK EventType 一致）
    const val EVENT_START_CONNECTION = 1
    const val EVENT_FINISH_CONNECTION = 2
    const val EVENT_START_SESSION = 100
    const val EVENT_FINISH_SESSION = 102
    const val EVENT_CONNECTION_STARTED = 50
    const val EVENT_SESSION_FINISHED = 152
    const val EVENT_PODCAST_ROUND_START = 360
    const val EVENT_PODCAST_ROUND_RESPONSE = 361
    const val EVENT_PODCAST_ROUND_END = 362
    const val EVENT_PODCAST_END = 363

    /**
     * 组包：客户端上行消息（StartConnection / StartSession / FinishSession）。
     * @param event 事件码
     * @param sessionId 可为 null（StartConnection/FinishConnection 无 sessionId 时传 null；StartSession/FinishSession 传 UUID）
     * @param payload 可为空，如 "{}" 的 UTF-8 字节
     */
    fun marshalClientMessage(event: Int, sessionId: String?, payload: ByteArray): ByteArray {
        val sessionIdBytes = sessionId?.toByteArray(Charsets.UTF_8) ?: byteArrayOf()
        val payloadLen = payload.size
        val size = 4 /* header */ + 4 /* event */ +
            (if (sessionIdBytes.isNotEmpty()) 4 + sessionIdBytes.size else 0) +
            (if (payloadLen > 0) 4 + payloadLen else 0)
        val buf = ByteBuffer.allocate(size).order(ByteOrder.BIG_ENDIAN)
        buf.put(((VERSION and 0x0F) shl 4 or (HEADER_SIZE_UNITS and 0x0F)).toByte())
        buf.put(((MSG_TYPE_FULL_CLIENT_REQUEST and 0x0F) shl 4 or (FLAG_WITH_EVENT and 0x0F)).toByte())
        buf.put(((SERIALIZATION_JSON and 0x0F) shl 4 or 0).toByte())
        buf.put(0)
        buf.putInt(event)
        if (sessionIdBytes.isNotEmpty()) {
            buf.putInt(sessionIdBytes.size)
            buf.put(sessionIdBytes)
        }
        if (payloadLen > 0) {
            buf.putInt(payloadLen)
            buf.put(payload)
        }
        return buf.array()
    }

    /**
     * 解包：服务端下行二进制消息。
     * @return ParsedMsg 或 null（解析失败时）
     */
    fun unmarshalServerMessage(data: ByteArray): ParsedMsg? {
        if (data.size < 4) return null
        val type = ((data[1].toInt() and 0xFF) shr 4) and 0x0F
        val flag = (data[1].toInt() and 0xFF) and 0x0F
        val headerSizeUnits = data[0].toInt() and 0x0F
        val headerSizeBytes = 4 * headerSizeUnits
        var pos = headerSizeBytes
        if (pos > data.size) return null
        var event = 0
        if (flag == FLAG_WITH_EVENT) {
            if (pos + 4 > data.size) return null
            event = ((data[pos].toInt() and 0xFF) shl 24) or
                ((data[pos + 1].toInt() and 0xFF) shl 16) or
                ((data[pos + 2].toInt() and 0xFF) shl 8) or
                (data[pos + 3].toInt() and 0xFF)
            pos += 4
        }
        val connectionEvents = setOf(EVENT_START_CONNECTION, EVENT_FINISH_CONNECTION, EVENT_CONNECTION_STARTED, 51 /* CONNECTION_FAILED */, 52 /* CONNECTION_FINISHED */)
        if (type != MSG_TYPE_ERROR && event !in connectionEvents) {
            if (pos + 4 <= data.size) {
                val sessionIdLen = readBeInt(data, pos)
                pos += 4
                if (sessionIdLen > 0 && pos + sessionIdLen <= data.size) pos += sessionIdLen
            }
        }
        if (event == EVENT_CONNECTION_STARTED || event == 51 || event == 52) {
            if (pos + 4 <= data.size) {
                val connectIdLen = readBeInt(data, pos)
                pos += 4
                if (connectIdLen > 0 && pos + connectIdLen <= data.size) pos += connectIdLen
            }
        }
        if (type == MSG_TYPE_ERROR && pos + 4 <= data.size) pos += 4
        var payload = byteArrayOf()
        if (pos + 4 <= data.size) {
            val payloadLen = readBeInt(data, pos)
            pos += 4
            if (payloadLen > 0 && pos + payloadLen <= data.size) {
                payload = data.copyOfRange(pos, pos + payloadLen)
            }
        }
        return ParsedMsg(type = type, event = event, payload = payload)
    }

    private fun readBeInt(arr: ByteArray, offset: Int): Int {
        return ((arr[offset].toInt() and 0xFF) shl 24) or
            ((arr[offset + 1].toInt() and 0xFF) shl 16) or
            ((arr[offset + 2].toInt() and 0xFF) shl 8) or
            (arr[offset + 3].toInt() and 0xFF)
    }

    data class ParsedMsg(val type: Int, val event: Int, val payload: ByteArray)
}
