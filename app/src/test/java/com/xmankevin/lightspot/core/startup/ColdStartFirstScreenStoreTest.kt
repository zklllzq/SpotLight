package com.xmankevin.lightspot.core.startup

import com.xmankevin.lightspot.data.insight.triage.HomeFeedListMode
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.InboxTriageHeapMember
import com.xmankevin.lightspot.data.prefs.InboxTriageHeapRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ColdStartFirstScreenStoreTest {

    @Test
    fun firstScreenSlice_keepsGroupOrderAndLimit() {
        val items = (1..6).map { n ->
            FeedItem("t$n", "https://l/$n", "", "2026-01-0$n", "s")
        }
        val boot = ColdStartFeedBootstrap(
            items = items,
            sections = listOf(
                "今天" to items.take(4),
                "更早" to items.drop(4),
            ) to listOf("今天", "更早"),
            formattedTitles = items.associate { it.link to it.title },
        )
        val slice = boot.firstScreenSlice(3)
        assertEquals(3, slice.items.size)
        assertEquals(listOf("https://l/1", "https://l/2", "https://l/3"), slice.items.map { it.link })
        assertEquals(listOf("今天"), slice.sections?.second)
        assertEquals(3, slice.formattedTitles.size)
    }

    @Test
    fun firstScreenSlice_pinsAnomalyEvidenceOutsideDateGroups() {
        val items = (1..6).map { n ->
            FeedItem("t$n", "https://l/$n", "", "2026-01-0$n", "s")
        }
        val boot = ColdStartFeedBootstrap(
            items = items,
            sections = listOf(
                "今天" to items.take(4),
                "更早" to items.drop(4),
            ) to listOf("今天", "更早"),
            formattedTitles = items.associate { it.link to it.title },
        )
        val slice = boot.firstScreenSlice(3).withPinnedItems(listOf(items.last()))
        assertEquals(
            listOf("https://l/6", "https://l/1", "https://l/2", "https://l/3"),
            slice.items.map { it.link },
        )
        assertEquals(listOf("今天"), slice.sections?.second)
        assertEquals(3, slice.formattedTitles.size)
        assertFalse(slice.formattedTitles.containsKey("https://l/6"))
        val withSidecar = slice.withHeapSidecarTitles(mapOf("https://l/6" to "t6 DCS"))
        assertEquals("t6 DCS", withSidecar.formattedTitles["https://l/6"])
        assertEquals(4, withSidecar.formattedTitles.size)
    }

    @Test
    fun store_roundTripPreservesGroups() {
        val dir = File.createTempFile("csfs", "dir").apply {
            delete()
            mkdirs()
        }
        val items = listOf(
            FeedItem(
                "a",
                "https://a",
                "正文摘要",
                "2026-01-01",
                "s",
                imageUrl = "https://img/a.jpg",
                imageUrls = listOf("https://img/a.jpg", "https://img/a-2.jpg"),
                descriptionHtml = "<p>heavy</p>",
            ),
            FeedItem("b", "https://b", "", "2026-01-02", "s"),
        )
        val slice = ColdStartFeedBootstrap(
            items = items,
            sections = listOf("今天" to items) to listOf("今天"),
            formattedTitles = mapOf("https://a" to "A"),
        )
        val store = ColdStartFirstScreenStore(filesDirProvider = { dir })
        store.write(slice, fullSignature = "sig")
        val read = store.read()
        assertEquals(listOf("https://a", "https://b"), read?.items?.map { it.link })
        assertEquals("今天", read?.sections?.second?.single())
        assertEquals("A", read?.formattedTitles?.get("https://a"))
        assertEquals("", read?.items?.first()?.description)
        assertEquals(null, read?.items?.first()?.descriptionHtml)
        assertEquals("https://img/a.jpg", read?.items?.first()?.imageUrl)
        assertEquals(emptyList<String>(), read?.items?.first()?.imageUrls)
        dir.deleteRecursively()
    }

    @Test
    fun store_roundTripPreservesPinnedAnomalyEvidence() {
        val dir = File.createTempFile("csfs", "dir").apply {
            delete()
            mkdirs()
        }
        val grouped = listOf(
            FeedItem("a", "https://a", "", "2026-01-01", "s"),
            FeedItem("b", "https://b", "", "2026-01-02", "s"),
        )
        val pinned = FeedItem("pin", "https://pin", "", "2026-01-03", "s")
        val slice = ColdStartFeedBootstrap(
            items = grouped,
            sections = listOf("今天" to grouped) to listOf("今天"),
            formattedTitles = mapOf("https://a" to "A", "https://pin" to "Pin"),
        ).withPinnedItems(listOf(pinned))
        val store = ColdStartFirstScreenStore(filesDirProvider = { dir })
        store.write(slice, fullSignature = "sig")
        val read = store.read()
        assertEquals(listOf("https://pin", "https://a", "https://b"), read?.items?.map { it.link })
        assertEquals(listOf("今天"), read?.sections?.second)
        assertEquals("Pin", read?.formattedTitles?.get("https://pin"))
        dir.deleteRecursively()
    }

    @Test
    fun store_roundTripPreservesInboxLayoutAndItemOrder() {
        val dir = File.createTempFile("csfs", "dir").apply {
            delete()
            mkdirs()
        }
        val items = (1..4).map { n ->
            FeedItem("t$n", "https://l/$n", "", "2026-01-0$n", "s")
        }
        val layout = ColdStartInboxLayout(
            listMode = HomeFeedListMode.AI,
            heapRecords = listOf(
                InboxTriageHeapRecord(
                    heapId = "heap-a",
                    title = "议题A",
                    members = listOf(InboxTriageHeapMember("https://l/4", "NOW")),
                ),
            ),
            anomalyAlerts = emptyList(),
            lastAutoBumpKey = "bump-1",
        )
        val boot = ColdStartFeedBootstrap(
            items = items,
            sections = listOf("今天" to items.take(3), "更早" to items.drop(3)) to listOf("今天", "更早"),
            formattedTitles = items.associate { it.link to it.title },
        )
        val slice = boot.withAiFirstScreen(3, layout)
        assertEquals(listOf("https://l/1", "https://l/2", "https://l/3"), slice.items.map { it.link })
        val memberLinks = slice.inboxLayout?.memberItems?.map { it.link }.orEmpty()
        assertTrue(memberLinks.contains("https://l/4"))
        assertFalse(slice.formattedTitles.containsKey("https://l/4"))
        val withSidecar = slice.withHeapSidecarTitles(mapOf("https://l/4" to "t4 DCS"))
        assertEquals("t4 DCS", withSidecar.formattedTitles["https://l/4"])
        assertEquals(true, slice.inboxLayout?.seated)
        val store = ColdStartFirstScreenStore(filesDirProvider = { dir })
        store.write(slice, fullSignature = "sig")
        val read = store.read()
        assertEquals(slice.items.map { it.link }, read?.items?.map { it.link })
        assertTrue(read?.inboxLayout?.memberItems?.map { it.link }.orEmpty().contains("https://l/4"))
        assertEquals(HomeFeedListMode.AI, read?.inboxLayout?.listMode)
        assertTrue(read?.inboxLayout?.heapRecords.orEmpty().any { it.heapId == "heap-a" })
        assertEquals("bump-1", read?.inboxLayout?.lastAutoBumpKey)
        assertEquals(true, read?.inboxLayout?.seated)
        dir.deleteRecursively()
    }

    @Test
    fun withAiFirstScreen_pinsEveryHeapMemberNotAPeekPrefix() {
        val items = (1..5).map { n ->
            FeedItem("t$n", "https://l/$n", "", "2026-01-0$n", "s")
        }
        val layout = ColdStartInboxLayout(
            listMode = HomeFeedListMode.AI,
            heapRecords = listOf(
                InboxTriageHeapRecord(
                    heapId = "heap-a",
                    title = "议题A",
                    members = listOf(
                        InboxTriageHeapMember("https://l/1", "NOW"),
                        InboxTriageHeapMember("https://l/2", "NOW"),
                    ),
                ),
                InboxTriageHeapRecord(
                    heapId = "heap-b",
                    title = "议题B",
                    members = listOf(InboxTriageHeapMember("https://l/4", "NOW")),
                ),
            ),
            anomalyAlerts = emptyList(),
        )
        val boot = ColdStartFeedBootstrap(
            items = items,
            sections = listOf("今天" to items) to listOf("今天"),
            formattedTitles = items.associate { it.link to it.title },
        )
        val slice = boot.withAiFirstScreen(3, layout)
        assertEquals(listOf("https://l/1", "https://l/2", "https://l/3"), slice.items.map { it.link })
        val memberLinks = slice.inboxLayout?.memberItems?.map { it.link }.orEmpty()
        assertTrue(memberLinks.containsAll(listOf("https://l/1", "https://l/2", "https://l/4")))
        val heapIds = slice.inboxLayout?.heapRecords?.map { it.heapId }.orEmpty()
        assertTrue(heapIds.containsAll(listOf("heap-a", "heap-b")))
        assertEquals(true, slice.inboxLayout?.seated)
        assertFalse(
            slice.copy(persistedFullItemCount = items.size).isIncompletePeekFirstScreen(),
        )
    }

    @Test
    fun withAiFirstScreen_completeLimitKeepsEveryDateItem() {
        val items = (1..5).map { n ->
            FeedItem("t$n", "https://l/$n", "", "2026-01-0$n", "s")
        }
        val layout = ColdStartInboxLayout(
            listMode = HomeFeedListMode.AI,
            heapRecords = listOf(
                InboxTriageHeapRecord(
                    heapId = "heap-a",
                    title = "议题A",
                    members = listOf(
                        InboxTriageHeapMember("https://l/1", "NOW"),
                        InboxTriageHeapMember("https://l/4", "NOW"),
                    ),
                ),
            ),
            anomalyAlerts = emptyList(),
        )
        val boot = ColdStartFeedBootstrap(
            items = items,
            sections = listOf("今天" to items) to listOf("今天"),
            formattedTitles = items.associate { it.link to it.title },
            persistedFullItemCount = items.size,
        )
        val complete = boot.withAiFirstScreen(items.size, layout)
        assertEquals(items.map { it.link }, complete.items.map { it.link })
        assertEquals(false, complete.isIncompletePeekFirstScreen())
        assertEquals(true, complete.inboxLayout?.seated)
    }

    @Test
    fun withHeapSidecarTitles_dropsRawExtraWithoutSidecar() {
        val items = (1..4).map { n ->
            FeedItem("t$n", "https://l/$n", "", "2026-01-0$n", "s")
        }
        val layout = ColdStartInboxLayout(
            listMode = HomeFeedListMode.AI,
            heapRecords = listOf(
                InboxTriageHeapRecord(
                    heapId = "heap-a",
                    title = "议题A",
                    members = listOf(InboxTriageHeapMember("https://l/4", "NOW")),
                ),
            ),
            anomalyAlerts = emptyList(),
        )
        val boot = ColdStartFeedBootstrap(
            items = items,
            sections = listOf("今天" to items.take(3), "更早" to items.drop(3)) to listOf("今天", "更早"),
            formattedTitles = items.associate { it.link to it.title },
        )
        val slice = boot.withAiFirstScreen(3, layout)
        val stuffed = slice.copy(formattedTitles = slice.formattedTitles + ("https://l/4" to "t4"))
        val cleaned = stuffed.withHeapSidecarTitles(emptyMap())
        assertFalse(cleaned.formattedTitles.containsKey("https://l/4"))
        assertEquals("t1", cleaned.formattedTitles["https://l/1"])
        val filled = stuffed.withHeapSidecarTitles(mapOf("https://l/4" to "t4 DCS"))
        assertEquals("t4 DCS", filled.formattedTitles["https://l/4"])
        assertEquals("t1", filled.formattedTitles["https://l/1"])
    }

    @Test
    fun forFirstPaint_slicesOversizedDateGroupsAndKeepsSidecar() {
        val items = (1..5).map { n ->
            FeedItem("t$n", "https://l/$n", "", "2026-01-0$n", "s")
        }
        val layout = ColdStartInboxLayout(
            listMode = HomeFeedListMode.AI,
            heapRecords = listOf(
                InboxTriageHeapRecord(
                    heapId = "heap-a",
                    title = "议题A",
                    members = listOf(InboxTriageHeapMember("https://l/4", "NOW")),
                ),
            ),
            anomalyAlerts = emptyList(),
            memberItems = items,
            seated = true,
        )
        val boot = ColdStartFeedBootstrap(
            items = items,
            sections = listOf("今天" to items) to listOf("今天"),
            formattedTitles = items.associate { it.link to it.title },
            inboxLayout = layout,
            persistedFullItemCount = items.size,
        )
        val paint = boot.forFirstPaint(3)
        assertEquals(listOf("https://l/1", "https://l/2", "https://l/3"), paint.items.map { it.link })
        assertEquals(items.map { it.link }, paint.inboxLayout?.memberItems?.map { it.link })
        assertEquals(true, paint.inboxLayout?.seated)
        assertEquals(3, paint.groupedItemCount())
        assertEquals(items.size, paint.persistedFullItemCount)
        assertFalse(paint.formattedTitles.containsKey("https://l/4"))

        val withDcs = boot.copy(
            formattedTitles = boot.formattedTitles + ("https://l/4" to "t4 DCS"),
        ).forFirstPaint(3)
        assertEquals("t4 DCS", withDcs.formattedTitles["https://l/4"])
        assertEquals("t1", withDcs.formattedTitles["https://l/1"])
    }

    @Test
    fun withRetainedExtraTitles_keepsDcsAndDropsRawRss() {
        val items = (1..4).map { n ->
            FeedItem("t$n", "https://l/$n", "", "2026-01-0$n", "s")
        }
        val layout = ColdStartInboxLayout(
            listMode = HomeFeedListMode.AI,
            heapRecords = listOf(
                InboxTriageHeapRecord(
                    heapId = "heap-a",
                    title = "议题A",
                    members = listOf(InboxTriageHeapMember("https://l/4", "NOW")),
                ),
            ),
            anomalyAlerts = emptyList(),
            memberItems = items,
            seated = true,
        )
        val sliced = ColdStartFeedBootstrap(
            items = items.take(3),
            sections = listOf("今天" to items.take(3)) to listOf("今天"),
            formattedTitles = items.take(3).associate { it.link to it.title },
            inboxLayout = layout,
        )
        val restored = sliced.withRetainedExtraTitles(
            mapOf(
                "https://l/1" to "t1",
                "https://l/4" to "t4 DCS",
            ),
        )
        assertEquals("t4 DCS", restored.formattedTitles["https://l/4"])
        val droppedRaw = sliced.copy(
            formattedTitles = sliced.formattedTitles + ("https://l/4" to "t4"),
        ).withoutRawExtraTitles()
        assertFalse(droppedRaw.formattedTitles.containsKey("https://l/4"))
        val ignoredRawLookup = sliced.withRetainedExtraTitles(mapOf("https://l/4" to "t4"))
        assertFalse(ignoredRawLookup.formattedTitles.containsKey("https://l/4"))
    }

    @Test
    fun store_read_migratesLegacyPinItemsIntoSidecar() {
        val dir = File.createTempFile("csfs", "dir").apply {
            delete()
            mkdirs()
        }
        val items = (1..4).map { n ->
            FeedItem("t$n", "https://l/$n", "", "2026-01-0$n", "s")
        }
        val record = ColdStartFirstScreenStore.Record(
            fullSignature = "sig",
            groups = listOf(ColdStartFirstScreenStore.Group("今天", items.take(3))),
            formattedTitles = items.associate { it.link to it.title },
            items = listOf(items[0], items[3], items[1]),
            inboxLayout = ColdStartFirstScreenStore.InboxLayoutRecord(
                listMode = "ai",
                heapRecords = listOf(
                    InboxTriageHeapRecord(
                        heapId = "heap-a",
                        title = "议题A",
                        members = listOf(InboxTriageHeapMember("https://l/4", "NOW")),
                    ),
                ),
            ),
        )
        File(dir, "cold_start_first_screen.json").writeText(
            com.xmankevin.lightspot.data.json.LightSpotJsonEngine.shared.encodeToString(ColdStartFirstScreenStore.Record.serializer(), record),
        )
        val read = ColdStartFirstScreenStore(filesDirProvider = { dir }).read()
        assertEquals(listOf("https://l/1", "https://l/2", "https://l/3"), read?.items?.map { it.link })
        assertEquals(listOf("https://l/4"), read?.inboxLayout?.memberItems?.map { it.link })
        dir.deleteRecursively()
    }

    @Test
    fun trustedHeapRecords_rejectsItemShapedBlob() {
        val members = listOf(InboxTriageHeapMember("https://l/1", "NOW"))
        val huge = (1..241).map { n ->
            InboxTriageHeapRecord(heapId = "h$n", title = "t$n", members = members)
        }
        val layout = ColdStartInboxLayout(
            listMode = HomeFeedListMode.AI,
            heapRecords = huge,
            anomalyAlerts = emptyList(),
        )
        assertEquals(emptyList<InboxTriageHeapRecord>(), layout.trustedHeapRecords())
        assertEquals(241, layout.cleanedHeapRecords().size)
    }

    @Test
    fun mergeStoreMembersIntoSeatedOrder_doesNotAppendOrReorder() {
        val seated = listOf(
            InboxTriageHeapRecord("heap-b", "B", listOf(InboxTriageHeapMember("https://b", "NOW"))),
            InboxTriageHeapRecord("heap-a", "A", listOf(InboxTriageHeapMember("https://a", "NOW"))),
        )
        val store = listOf(
            InboxTriageHeapRecord("heap-a", "A2", listOf(InboxTriageHeapMember("https://a", "NOW"))),
            InboxTriageHeapRecord("heap-c", "C", listOf(InboxTriageHeapMember("https://c", "NOW"))),
            InboxTriageHeapRecord(
                "heap-b",
                "B",
                listOf(
                    InboxTriageHeapMember("https://b", "NOW"),
                    InboxTriageHeapMember("https://b2", "NOW"),
                ),
            ),
        )
        val merged = mergeStoreMembersIntoSeatedOrder(seated, store)
        assertEquals(listOf("heap-b", "heap-a"), merged.map { it.heapId })
        assertEquals(listOf("https://b", "https://b2"), merged.first().members.map { it.link })
    }

    @Test
    fun legacyInboxHeapOrderOnDisk_isCleanedOnce_andWriteKeepsPolicyOrder() {
        val dir = File.createTempFile("csfs", "dir").apply {
            delete()
            mkdirs()
        }
        val oldNow = FeedItem("old", "https://old-now", "", "2026-01-01T12:00:00Z", "s")
        val todaySkip = FeedItem("skip", "https://today-skip", "", "2026-01-04T12:00:00Z", "s")
        val legacyHeap = InboxTriageHeapRecord(
            heapId = "heap-mix",
            title = "混档",
            members = listOf(
                InboxTriageHeapMember(oldNow.link, "NOW"),
                InboxTriageHeapMember(todaySkip.link, "SKIP"),
            ),
        )
        val record = ColdStartFirstScreenStore.Record(
            fullSignature = "sig",
            groups = listOf(ColdStartFirstScreenStore.Group("今天", listOf(todaySkip))),
            items = listOf(todaySkip),
            inboxLayout = ColdStartFirstScreenStore.InboxLayoutRecord(
                listMode = "ai",
                heapRecords = listOf(legacyHeap),
                memberItems = listOf(oldNow, todaySkip),
                seated = true,
            ),
        )
        File(dir, "cold_start_first_screen.json").writeText(
            com.xmankevin.lightspot.data.json.LightSpotJsonEngine.shared.encodeToString(ColdStartFirstScreenStore.Record.serializer(), record),
        )
        val store = ColdStartFirstScreenStore(filesDirProvider = { dir })
        assertEquals(1, store.reorderInboxHeapMembers(dryRun = true))
        assertEquals(
            listOf(oldNow.link, todaySkip.link),
            store.read()?.inboxLayout?.heapRecords?.single()?.members?.map { it.link },
        )
        assertEquals(1, store.reorderInboxHeapMembers(dryRun = false))
        assertEquals(0, store.reorderInboxHeapMembers(dryRun = true))
        val cleaned = store.read()
        assertEquals(
            listOf(todaySkip.link, oldNow.link),
            cleaned?.inboxLayout?.heapRecords?.single()?.members?.map { it.link },
        )
        assertEquals(listOf(oldNow.link, todaySkip.link), cleaned?.inboxLayout?.memberItems?.map { it.link })

        val slice = ColdStartFeedBootstrap(
            items = listOf(todaySkip),
            sections = listOf("今天" to listOf(todaySkip)) to listOf("今天"),
            inboxLayout = ColdStartInboxLayout(
                listMode = HomeFeedListMode.AI,
                heapRecords = listOf(legacyHeap),
                anomalyAlerts = emptyList(),
                memberItems = listOf(oldNow, todaySkip),
                seated = true,
            ),
        )
        store.write(slice, fullSignature = "sig-2")
        assertEquals(0, store.reorderInboxHeapMembers(dryRun = true))
        dir.deleteRecursively()
    }

    @Test
    fun legacyMergeRuleMirror_isTitledFromAuthorityAndOwnHeaps() {
        val dir = File.createTempFile("csfs", "dir").apply {
            delete()
            mkdirs()
        }
        val item = FeedItem("b", "https://b", "", "2026-01-04T12:00:00Z", "s")
        val record = ColdStartFirstScreenStore.Record(
            fullSignature = "sig",
            groups = listOf(ColdStartFirstScreenStore.Group("今天", listOf(item))),
            items = listOf(item),
            inboxLayout = ColdStartFirstScreenStore.InboxLayoutRecord(
                listMode = "ai",
                heapRecords = listOf(
                    InboxTriageHeapRecord("evt-b", "乙议题", listOf(InboxTriageHeapMember(item.link, "NOW"))),
                ),
                memberItems = listOf(item),
                seated = true,
                merges = listOf(
                    com.xmankevin.lightspot.data.insight.triage.InboxTriageHeapMergeRule("evt-a", "evt-b"),
                    com.xmankevin.lightspot.data.insight.triage.InboxTriageHeapMergeRule("evt-c", "evt-b"),
                ),
            ),
        )
        File(dir, "cold_start_first_screen.json").writeText(
            com.xmankevin.lightspot.data.json.LightSpotJsonEngine.shared.encodeToString(ColdStartFirstScreenStore.Record.serializer(), record),
        )
        val store = ColdStartFirstScreenStore(filesDirProvider = { dir })
        assertEquals(
            "读出来就按快照自己的分组补目标组名",
            listOf("乙议题", "乙议题"),
            store.read()?.inboxLayout?.userRules?.merges?.map { it.targetTitle },
        )
        val authority = listOf(
            com.xmankevin.lightspot.data.insight.triage.InboxTriageHeapMergeRule("evt-a", "evt-b", "甲议题", "乙议题"),
        )
        assertEquals(2, store.fillInboxMergeRuleTitles(dryRun = false, authority = authority))
        assertEquals("补过之后再无可补", 0, store.fillInboxMergeRuleTitles(dryRun = true, authority = authority))
        val merges = store.read()?.inboxLayout?.userRules?.merges.orEmpty()
        assertEquals(listOf("甲议题", ""), merges.map { it.sourceTitle })
        assertEquals(listOf("乙议题", "乙议题"), merges.map { it.targetTitle })
        dir.deleteRecursively()
    }
}
