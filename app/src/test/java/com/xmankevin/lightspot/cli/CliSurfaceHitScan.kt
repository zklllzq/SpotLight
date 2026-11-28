package com.xmankevin.lightspot.cli

import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard

import java.io.File

/**
 * Screen / business 层可点 Unified 必须挂号；命中字面量必须能对上目录或动态前缀。
 * 启动页在暖机前，不进目录。
 */
object CliSurfaceHitScan {
    private val interactive = listOf(
        "UnifiedCapsuleButton",
        "UnifiedCircleButton",
        "UnifiedSwitch",
        "UnifiedTag",
        "UnifiedSlider",
        "UnifiedIntSlider",
        "UnifiedSearchField",
        "UnifiedFormField",
        "UnifiedMenuSettingRow",
        "UnifiedCard",
        "UnifiedMenuItem",
        "UnifiedPanel",
    )
    private val callPat = Regex("(" + interactive.joinToString("|") + """)\s*\(""")
    private val idPat = Regex(
        """cliId\s*=|cliHit\(|generateCliId\s*=|trailingCliId\s*=|backCliHitId\s*=|backToTopCliId\s*=|dismissCliId\s*=|confirmCliId\s*=""",
    )
    private val clickPat = Regex("""onClick\s*=|onCheckedChange\s*=|onValueChange\s*=|onCommit\s*=|onSearch\s*=""")
    private val literalPat = Regex("""(?:cliId|generateCliId|trailingCliId|backCliHitId|backToTopCliId|dismissCliId|confirmCliId)\s*=\s*"([^"]+)"""")
    private val hitLitPat = Regex("""cliHit\("([^"]+)"""")

    private val allowLiterals = setOf(
        "dialog.confirm",
        "dialog.dismiss",
        "podcast.add",
        "settings.topic.more",
        "home.refresh",
        "article.menu",
        "settings.cloud.deepseek.field",
        "settings.cloud.volc.field",
        "settings.rss.add.url",
        "settings.rss.update.url",
        "article.card._probe",
    )

    fun roots(): List<File> = listOf(
        SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/screens"),
        SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/business"),
        SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/components"),
        SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/screens"),
        SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/business"),
        SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/components"),
        SourceGuard.repoFile("app/src/debug/java/com/xmankevin/lightspot/ui/screens"),
    ).filter { it.isDirectory }

    fun kotlinFiles(): List<File> = roots().flatMap { root ->
        root.walkTopDown().filter { it.extension == "kt" }.toList()
    }.filterNot { it.path.contains("/startup/") }

    fun interactiveWithoutCliId(): List<String> {
        val missing = mutableListOf<String>()
        kotlinFiles().forEach { file ->
            val text = file.readCode()
            callPat.findAll(text).forEach { match ->
                val start = match.range.first
                val chunk = extractCall(text, start) ?: return@forEach
                if (!clickPat.containsMatchIn(chunk)) return@forEach
                if (Regex("""onClick\s*=\s*\{\s*\}""").containsMatchIn(chunk)) return@forEach
                if (idPat.containsMatchIn(chunk)) return@forEach
                val line = text.substring(0, start).count { it == '\n' } + 1
                missing += "${file.name}:$line:${match.groupValues[1]}"
            }
        }
        return missing
    }

    fun orphanLiterals(): List<String> {
        val catalog = CliCatalog.byId.keys
        val prefixes = CliProductSurface.instancePrefixes
        val orphans = mutableListOf<String>()
        kotlinFiles().forEach { file ->
            val text = file.readCode()
            (literalPat.findAll(text) + hitLitPat.findAll(text)).forEach { match ->
                val id = match.groupValues[1]
                if (id.isBlank() || id in allowLiterals) return@forEach
                val covered = id in catalog ||
                    prefixes.any { id.startsWith(it) || id + "." == it } ||
                    catalog.any { id.startsWith("$it.") || it.startsWith("$id.") } ||
                    CliUserPath.resolve(id, CliUserPath.sampleArgs(id)) != null
                if (!covered) orphans += "${file.name}:$id"
            }
        }
        return orphans.distinct()
    }

    private fun extractCall(text: String, start: Int): String? {
        val open = text.indexOf('(', start)
        if (open < 0) return null
        var depth = 0
        for (i in open until minOf(text.length, open + 4000)) {
            when (text[i]) {
                '(' -> depth++
                ')' -> {
                    depth--
                    if (depth == 0) return text.substring(start, i + 1)
                }
            }
        }
        return null
    }
}
