package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeHost
/**
 * Task 5.1-5.2 RED — UnifiedInteractiveChromeHost 扩展契约。
 *
 * Host 须吸收 Tag ClipEscape（占位 hideVisual + 逃逸可见层）与
 * Button hit-visual 分盒（外 hit Box + 内 visual Box），
 * 让 Tag/Button 改调 Host 而非内联分叉。
 *
 * 本测锁 Host 签名含可选参数：
 * - clipEscape: ClipEscape 双轨支持
 * - hitSize / visualSize: hit-visual 分盒支持
 *
 * RED：Host 当前签名不含这些参数。
 */
class UnifiedInteractiveChromeHostExtensionContractTest {

    private val chromeText = SourceGuard.readUnifiedInteractiveChromeFamily()

    @Test
    fun hostAcceptsClipEscapeParameter() {
        val text = chromeText
        val hostFn = text.substringAfter("fun UnifiedInteractiveChromeHost(").substringBefore("\n}")
        assertTrue(
            "Host 须接受 clipEscape 可选参数（Tag ClipEscape 双轨支持）",
            hostFn.hasCode("clipEscape"),
        )
    }

    @Test
    fun hostAcceptsHitVisualSeparation() {
        val text = chromeText
        val hostFn = text.substringAfter("fun UnifiedInteractiveChromeHost(").substringBefore("\n}")
        assertTrue(
            "Host 须接受 hitSize / visualSize 可选参数（Button hit-visual 分盒）",
            hostFn.hasCode("hitSize") && hostFn.hasCode("visualSize"),
        )
    }

    @Test
    fun hostKeepsExistingSignatureCompatibility() {
        val text = chromeText
        val hostFn = text.substringAfter("fun UnifiedInteractiveChromeHost(").substringBefore("\n}")
        assertTrue("须保留 profile 参数", hostFn.hasCode("profile"))
        assertTrue("须保留 enabled 参数", hostFn.hasCode("enabled"))
        assertTrue("须保留 onClick 参数", hostFn.hasCode("onClick"))
        assertTrue("须保留 shape 参数", hostFn.hasCode("shape"))
        assertTrue("须保留 content 参数", hostFn.hasCode("content"))
    }

    @Test
    fun hostCentersVisualInsideHitBox() {
        val text = chromeText
        val hostBody = text.substringAfter("fun UnifiedInteractiveChromeHost(").substringBefore("\nfun ")
        assertTrue(
            "hit-visual 分盒外层 Box 须 contentAlignment=Center",
            hostBody.hasCode("contentAlignment = Alignment.Center"),
        )
    }

    @Test
    fun hostLaysOutByVisualAndOverflowsHit() {
        val text = chromeText
        val hostBody = text.substringAfter("fun UnifiedInteractiveChromeHost(").substringBefore("\nfun ")
        assertTrue(
            "hit>visual 时布局须按 visualSize，避免圆钮相对卡片内容边多缩一圈",
            hostBody.hasCode("val layoutSize = visualSize ?: hitSize"),
        )
        assertTrue(
            "hit 热区须 requiredSize 向外均溢",
            hostBody.hasCode("Modifier.requiredSize(hitSize"),
        )
    }

    @Test
    fun hostDoesNotFillMaxSizeWhenNoLayoutSize() {
        val text = chromeText
        val hostBody = text.substringAfter("fun UnifiedInteractiveChromeHost(").substringBefore("\nfun ")
        assertTrue(
            "无 hit/visual 时禁止无条件 fillMaxSize，否则胶囊「生成/分流」会被拉满宽",
            hostBody.hasCode("if (layoutSize != null) Modifier.fillMaxSize() else Modifier"),
        )
        assertTrue(
            "禁止改回无条件 Modifier.fillMaxSize() 包 content",
            !Regex("""Box\(\s*modifier\s*=\s*Modifier\.fillMaxSize\(\)\s*\)""").containsMatchIn(hostBody),
        )
    }
}
