package com.xmankevin.lightspot.cli

import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.hasText
import com.xmankevin.lightspot.test.guard.readCode
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CliScreenReadGuardTest {
    @Test
    fun everyCatalogIdHasOneKindAndControlsHaveOnePrecondition() {
        val ids = CliProductSurface.catalog.map { it.id }
        assertTrue(ids.contains("ui.tap"))
        assertTrue(ids.contains("ui.slide"))
        ids.forEach { id ->
            val kind = CliScreenKindPolicy.kindOf(id)
            val pre = CliGesturePreconditionPolicy.of(id)
            if (kind == CliScreenKind.Control) {
                assertTrue("$id 控件没有手势前置", pre != "none")
            } else {
                assertTrue("$id 非控件不应再套控件前置", pre == "none")
            }
        }
    }

    @Test
    fun screenNodesUseCoordinateChainAndReleaseIsIdentity() {
        val debug = SourceGuard.repoFile("app/src/debug/java/com/xmankevin/lightspot/cli/CliScreenModifiers.kt").readCode()
        val release = SourceGuard.repoFile("app/src/release/java/com/xmankevin/lightspot/cli/CliScreenModifiers.kt").readCode()
        assertTrue(debug.hasCode("unclippedBoundsInWindowByCoordinateChain"))
        assertTrue(debug.hasCode("cliPlacedInWindow"))
        assertFalse(debug.hasCode("LocalPaneActive"))
        val hits = SourceGuard.repoFile("app/src/debug/java/com/xmankevin/lightspot/cli/CliHitModifiers.kt").readCode()
        assertTrue(hits.hasCode("fun LayoutCoordinates.cliPlacedInWindow"))
        assertFalse(hits.hasCode("LocalPaneActive"))
        assertTrue(hits.hasCode("unclippedBoundsInWindowByCoordinateChain"))
        val card = SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/business/feed/FeedCard.kt").readCode()
        assertTrue(card.hasCode("feedCardTitleNode"))
        assertTrue(card.hasCode("text = title"))
        assertFalse(debug.hasCode("boundsInWindow("))
        assertTrue(release.hasCode("= this"))
        val releaseHits = SourceGuard.repoFile("app/src/release/java/com/xmankevin/lightspot/cli/CliHitModifiers.kt").readCode()
        assertTrue(releaseHits.hasCode("= this"))
    }

    @Test
    fun displayTextRegistersFormattedCopy() {
        val text = SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/unified/DisplayText.kt").readCode()
        assertTrue(text.hasCode("registerDisplay"))
    }

    @Test
    fun tapRejectsCallerCoordinates() {
        val actions = SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/cli/CliScreenActionPolicy.kt").readCode()
        assertTrue(actions.hasText("不准传坐标"))
    }

    @Test
    fun offscreenNodeIsDropped() {
        CliScreenNodeStore.put(
            CliScreenNode(id = "off", kind = "text", meaning = "x", left = 5000f, top = 10f, right = 5100f, bottom = 40f),
        )
        CliScreenNodeStore.put(
            CliScreenNode(id = "on", kind = "text", meaning = "y", text = "标题", left = 10f, top = 10f, right = 80f, bottom = 40f, tappable = true),
        )
        val visible = CliScreenNodeStore.onScreen(1080f, 2400f)
        assertTrue(visible.none { it.id == "off" })
        assertTrue(visible.any { it.id == "on" })
        val picked = CliScreenActionPolicy.pick(mapOf("text" to "标题"), 1080f, 2400f)
        assertTrue(picked?.id == "on")
        CliScreenNodeStore.remove("off")
        CliScreenNodeStore.remove("on")
    }

    @Test
    fun textInsideCardResolvesToTheCard() {
        CliScreenNodeStore.put(
            CliScreenNode(
                id = "article.card.1",
                kind = "control",
                meaning = "article.card.1",
                text = "article.card.1",
                left = 0f,
                top = 100f,
                right = 400f,
                bottom = 280f,
                tappable = true,
            ),
        )
        val title = CliScreenNode(
            id = "text.title",
            kind = "text",
            meaning = "Title",
            text = "一条资讯",
            left = 24f,
            top = 120f,
            right = 300f,
            bottom = 160f,
        )
        CliScreenNodeStore.put(title)
        val resolved = CliScreenActionPolicy.enclosingControl(title, 1080f, 2400f)
        assertTrue(resolved.id == "article.card.1")
        CliScreenNodeStore.remove("article.card.1")
        CliScreenNodeStore.remove("text.title")
    }

    @Test
    fun richerMeaningSurvivesPlainHitUpdate() {
        CliScreenNodeStore.put(
            CliScreenNode(id = "home.search", kind = "control", meaning = "搜索", text = "搜索", tappable = true),
        )
        CliScreenNodeStore.put(
            CliScreenNode(
                id = "home.search",
                kind = "control",
                meaning = "home.search",
                text = "home.search",
                left = 10f,
                top = 10f,
                right = 50f,
                bottom = 50f,
                tappable = true,
            ),
        )
        val node = CliScreenNodeStore.snapshot().first { it.id == "home.search" }
        assertTrue(node.meaning == "搜索")
        assertTrue(node.right == 50f)
        CliScreenNodeStore.remove("home.search")
    }
}
