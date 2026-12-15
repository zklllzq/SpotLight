package com.xmankevin.lightspot.ui.unified.hdr

import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.test.guard.hasCode
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * HDR 采样登记表在脚手架层多页共用。页底替身若画登记表里全部的图，切栏时滑入的新栏、下层页都会
 * 按根坐标各画一张错位的同图，从带 HDR 的页切走那一刻在栏与栏之间闪（2026-12-15 真机日志：同一张图 4 个替身同画）。
 * 图登记时带所在页记号，页底替身只画本页的图。
 */
class HdrGlassSampleOwnerGuardTest {

    private val bridge = SourceGuard.readExact("ui/unified/hdr/HdrGlassSampleBridge.kt")

    @Test
    fun siblingHost_drawsOnlyOwnPageSlots() {
        val host = KotlinAst.functionTail(bridge, "HdrGlassSampleSiblingHost")
        assertTrue("替身须带页记号", host.hasCode("owner: Any,"))
        assertTrue("只画本页的图", host.hasCode("slotRegistry.slots.filter { it.owner === owner }"))
    }

    @Test
    fun reportSlot_tagsOwnerPage() {
        val report = KotlinAst.functionTail(bridge, "ReportHdrGlassSampleSlot")
        assertTrue(report.hasCode("val owner = LocalHdrGlassSampleOwner.current"))
        assertTrue(report.hasCode("owner = owner,"))
    }

    @Test
    fun topBarBackdrop_providesOwnerAndPassesToHost() {
        val topBar = SourceGuard.readExact("ui/unified/glass/TopBarFrostedBackdrop.kt")
        assertTrue(topBar.hasCode("LocalHdrGlassSampleOwner provides hdrSampleOwner,"))
        assertTrue(topBar.hasCode("owner = hdrSampleOwner,"))
    }
}
