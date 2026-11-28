package com.xmankevin.lightspot.util

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ReleaseMinifyOnClickContractTest {

    private fun repoFile(relative: String): File {
        val fromModule = File(relative)
        if (fromModule.isFile) return fromModule
        val fromRoot = SourceGuard.repoFile("app/$relative")
        if (fromRoot.isFile) return fromRoot
        return File("../app/$relative")
    }

    private fun functionBlock(source: String, signatureStart: String): String {
        val start = source.indexOf(signatureStart)
        assertTrue("源码须含 $signatureStart", start >= 0)
        return source.substring(start, (start + 800).coerceAtMost(source.length))
    }

    @Test
    fun summaryCardKeepsGenerateClick() {
        val src = repoFile("src/main/java/com/xmankevin/lightspot/ui/business/SummaryCard.kt").readCode()
        val block = functionBlock(src, "fun SummaryCard(")
        assertTrue("SummaryCard 须保留 onGenerateClick", block.hasCode("onGenerateClick"))
        assertTrue("SummaryCard 须保留 onExpandedChange", block.hasCode("onExpandedChange"))
    }

    @Test
    fun unifiedCircleButtonKeepsOnClick() {
        val src = repoFile("src/main/java/com/xmankevin/lightspot/ui/unified/UnifiedButton.kt").readCode()
        val block = functionBlock(src, "fun UnifiedCircleButton(")
        assertTrue("UnifiedCircleButton 须保留 onClick", block.hasCode("onClick: () -> Unit"))
    }

    @Test
    fun unifiedCapsuleButtonKeepsOnClick() {
        val src = repoFile("src/main/java/com/xmankevin/lightspot/ui/unified/UnifiedButton.kt").readCode()
        val block = functionBlock(src, "fun UnifiedCapsuleButton(")
        assertTrue("UnifiedCapsuleButton 须保留 onClick", block.hasCode("onClick: () -> Unit"))
    }

    @Test
    fun unifiedTagKeepsOnClick() {
        val src = repoFile("src/main/java/com/xmankevin/lightspot/ui/unified/UnifiedTag.kt").readCode()
        val block = functionBlock(src, "fun UnifiedTag(")
        assertTrue("UnifiedTag 须保留 onClick", block.hasCode("onClick: (() -> Unit)?"))
    }
}
