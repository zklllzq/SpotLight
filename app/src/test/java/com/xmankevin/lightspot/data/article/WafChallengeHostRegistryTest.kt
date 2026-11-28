package com.xmankevin.lightspot.data.article

import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class WafChallengeHostRegistryTest {

    @Before
    fun setUp() = runTest {
        WafChallengeHostRegistry.clearForTests()
    }

    @After
    fun tearDown() = runTest {
        WafChallengeHostRegistry.clearForTests()
    }

    @Test
    fun unknownHost_doesNotRequireBrowserResolution() = runTest {
        assertFalse(WafChallengeHostRegistry.requiresBrowserResolution(ARS_ARTICLE))
    }

    @Test
    fun challengedHost_appliesToOtherArticlesOfSameHost() = runTest {
        WafChallengeHostRegistry.markBrowserResolutionRequired(ARS_ARTICLE, nowMs = NOW)

        assertTrue(WafChallengeHostRegistry.requiresBrowserResolution(ARS_OTHER_ARTICLE, nowMs = NOW))
    }

    @Test
    fun challengedHost_doesNotLeakToOtherHosts() = runTest {
        WafChallengeHostRegistry.markBrowserResolutionRequired(ARS_ARTICLE, nowMs = NOW)

        assertFalse(WafChallengeHostRegistry.requiresBrowserResolution(OTHER_HOST_ARTICLE, nowMs = NOW))
        assertFalse(WafChallengeHostRegistry.requiresBrowserResolution(ARS_SUBDOMAIN_ARTICLE, nowMs = NOW))
    }

    @Test
    fun entryExpiresAfterTtl() = runTest {
        WafChallengeHostRegistry.markBrowserResolutionRequired(ARS_ARTICLE, nowMs = NOW)

        assertTrue(WafChallengeHostRegistry.requiresBrowserResolution(ARS_ARTICLE, nowMs = NOW + 23 * 60 * 60_000L))
        assertFalse(WafChallengeHostRegistry.requiresBrowserResolution(ARS_ARTICLE, nowMs = NOW + 25 * 60 * 60_000L))
    }

    @Test
    fun browserTokenOrDirectFetch_revokesHostGate() = runTest {
        WafChallengeHostRegistry.markBrowserResolutionRequired(ARS_ARTICLE, nowMs = NOW)

        WafChallengeHostRegistry.clearBrowserResolutionRequired(ARS_OTHER_ARTICLE)

        assertFalse(WafChallengeHostRegistry.requiresBrowserResolution(ARS_ARTICLE, nowMs = NOW))
    }

    @Test
    fun malformedLink_isIgnored() = runTest {
        WafChallengeHostRegistry.markBrowserResolutionRequired("not a url", nowMs = NOW)

        assertFalse(WafChallengeHostRegistry.requiresBrowserResolution("not a url", nowMs = NOW))
    }

    @Test
    fun persistedEntry_isLoadedAfterColdStart() = runTest {
        val persistence = FakePersistence(mapOf("arstechnica.com" to NOW))
        WafChallengeHostRegistry.configure(persistence)

        assertTrue(WafChallengeHostRegistry.requiresBrowserResolution(ARS_ARTICLE, nowMs = NOW))
    }

    @Test
    fun mutationsArePersistedPerExactHost() = runTest {
        val persistence = FakePersistence()
        WafChallengeHostRegistry.configure(persistence)

        WafChallengeHostRegistry.markBrowserResolutionRequired(ARS_ARTICLE, nowMs = NOW)
        WafChallengeHostRegistry.markHumanCaptcha(ARS_ARTICLE, nowMs = NOW)

        assertTrue(persistence.entries.containsKey("arstechnica.com"))
        assertTrue(persistence.humanHosts.contains("arstechnica.com"))
        assertTrue(WafHumanCaptchaHostStore.isMarked(ARS_OTHER_ARTICLE))
    }

    @Test
    fun persistedHumanCaptcha_isHydratedIntoStoreAfterColdStart() = runTest {
        val persistence = FakePersistence(
            initial = mapOf("arstechnica.com" to NOW),
            initialHuman = setOf("arstechnica.com"),
        )
        WafChallengeHostRegistry.configure(persistence)

        assertTrue(WafChallengeHostRegistry.requiresBrowserResolution(ARS_ARTICLE, nowMs = NOW))
        assertTrue(WafHumanCaptchaHostStore.isMarked(ARS_OTHER_ARTICLE))
    }

    @Test
    fun knownWafHost_bypassesNetworkOnlyWhenHumanCaptchaKnown() {
        assertTrue(
            "人机已确认且无 token：skip 探测，直接弹窗",
            ArticleWafUnlockPolicy.shouldBypassNetworkForKnownWafHost(
                requiresBrowserResolution = true,
                hasReusableWafToken = false,
                humanCaptchaKnown = true,
            ),
        )
        assertFalse(
            "只有浏览器门控、没有人机标记：禁止 skip，否则弹窗消失",
            ArticleWafUnlockPolicy.shouldBypassNetworkForKnownWafHost(
                requiresBrowserResolution = true,
                hasReusableWafToken = false,
                humanCaptchaKnown = false,
            ),
        )
        assertFalse(
            ArticleWafUnlockPolicy.shouldBypassNetworkForKnownWafHost(
                requiresBrowserResolution = true,
                hasReusableWafToken = true,
                humanCaptchaKnown = true,
            ),
        )
        assertFalse(
            ArticleWafUnlockPolicy.shouldBypassNetworkForKnownWafHost(
                requiresBrowserResolution = false,
                hasReusableWafToken = false,
                humanCaptchaKnown = true,
            ),
        )
    }

    private class FakePersistence(
        initial: Map<String, Long> = emptyMap(),
        initialHuman: Set<String> = emptySet(),
    ) : WafChallengeRegistryPersistence {
        var entries = initial
        var humanHosts = initialHuman

        override suspend fun readEntries(): Map<String, Long> = entries

        override suspend fun writeEntries(entries: Map<String, Long>) {
            this.entries = entries
        }

        override suspend fun readHumanCaptchaHosts(): Set<String> = humanHosts

        override suspend fun writeHumanCaptchaHosts(hosts: Set<String>) {
            humanHosts = hosts
        }
    }

    private companion object {
        const val NOW = 1_700_000_000_000L
        const val ARS_ARTICLE = "https://arstechnica.com/gadgets/2026/08/example/"
        const val ARS_OTHER_ARTICLE = "https://arstechnica.com/science/2026/08/another/"
        const val ARS_SUBDOMAIN_ARTICLE = "https://news.arstechnica.com/example/"
        const val OTHER_HOST_ARTICLE = "https://www.theverge.com/2026/08/example/"
    }
}
