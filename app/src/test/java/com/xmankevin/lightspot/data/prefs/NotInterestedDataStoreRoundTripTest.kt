package com.xmankevin.lightspot.data.prefs

import com.xmankevin.lightspot.data.prefs.sql.ListSqlStore
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class NotInterestedDataStoreRoundTripTest {

    private val store = NotInterestedDataStore(ApplicationProvider.getApplicationContext(), ListSqlStore(ApplicationProvider.getApplicationContext()))
    private val fallbackMillis = 1_700_000_000_000L

    @Test
    fun parseSingleEntry_linkOnly_usesLegacyDefaultAndFallbackMillis() {
        val entry = store.parseSingleEntry("https://example.com/a", fallbackMillis)
        assertEquals(
            NotInterestedEntry(
                link = "https://example.com/a",
                markedAtMillis = fallbackMillis,
                reasonTypes = NotInterestedReasonType.LEGACY_DEFAULT,
                note = "",
            ),
            entry,
        )
    }

    @Test
    fun parseSingleEntry_linkAndTimestamp_usesLegacyDefault() {
        val ts = 1_700_000_111_000L
        val entry = store.parseSingleEntry("https://example.com/b\u0001$ts", fallbackMillis)
        assertEquals(
            NotInterestedEntry(
                link = "https://example.com/b",
                markedAtMillis = ts,
                reasonTypes = NotInterestedReasonType.LEGACY_DEFAULT,
                note = "",
            ),
            entry,
        )
    }

    @Test
    fun parseSingleEntry_newFormatWithTypesAndNote() {
        val raw = buildString {
            append("https://example.com/c")
            append('\u0001')
            append("1700000222000")
            append('\u0001')
            append("TOPIC,FORMAT")
            append('\u0001')
            append("营销软文太多")
        }
        val entry = store.parseSingleEntry(raw, fallbackMillis)
        assertEquals(
            NotInterestedEntry(
                link = "https://example.com/c",
                markedAtMillis = 1_700_000_222_000L,
                reasonTypes = setOf(NotInterestedReasonType.TOPIC, NotInterestedReasonType.FORMAT),
                note = "营销软文太多",
            ),
            entry,
        )
    }

    @Test
    fun parseSingleEntry_noteWithSeparator_joinsRemainingParts() {
        val raw = "https://example.com/d\u00011700000333000\u0001CONTENT\u0001part1\u0001part2"
        val entry = store.parseSingleEntry(raw, fallbackMillis)
        assertEquals("part1\u0001part2", entry!!.note)
    }

    @Test
    fun parseSingleEntry_blank_returnsNull() {
        assertNull(store.parseSingleEntry("   ", fallbackMillis))
    }

    @Test
    fun serializeEntries_roundTripPreservesMetadata() {
        val original = mapOf(
            "https://example.com/old" to NotInterestedEntry(
                link = "https://example.com/old",
                markedAtMillis = 1_700_000_000_000L,
                reasonTypes = NotInterestedReasonType.LEGACY_DEFAULT,
                note = "",
            ),
            "https://example.com/new" to NotInterestedEntry(
                link = "https://example.com/new",
                markedAtMillis = 1_700_000_100_000L,
                reasonTypes = setOf(
                    NotInterestedReasonType.CONTENT,
                    NotInterestedReasonType.SUBJECT,
                ),
                note = "不想看该作者",
            ),
        )
        val serialized = store.serializeEntries(original)
        val parsed = store.parseEntries(serialized)
        assertEquals(original, parsed)
    }

    @Test
    fun serializeEntries_sanitizesNoteSeparator() {
        val entry = NotInterestedEntry(
            link = "https://example.com/e",
            markedAtMillis = 1L,
            reasonTypes = setOf(NotInterestedReasonType.CONTENT),
            note = "a\u0001b",
        )
        val raw = store.serializeEntries(mapOf(entry.link to entry)).single()
        assertEquals("a b", store.parseSingleEntry(raw, fallbackMillis)!!.note)
    }

    @Test
    fun parseEntries_mixedLegacyAndNewFormats() {
        val legacyTs = 1_700_000_000_000L
        val typedTs = 1_700_000_000_001L
        val raw = setOf(
            "https://legacy-only.com",
            "https://legacy-ts.com\u0001$legacyTs",
            "https://typed.com\u0001$typedTs\u0001TOPIC,CONTENT\u0001备注",
        )
        val parsed = store.parseEntries(raw)
        assertEquals(3, parsed.size)
        assertEquals(NotInterestedReasonType.LEGACY_DEFAULT, parsed["https://legacy-only.com"]!!.reasonTypes)
        assertEquals(legacyTs, parsed["https://legacy-ts.com"]!!.markedAtMillis)
        assertEquals(setOf(NotInterestedReasonType.TOPIC, NotInterestedReasonType.CONTENT), parsed["https://typed.com"]!!.reasonTypes)
        assertEquals("备注", parsed["https://typed.com"]!!.note)
    }
}
