package com.xmankevin.lightspot.test.guard

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 回归：同窗 overlay 层不得落在 MainActivity 的「Home 快照 blit」Box 内。
 *
 * 该 Box 的 `drawWithContent` 在 `overlaySessionActive`（弹窗/面板一打开就置真）等条件下进入
 * `BlitOnly`：**不再调用 `drawContent()`**，只画先前录好的模糊快照。
 * [LightSpotAppPortraitOverlays] 里装着统一弹窗 / 菜单 / 面板 / 全屏图库 / WAF 宿主，
 * 一旦被包进该 Box 就会自锁——弹窗把自己算进「要冻结的背景」，于是只剩模糊遮罩、卡片零渲染
 * （2026-09-17 实测：uiautomator 能看到卡片 bounds 与 `dialog.confirm`，screencap 一个像素都没有）。
 *
 * 本守卫只锁层级位置，不涉及任何 blur / 形变 / 边距参数。
 */
class OverlayLayerOutsideSnapshotBlitGuardTest {

    private val source by lazy { SourceGuard.read("MainActivity.kt") }

    /** 快照冻结 Box 的 content lambda 行区间（1-based，闭区间）。 */
    private fun snapshotBlitBoxBody(): IntRange {
        val lines = source.split('\n')
        val marker = lines.indexOfFirst {
            it.contains("freezeHomeForOverlayBackdrop = overlaySessionActiveState.value")
        }
        assertTrue("守卫锚点失效：找不到快照冻结判定", marker >= 0)

        var boxLine = marker
        while (boxLine >= 0 && !lines[boxLine].contains("Box(")) boxLine--
        assertTrue("守卫锚点失效：找不到快照冻结 Box 声明", boxLine >= 0)

        val modifierEnd = matchDelimiter(lines, boxLine, '(', ')')
        var lambdaStart = modifierEnd
        while (lambdaStart < lines.size && !lines[lambdaStart].contains("{")) lambdaStart++
        val bodyEnd = matchDelimiter(lines, lambdaStart, '{', '}')
        return (lambdaStart + 1)..(bodyEnd + 1)
    }

    private fun matchDelimiter(lines: List<String>, from: Int, open: Char, close: Char): Int {
        var depth = 0
        var started = false
        for (i in from until lines.size) {
            for (ch in lines[i]) {
                if (ch == open) {
                    depth++
                    started = true
                } else if (ch == close) {
                    depth--
                    if (started && depth == 0) return i
                }
            }
        }
        error("守卫锚点失效：括号未闭合（from=$from）")
    }

    private fun lineOf(call: String): Int {
        val line = source.split('\n').indexOfFirst { it.contains(call) }
        assertTrue("守卫锚点失效：找不到 $call", line >= 0)
        return line + 1
    }

    @Test
    fun portraitOverlays_liveOutsideSnapshotBlitBox() {
        val body = snapshotBlitBoxBody()
        val overlays = lineOf("LightSpotAppPortraitOverlays()")
        assertTrue(
            "LightSpotAppPortraitOverlays()（行 $overlays）不得落在快照冻结 Box 的 content 内（$body）：" +
                "弹窗/面板打开时该 Box 走 BlitOnly 不 drawContent，overlay 会把自己一起冻掉",
            overlays !in body,
        )
    }

    @Test
    fun tabScaffold_staysInsideSnapshotBlitBox() {
        // 反向锚点：页面内容本就该被快照冻结覆盖，否则说明整块结构被挪动、上面的断言失去意义
        val body = snapshotBlitBoxBody()
        assertTrue(
            "LightSpotAppTabScaffold() 应仍在快照冻结 Box 内（$body）",
            lineOf("LightSpotAppTabScaffold()") in body,
        )
    }

    /**
     * 白名单：冻结 Box 内只允许「页面内容」。新东西往里加会被拦下——先想清楚它在弹窗/面板打开时
     * 该不该被当成背景冻住；是 overlay 就放到 Box 外面，是内容才加进白名单。
     */
    @Test
    fun snapshotBlitBox_containsOnlyPageContent() {
        val body = snapshotBlitBoxBody()
        val allowed = setOf("LightSpotAppTabScaffold()", "LightSpotAppBackAndL2()")
        val callPattern = Regex("""^(?:com\.xmankevin\.[\w.]*)?([A-Z]\w*)\(""")
        val calls = source.split('\n')
            .withIndex()
            .filter { (i, _) -> (i + 1) in body }
            .map { (_, line) -> line.trim() }
            .filter { callPattern.containsMatchIn(it) }
        // 自证不空转：区间与正则若失效，calls 会是空集，下面的断言就变成恒真
        assertTrue(
            "守卫空转：冻结 Box 区间($body)内一个调用都没匹配到，区间或正则已失效",
            allowed.all { expected -> calls.any { it.startsWith(expected) } },
        )
        val unexpected = calls.filterNot { call -> allowed.any { call.startsWith(it) } }
        assertTrue(
            "快照冻结 Box 内出现了非页面内容：$unexpected；" +
                "overlay / 全局宿主必须放到 Box 外（否则弹窗、面板打开时会被一起冻掉）",
            unexpected.isEmpty(),
        )
    }

    /** overlay 状态 provider 必须包住 Box 两侧：发布方在页面内、渲染方在 Box 外，缺一边弹窗就发不出来。 */
    @Test
    fun overlayProviders_liveOutsideSnapshotBlitBox() {
        val body = snapshotBlitBoxBody()
        val lines = source.split('\n')
        listOf(
            "UnifiedDialogOverlayProvider",
            "UnifiedMenuOverlayProvider",
            "rememberOverlayBackdropHost",
            "LocalOverlayBackdropHost provides",
        ).forEach { provider ->
            val hits = lines.withIndex().filter { it.value.contains(provider) }.map { it.index + 1 }
            assertTrue("守卫锚点失效：MainActivity 找不到 $provider", hits.isNotEmpty())
            hits.forEach { line ->
                assertTrue("$provider（行 $line）不得落在快照冻结 Box 内（$body）", line !in body)
            }
        }
    }

    @Test
    fun overlayHostsLiveOnlyInPortraitOverlaysFile() {
        // overlay 宿主集中在 LightSpotAppPortraitOverlays，避免再有第二处被塞回 blit Box
        val overlaysSource = SourceGuard.read("LightSpotAppPortraitOverlays.kt")
        listOf(
            "UnifiedDialogOverlayLayer(",
            "UnifiedMenuOverlayLayer(",
            "GlobalPanelHost(",
            "ArticleFullscreenGalleryHost(",
        ).forEach { host ->
            assertTrue("$host 必须留在 LightSpotAppPortraitOverlays", overlaysSource.contains(host))
            assertTrue(
                "$host 不得出现在 MainActivity（会再次落进快照冻结 Box）",
                !source.contains(host),
            )
        }
    }
}
