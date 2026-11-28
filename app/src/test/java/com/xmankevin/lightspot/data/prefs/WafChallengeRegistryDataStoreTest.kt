package com.xmankevin.lightspot.data.prefs

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class WafChallengeRegistryDataStoreTest {

    private fun store(): WafChallengeRegistryDataStore =
        WafChallengeRegistryDataStore(ApplicationProvider.getApplicationContext<Context>())

    @Test
    fun legacyFlatHostToEpochJson_decodesAsEntries() {
        val decoded = store().decode("""{"host":1712345678901}""")
        assertEquals(mapOf("host" to 1712345678901L), decoded)
    }

    @Test
    fun corruptJson_fallsBackToEmptyWithoutThrowing() {
        assertEquals(emptyMap<String, Long>(), store().decode("{not-json"))
        assertEquals(emptyMap<String, Long>(), store().decode(""))
        assertEquals(emptyMap<String, Long>(), store().decode(null))
    }

    @Test
    fun readEntries_dropsBlankHostAndNegativeTimestamp() = runBlocking {
        val store = store()
        store.writeEntries(
            mapOf(
                "" to 1L,
                "   " to 2L,
                "neg.example" to -5L,
                "ok.example" to 1712345678901L,
            ),
        )
        assertEquals(mapOf("ok.example" to 1712345678901L), store.readEntries())
    }

    @Test
    fun writeThenRead_humanCaptchaHostsRoundTrip() = runBlocking {
        val store = store()
        store.writeHumanCaptchaHosts(setOf("arstechnica.com", "b.example"))
        assertEquals(setOf("arstechnica.com", "b.example"), store.readHumanCaptchaHosts())
    }

    @Test
    fun writeThenRead_roundTripsSortedEntries() = runBlocking {
        val store = store()
        store.writeEntries(mapOf("b.example" to 2L, "a.example" to 1L))
        assertEquals(listOf("a.example", "b.example"), store.readEntries().keys.toList())
        assertEquals(1L, store.readEntries()["a.example"])
    }

    @Test
    fun sanitizeEntries_isPureAndOrderPreserving() {
        val out = WafChallengeRegistryDataStore.sanitizeEntries(
            linkedMapOf("z" to 3L, "" to 1L, "y" to -1L, "x" to 0L),
        )
        assertEquals(listOf("z", "x"), out.keys.toList())
    }
}
