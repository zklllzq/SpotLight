package com.xmankevin.lightspot.test.guard

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 回归：App 壳依赖包经 `staticCompositionLocalOf` 下发，值一变就会让整个 provider 子树
 * **强制全量重组且无法 skip**。若 chrome 每次重组都是新实例（构造参数里带着 `*UiState`
 * 这类每帧变化的值），文章开/关的 300ms 动画窗内会被会话状态连发打成多次全树重组 —— 掉帧根因。
 *
 * 约束：
 * 1. `LightSpotAppChrome` 必须只收稳定引用 + `State<...>` 句柄，禁止直接收高频值；
 * 2. MainActivity 必须 `remember` 住 chrome 实例，禁止裸 `LightSpotAppChrome(` 每帧新建；
 * 3. 高频标量走 `LightSpotAppFrame`（`@Immutable` data class，值相同不通知读取者）。
 *
 * 本守卫只锁架构形状，不涉及任何视觉/动效参数。
 */
class LightSpotAppChromeStabilityGuardTest {

    private val chromeSource by lazy { SourceGuard.read("LightSpotAppChrome.kt") }
    private val mainActivitySource by lazy { SourceGuard.read("MainActivity.kt") }

    /** 只允许经 `State<...>` 进 chrome 的高频类型：直接当值收下会让 chrome 每帧变新实例。 */
    private val highFrequencyTypes = listOf(
        "ArticleSessionUiState",
        "HomeUiState",
        "PodcastViewModel.PodcastUiState",
        "PlaybackState",
        "ChildPaneStackState",
        "HomeNewsL2Route",
        "PendingNotInterestedRequest",
    )

    @Test
    fun chrome_takesHighFrequencyValuesOnlyThroughState() {
        val constructorBody = chromeSource
            .substringAfter("internal class LightSpotAppChrome(")
            .substringBefore("\n)")
        highFrequencyTypes.forEach { type ->
            val bare = Regex("""val\s+\w+\s*:\s*${Regex.escape(type)}\??\s*,""")
            assertFalse(
                "$type 必须经 State<$type> 进 LightSpotAppChrome，否则 chrome 每帧变新实例、" +
                    "staticCompositionLocalOf 会强制整棵壳子树重组",
                bare.containsMatchIn(constructorBody),
            )
        }
    }

    @Test
    fun chrome_exposesFrameStateForScalars() {
        assertTrue(
            "LightSpotAppChrome 必须有 frame: State<LightSpotAppFrame>",
            chromeSource.hasCode("val frame: State<LightSpotAppFrame>"),
        )
        assertTrue(
            "LightSpotAppFrame 必须标 @Immutable（值相同不通知读取者）",
            Regex("""@Immutable\s+internal data class LightSpotAppFrame""")
                .containsMatchIn(chromeSource),
        )
    }

    @Test
    fun frame_holdsScalarsOnly() {
        val frameBody = chromeSource
            .substringAfter("internal data class LightSpotAppFrame(")
            .substringBefore("\n)")
        (highFrequencyTypes + listOf("List<", "Map<", "Set<")).forEach { forbidden ->
            assertFalse(
                "LightSpotAppFrame 只放标量；$forbidden 会让每次重组做深比较，请改走 State<...> 字段",
                frameBody.contains(forbidden),
            )
        }
    }

    @Test
    fun mainActivity_assemblesChromeOnlyThroughRememberHelper() {
        assertTrue(
            "MainActivity 必须经 rememberLightSpotAppChrome 装配，禁止直接 new",
            mainActivitySource.hasCode("val lightSpotAppChrome = rememberLightSpotAppChrome("),
        )
        assertFalse(
            "MainActivity 不得直接调用 LightSpotAppChrome 构造器（会绕过 remember 稳定化）",
            Regex("""(^|[^\w])LightSpotAppChrome\(""").containsMatchIn(mainActivitySource),
        )
    }

    @Test
    fun assemblyHelper_remembersChromeInstance() {
        val rememberAt = chromeSource.indexOf("return remember(")
        val constructAt = chromeSource.indexOf("LightSpotAppChrome(", rememberAt + 1)
        assertTrue("rememberLightSpotAppChrome 必须 remember 住实例", rememberAt >= 0)
        assertTrue("守卫锚点失效：找不到 chrome 构造体", constructAt > rememberAt)
        assertTrue(
            "chrome 构造必须落在 remember 的 lambda 内（remember(keys) { LightSpotAppChrome(...) }）",
            chromeSource.substring(rememberAt, constructAt).hasCode(") {"),
        )
    }

    @Test
    fun assemblyHelper_routesMutableCallbacksThroughRememberUpdatedState() {
        // remember 块会冻住 lambda 捕获的 selectedTab / useNavigationRail 等每帧可变量
        listOf(
            "applyTabSelectionStable",
            "closeExpandedPodcastStable",
            "playPodcastWithProgressStable",
            "onUnhideHiddenTagStable",
        ).forEach { holder ->
            assertTrue(
                "$holder 必须经 rememberUpdatedState 取最新实现，否则 remember 的 chrome 会持有过期捕获",
                Regex("""val $holder\s*=\s*\n?\s*rememberUpdatedState""").containsMatchIn(chromeSource),
            )
        }
    }
}
