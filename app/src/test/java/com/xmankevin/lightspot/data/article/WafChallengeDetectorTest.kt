package com.xmankevin.lightspot.data.article

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WafChallengeDetectorTest {

    @Test
    fun challengeHttpStatus_202() {
        assertTrue(WafChallengeDetector.isChallengeHttpStatus(202))
        assertFalse(WafChallengeDetector.isChallengeHttpStatus(200))
        assertFalse(WafChallengeDetector.isChallengeHttpStatus(null))
    }

    @Test
    fun challengeWafActionHeader() {
        assertTrue(WafChallengeDetector.isChallengeWafActionHeader("challenge"))
        assertTrue(WafChallengeDetector.isChallengeWafActionHeader("Challenge"))
        assertTrue(WafChallengeDetector.isChallengeWafActionHeader("captcha"))
        assertTrue(WafChallengeDetector.looksLikeHumanCaptchaResponse("captcha", body = null))
        assertFalse(WafChallengeDetector.looksLikeHumanCaptchaResponse("challenge", body = null))
        assertTrue(WafChallengeDetector.isChallengeWafActionHeader("Captcha"))
        assertFalse(WafChallengeDetector.isChallengeWafActionHeader(null))
        assertFalse(WafChallengeDetector.isChallengeWafActionHeader("allow"))
    }

    @Test
    fun looksLikeChallengeHtml_awsWafMarkers() {
        val html = """
            <html><body>
            <script>window.awsWafCookieDomainList = []; window.gokuProps = {};</script>
            <script src="https://8eb60cfff851.d9a656b7.us-east-2.token.awswaf.com/x/challenge.js"></script>
            <div id="challenge-container"></div>
            <script>AwsWafIntegration.getToken()</script>
            </body></html>
        """.trimIndent()
        assertTrue(WafChallengeDetector.looksLikeChallengeHtml(html))
    }

    @Test
    fun looksLikeChallengeHtml_noscriptRobot() {
        val html = """
            <noscript>
              <h1>JavaScript is disabled</h1>
              In order to continue, we need to verify that you're not a robot.
            </noscript>
        """.trimIndent()
        assertTrue(WafChallengeDetector.looksLikeChallengeHtml(html))
    }

    @Test
    fun looksLikeChallengeHtml_normalArticle() {
        val html = """
            <article><p>OnePlus arrived on the scene in 2014 with brash marketing.</p>
            <p>Confirming months of rumors, OnePlus has confirmed it's ending phone releases.</p></article>
        """.trimIndent()
        assertFalse(WafChallengeDetector.looksLikeChallengeHtml(html))
        assertFalse(WafChallengeDetector.looksLikeChallengeHtml(null))
        assertFalse(WafChallengeDetector.looksLikeChallengeHtml(""))
    }

    @Test
    fun isChallengeResponse_headerWins() {
        assertTrue(
            WafChallengeDetector.isChallengeResponse(
                statusCode = 200,
                wafActionHeader = "challenge",
                rawBody = "<html></html>",
            ),
        )
    }

    @Test
    fun isChallengeResponse_202EmptyBody() {
        assertTrue(
            WafChallengeDetector.isChallengeResponse(
                statusCode = 202,
                wafActionHeader = null,
                rawBody = "",
            ),
        )
    }

    @Test
    fun looksLikeHumanCaptcha_arsHumanVerification() {
        val html = """
            <html><head><title>Human Verification</title></head>
            <body>
            <script>window.awsWafCookieDomainList = ["arstechnica.com"]; window.gokuProps = {};</script>
            <div id="captcha">Complete the challenge to continue. Verify you are not a robot.</div>
            </body></html>
        """.trimIndent()
        assertTrue(WafChallengeDetector.looksLikeHumanCaptcha(html))
        assertTrue(WafChallengeDetector.looksLikeChallengeHtml(html))
        assertTrue(
            WafChallengeDetector.isChallengeResponse(
                statusCode = 405,
                wafActionHeader = null,
                rawBody = html,
            ),
        )
    }

    @Test
    fun looksLikeHumanCaptcha_silentJsChallengeIsNotVisual() {
        val html = """
            <html><body>
            <script>window.gokuProps = {};</script>
            <script src="https://token.awswaf.com/challenge.js"></script>
            <div id="challenge-container"></div>
            </body></html>
        """.trimIndent()
        assertTrue(WafChallengeDetector.looksLikeChallengeHtml(html))
        assertFalse(WafChallengeDetector.looksLikeHumanCaptcha(html))
    }

    @Test
    fun looksLikeHumanCaptcha_normalArticle() {
        assertFalse(
            WafChallengeDetector.looksLikeHumanCaptcha(
                "<article><p>OnePlus arrived on the scene in 2014 with brash cutting-edge marketing.</p></article>",
            ),
        )
        assertFalse(WafChallengeDetector.looksLikeHumanCaptcha(null))
        assertFalse(WafChallengeDetector.looksLikeHumanCaptcha(""))
    }

    @Test
    fun isChallengeResponse_normal200() {
        assertFalse(
            WafChallengeDetector.isChallengeResponse(
                statusCode = 200,
                wafActionHeader = null,
                rawBody = "<html><body><p>Hello article</p></body></html>",
            ),
        )
    }

    private val cloudflareChallengePage =
        "<!DOCTYPE html><html lang=\"en-US\"><head><title>Just a moment...</title></head>" +
            "<body><noscript>Enable JavaScript and cookies to continue</noscript>" +
            "<script src=\"/cdn-cgi/challenge-platform/h/g/orchestrate/chl_page/v1\"></script></body></html>"

    @Test
    fun cloudflareChallenge_byHeaderOnly_isChallenge() {
        assertTrue(
            WafChallengeDetector.isChallengeResponse(
                statusCode = 403,
                wafActionHeader = "challenge",
                rawBody = "",
            ),
        )
    }

    @Test
    fun cloudflareChallenge_byHtmlFingerprint_isChallengeEvenWithoutHeader() {
        assertTrue(WafChallengeDetector.looksLikeChallengeHtml(cloudflareChallengePage))
        assertTrue(WafChallengeDetector.isChallengeResponse(403, null, cloudflareChallengePage))
        assertFalse("静默质询不得被当成人机验证", WafChallengeDetector.looksLikeHumanCaptcha(cloudflareChallengePage))
    }

    @Test
    fun cloudflareProbeScriptOnRealArticle_isNotChallenge() {
        val article = "<html><head><title>Atari Homebrew Awards</title></head><body><article><p>" +
            "正文".repeat(300) + "</p></article>" +
            "<script src=\"/cdn-cgi/challenge-platform/scripts/jsd/main.js\"></script></body></html>"
        assertFalse(WafChallengeDetector.looksLikeChallengeHtml(article))
    }

    @Test
    fun turnstileMarker_isRecognisedButNotAHumanCaptchaByItself() {
        val snippet = "Just a moment...\n<div></div>\n${WafChallengeDetector.CLOUDFLARE_TURNSTILE_MARKER}"
        assertTrue(WafChallengeDetector.looksLikeCloudflareTurnstile(snippet))
        assertFalse(WafChallengeDetector.looksLikeCloudflareTurnstile("Just a moment...\n<div></div>"))
        assertFalse(WafChallengeDetector.looksLikeHumanCaptcha(snippet))
    }

    private val dataDomeInterstitial =
        "<html><head><title>reuters.com</title></head><body><p id=\"cmsg\">Please enable JS and disable any ad blocker</p>" +
            "<script>var dd={'rt':'i','cid':'x','host':'geo.captcha-delivery.com'}</script>" +
            "<script src=\"https://ct.captcha-delivery.com/i.js\"></script></body></html>"

    @Test
    fun dataDomeInterstitial_isChallenge_butSilentNotHumanCaptcha() {
        assertTrue(WafChallengeDetector.looksLikeChallengeHtml(dataDomeInterstitial))
        assertTrue(WafChallengeDetector.isChallengeResponse(401, null, dataDomeInterstitial))
        assertFalse(WafChallengeDetector.looksLikeHumanCaptcha(dataDomeInterstitial))
    }

    @Test
    fun dataDomeCaptchaMode_andCaptchaWidgetMarker_areHumanCaptcha() {
        assertTrue(WafChallengeDetector.looksLikeHumanCaptcha(dataDomeInterstitial.replace("'rt':'i'", "'rt':'c'")))
        assertTrue(WafChallengeDetector.looksLikeHumanCaptcha("reuters.com\n<div></div>\n${WafChallengeDetector.HUMAN_CAPTCHA_WIDGET_MARKER}"))
    }

    @Test
    fun articleWithDataDomeTagScript_isNotChallenge() {
        val article = "<html><body><article><p>${"Story text. ".repeat(50)}</p></article>" +
            "<script src=\"https://js.datadome.co/tags.js\"></script></body></html>"
        assertFalse(WafChallengeDetector.looksLikeChallengeHtml(article))
    }
}
