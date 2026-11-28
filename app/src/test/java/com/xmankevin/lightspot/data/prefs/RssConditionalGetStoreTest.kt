package com.xmankevin.lightspot.data.prefs

import com.xmankevin.lightspot.data.source.RssConditionalValidators
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

class RssConditionalGetStoreTest {

    @Test
    fun putGetRemove_roundTrip() {
        val dir = File.createTempFile("rss-cond", "").apply { delete(); mkdirs() }
        val store = RssConditionalGetStore(dir)
        val url = "https://www.ithome.com/rss/"
        assertNull(store.get(url))
        store.put(url, RssConditionalValidators(etag = "\"v1\"", lastModified = "Wed, 01 Jan 2026 00:00:00 GMT"))
        val loaded = RssConditionalGetStore(dir).get(url)
        assertEquals("\"v1\"", loaded?.etag)
        assertEquals("Wed, 01 Jan 2026 00:00:00 GMT", loaded?.lastModified)
        store.remove(url)
        assertNull(RssConditionalGetStore(dir).get(url))
    }
}
