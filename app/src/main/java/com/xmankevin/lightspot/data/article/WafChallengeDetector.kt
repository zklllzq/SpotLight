package com.xmankevin.lightspot.data.article

/**
 * 识别 AWS WAF / 同类 bot challenge 响应，避免把验证页 HTML 当正文解析。
 * 纯函数，无 Android 依赖。
 */
object WafChallengeDetector {

    /** 响应头 `x-amzn-waf-action` 常见值。 */
    const val HEADER_WAF_ACTION = "x-amzn-waf-action"

    /** Cloudflare 托管质询响应头：值为 `challenge` 即要求真浏览器执行 JS（常伴随 HTTP 403）。 */
    const val HEADER_CF_MITIGATED = "cf-mitigated"

    fun isChallengeHttpStatus(statusCode: Int?): Boolean =
        statusCode == 202

    fun isChallengeWafActionHeader(value: String?): Boolean {
        if (value.isNullOrBlank()) return false
        val v = value.trim().lowercase()
        return v == "challenge" || v.contains("challenge") ||
            v == "captcha" || v.contains("captcha")
    }

    /**
     * HTML / body 是否像 WAF JS challenge 页（无真实文章结构）。
     */
    fun looksLikeChallengeHtml(html: String?): Boolean {
        if (html.isNullOrBlank()) return false
        val lower = html.lowercase()
        if (lower.contains("x-amzn-waf-action")) return true
        if (looksLikeCloudflareChallengeHtml(lower)) return true
        if (lower.contains(DATADOME_CHALLENGE_HOST)) return true
        if (lower.contains("awswafintegration")) return true
        if (lower.contains("awswafcookiedomainlist")) return true
        if (lower.contains("gokuprops")) return true
        if (lower.contains("challenge.js") && (lower.contains("awswaf") || lower.contains("token.awswaf.com"))) {
            return true
        }
        if (lower.contains("challenge-container") && lower.contains("awswaf")) return true
        // noscript 机器人提示且几乎无正文
        if (lower.contains("verify that you're not a robot") ||
            lower.contains("verify that you are not a robot")
        ) {
            return true
        }
        if (lower.contains("javascript is disabled") &&
            (lower.contains("not a robot") || lower.contains("challenge"))
        ) {
            return true
        }
        if (looksLikeHumanCaptcha(html)) return true
        return false
    }

    /**
     * DataDome 拦截页（设备检测插页 / 滑块验证）的脚本与 iframe 都来自这个域；
     * 正常文章页只加载 `js.datadome.co` 的探针，不会出现它。
     */
    const val DATADOME_CHALLENGE_HOST = "captcha-delivery.com"

    /** 轮询探针在页面里发现必须人手操作的验证控件（如 DataDome 滑块 iframe）时追加到快照末尾的标记。 */
    const val HUMAN_CAPTCHA_WIDGET_MARKER = "[human-captcha-widget]"

    /** 轮询探针在页面里发现 Cloudflare Turnstile 控件时追加到快照末尾的标记。 */
    const val CLOUDFLARE_TURNSTILE_MARKER = "[cf-turnstile]"

    /**
     * 页面快照里是否已经长出 Cloudflare Turnstile 控件（可能要人手点）。
     * 只代表「控件在」；静默能自动通过，所以由 Policy 按停留时间决定是否升可见弹窗。
     */
    fun looksLikeCloudflareTurnstile(snippet: String?): Boolean {
        if (snippet.isNullOrBlank()) return false
        val lower = snippet.lowercase()
        return lower.contains(CLOUDFLARE_TURNSTILE_MARKER) || lower.contains("cf-turnstile")
    }

    /**
     * Cloudflare「Just a moment...」质询页：标题 + challenge-platform 脚本同时出现才算。
     * 被 Cloudflare 代理的真文页常驻 `/cdn-cgi/challenge-platform/` 探测脚本，单凭脚本不得判成插页。
     */
    private fun looksLikeCloudflareChallengeHtml(lower: String): Boolean =
        lower.contains("/cdn-cgi/challenge-platform") &&
            (lower.contains("<title>just a moment") || lower.contains("<title>attention required"))

    /**
     * 需要人手点的验证页（AWS WAF Human Verification / captcha），隐形 1dp WebView 解不了。
     * 静默 JS challenge（仅 challenge.js / gokuProps、无 captcha 文案）返回 false。
     */
    fun looksLikeHumanCaptcha(html: String?): Boolean {
        if (html.isNullOrBlank()) return false
        val lower = html.lowercase()
        if (lower.contains(HUMAN_CAPTCHA_WIDGET_MARKER)) return true
        if (lower.contains(DATADOME_CHALLENGE_HOST) && isDataDomeCaptchaMode(lower)) return true
        if (lower.contains("human verification")) return true
        if (lower.contains("solving a captcha") || lower.contains("solve a captcha")) return true
        if (lower.contains("awswaf-captcha") || lower.contains("captcha.js")) return true
        if (lower.contains("recaptcha") || lower.contains("hcaptcha")) return true
        if (lower.contains("id=\"captcha\"") || lower.contains("id='captcha'")) return true
        val mentionsCaptcha = lower.contains("captcha")
        val mentionsAwsWaf = lower.contains("awswaf") ||
            lower.contains("gokuprops") ||
            lower.contains("aws-waf")
        val mentionsRobot = lower.contains("not a robot")
        return mentionsCaptcha && (mentionsAwsWaf || mentionsRobot)
    }

    /** DataDome 拦截页内联配置 `rt` 为 `c` 表示直接给滑块验证；`i` 是可静默通过的设备检测插页。 */
    private fun isDataDomeCaptchaMode(lower: String): Boolean =
        lower.contains("'rt':'c'") || lower.contains("\"rt\":\"c\"")

    /**
     * 响应头或 HTML 是否需要人手点验证（AWS `wafAction=captcha` / Human Verification）。
     */
    fun looksLikeHumanCaptchaResponse(wafActionHeader: String?, body: String?): Boolean {
        if (looksLikeHumanCaptcha(body)) return true
        if (wafActionHeader.isNullOrBlank()) return false
        val v = wafActionHeader.trim().lowercase()
        return v == "captcha" || v.contains("captcha")
    }

    fun isChallengeResponse(
        statusCode: Int?,
        wafActionHeader: String?,
        rawBody: String?,
    ): Boolean {
        if (isChallengeWafActionHeader(wafActionHeader)) return true
        if (isChallengeHttpStatus(statusCode) &&
            (rawBody.isNullOrBlank() || looksLikeChallengeHtml(rawBody))
        ) {
            return true
        }
        if (looksLikeChallengeHtml(rawBody)) return true
        return false
    }
}
