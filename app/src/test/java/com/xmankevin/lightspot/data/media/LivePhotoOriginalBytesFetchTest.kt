package com.xmankevin.lightspot.data.media

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LivePhotoOriginalBytesFetchTest {

    @Test
    fun buildHttpRequest_includes_referer_and_user_agent() {
        val request = LivePhotoOriginalBytes.buildHttpRequest(
            url = "https://cdn.example.com/photo.heic",
            preferredReferer = "https://www.example.com/article/1",
        )
        assertEquals("https://cdn.example.com/photo.heic", request.url.toString())
        assertNotNull(request.header("User-Agent"))
        assertEquals("https://www.example.com/article/1", request.header("Referer"))
    }

    @Test
    fun source_declares_fetchUrl_okhttp_pull() {
        val root = File("").absoluteFile
        val src = root.walkTopDown()
            .first { it.name == "LivePhotoOriginalBytes.kt" && it.readCode().hasCode("object LivePhotoOriginalBytes") }
            .readCode()
        assertTrue(src.hasCode("fetchUrl"))
        assertTrue(src.hasCode("fetchDirectHttp"))
        assertTrue(src.hasCode("LoadRequest"))
    }
}
