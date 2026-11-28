package com.xmankevin.lightspot.data.insight.anomaly
/**
 * 异常提醒「权威来源白名单」单一真相源（SSOT）。
 *
 * 放在独立文件便于：
 * 1. 后续扩充（新增/删除域只改此文件，不改 [AnomalyWebEnricher] 主体逻辑）；
 * 2. 热更/远端下发（后续接入配置中心时，只需替换 [resolveTrustScore] 背后的 Map 来源即可，
 *    无需改动调用点）。
 *
 * trustScore 约定：值越大越可信；0 表示未命中。排序用于 [AnomalyAlert.EvidenceSource] 的
 * 权威域优先展示。
 *
 * 注意：
 * - host 一律以「去掉 `www.` 前缀的小写根域」存储（与 [AnomalyAlert.computeSignature] /
 *   [AnomalyWebEnricher.extractHost] 的归一化口径一致），避免因大小写或子域差异漏命中。
 * - 若后续接入远端配置，建议在应用启动时拉取并以同样 shape 覆盖 [DEFAULT_AUTHORITATIVE_HOSTS]，
 *   拉取失败回退到常量（保证离线/首启也有基础白名单）。
 */
object AnomalyAuthoritativeHosts {

    /**
     * 默认权威域（最小集+头部门户）。后续新增请按 trustScore 层级维护：
     * - 5：官方/通讯社（xinhua/人民/CCTV/政府 + 国际 Reuters/AP）
     * - 4：头部国际媒体（BBC/NYT/FT/Bloomberg/WSJ/Economist）
     * - 3：国内头部门户/深度（财新/澎湃/36kr/Sixth Tone）
     */
    val DEFAULT_AUTHORITATIVE_HOSTS: Map<String, Int> = mapOf(
        "xinhuanet.com" to 5,
        "people.com.cn" to 5,
        "cctv.com" to 5,
        "gov.cn" to 5,
        "reuters.com" to 5,
        "apnews.com" to 5,
        "bbc.com" to 4,
        "bbc.co.uk" to 4,
        "nytimes.com" to 4,
        "ft.com" to 4,
        "bloomberg.com" to 4,
        "wsj.com" to 4,
        "economist.com" to 4,
        "caixin.com" to 3,
        "thepaper.cn" to 3,
        "36kr.com" to 3,
        "sixthtone.com" to 3,
    )

    @Volatile
    private var runtimeOverride: Map<String, Int>? = null

    /**
     * 查询某 host 的 trustScore。未命中返回 0。
     *
     * @param host 已归一化的 host（去 `www.` + 小写），由调用方（[AnomalyWebEnricher.extractHost]）保证。
     */
    fun resolveTrustScore(host: String): Int {
        if (host.isBlank()) return 0
        val source = runtimeOverride ?: DEFAULT_AUTHORITATIVE_HOSTS
        // 命中整域：直接返回；命中子域（例如 news.bbc.co.uk）：按后缀匹配最长 host
        source[host]?.let { return it }
        var bestLen = 0
        var best = 0
        for ((k, v) in source) {
            if (host.endsWith(".$k") && k.length > bestLen) {
                bestLen = k.length
                best = v
            }
        }
        return best
    }

    /**
     * 运行时覆盖默认白名单（远端配置/调试面板用）。传 null 恢复默认。
     *
     * 期望由上层在拉取到远端配置成功后一次性覆盖；拉取失败不应调用此方法，从而回退到
     * [DEFAULT_AUTHORITATIVE_HOSTS]。
     */
    fun setRuntimeOverride(override: Map<String, Int>?) {
        runtimeOverride = override?.takeIf { it.isNotEmpty() }
    }
}
