package com.xmankevin.lightspot.test.guard

import java.io.File

/**
 * 源码守卫小库。新守卫须走这里读文件，禁止各测自己猜 `src/` vs `app/src/`。
 * 阶段 6 才强制旧守卫迁入；本 change 新增守卫必须引用本对象。
 */
object SourceGuard {
    const val MAIN_JAVA = "app/src/main/java/com/xmankevin/lightspot"
    const val DEBUG_JAVA = "app/src/debug/java/com/xmankevin/lightspot"

    /** allowlist 里 debug 源集条目的前缀：`debug:ui/screens/debug/HdrVerificationActivity.kt`。 */
    const val DEBUG_SOURCE_SET_PREFIX = "debug:"

    fun repoRoot(): File {
        val cwd = File(requireNotNull(System.getProperty("user.dir")) { "user.dir" }).canonicalFile
        val candidates = listOf(
            cwd,
            cwd.parentFile,
            File(cwd, "app").parentFile,
        )
        return candidates.firstOrNull { File(it, "app/src/main/java/com/xmankevin/lightspot").isDirectory }
            ?: error("找不到仓库根（cwd=$cwd）")
    }

    fun mainJavaRoot(): File = File(repoRoot(), MAIN_JAVA)

    fun debugJavaRoot(): File = File(repoRoot(), DEBUG_JAVA)

    /** debug 源集全部 kt；不存在时返回空（守卫须同时扫 main + debug 的 Activity 入口）。 */
    fun listDebugKotlin(): List<File> {
        val root = debugJavaRoot()
        if (!root.isDirectory) return emptyList()
        return root.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
    }

    /**
     * main + debug 相对路径；debug 条目带 [DEBUG_SOURCE_SET_PREFIX]，与 allowlist 写法一致。
     */
    fun relativePathsAcrossSourceSets(predicate: (rel: String, text: String) -> Boolean): Set<String> {
        val debugRoot = debugJavaRoot()
        val debugHits = listDebugKotlin().mapNotNull { file ->
            val rel = DEBUG_SOURCE_SET_PREFIX + file.relativeTo(debugRoot).path.replace('\\', '/')
            if (predicate(rel, KotlinAst.codeOnly(file, bulk = true))) rel else null
        }
        return relativePaths(predicate) + debugHits
    }

    /** 读 allowlist 条目：`debug:` 前缀读 debug 源集，否则读 main（含拆分族）。 */
    fun readSourceSetEntry(entry: String): String {
        if (!entry.startsWith(DEBUG_SOURCE_SET_PREFIX)) return readFamily(entry)
        val rel = entry.removePrefix(DEBUG_SOURCE_SET_PREFIX)
        val file = File(debugJavaRoot(), rel)
        require(file.isFile) { "找不到 debug 源集文件 $rel（守卫路径过期）" }
        return KotlinAst.codeOnly(file)
    }

    /**
     * 精确定位：路径必须真实存在。搬家后守卫路径要跟着改，禁止靶文件名全树兜底把过期路径「救活」。
     */
    fun locate(relativeFromLightspot: String): File {
        val rel = normalizeRel(relativeFromLightspot)
        val file = File(mainJavaRoot(), rel)
        if (!file.isFile && rel.startsWith("ui/unified/") && rel.count { it == '/' } == 2) {
            // unified 内部按 glass/ fade/ chrome/ hdr/ 分层，视为同一族：只在 ui/unified 子树内按唯一文件名解析。
            val name = rel.substringAfterLast('/')
            val inUnified = File(mainJavaRoot(), "ui/unified").walkTopDown()
                .filter { it.isFile && it.name == name }
                .toList()
            if (inUnified.size == 1) return inUnified.single()
        }
        require(file.isFile) {
            val name = rel.substringAfterLast('/')
            val hints = mainJavaRoot().walkTopDown()
                .filter { it.isFile && it.name == name }
                .map { it.relativeTo(mainJavaRoot()).path }
                .toList()
            "找不到 $rel（守卫路径过期；同名文件：$hints）"
        }
        return file
    }

    /**
     * 只读目标文件本身。正向 `contains` 断言必须指向符号真实所在的文件；
     * 需要扫拆分族时显式调用 [readFamily] 并在断言里写明族名。
     * 默认去掉注释：注释里提到符号不能让正向断言通过。要锁注释/KDoc 约定用 [readRaw]。
     */
    fun read(relativeFromLightspot: String): String = readExact(relativeFromLightspot)

    fun readExact(relativeFromLightspot: String): String = KotlinAst.codeOnly(locate(relativeFromLightspot))

    /** 含注释原文；仅限守卫本意就是锁注释、KDoc 或文档约定。 */
    fun readRaw(relativeFromLightspot: String): String = locate(relativeFromLightspot).readText()

    fun exists(relativeFromLightspot: String): Boolean =
        File(mainJavaRoot(), normalizeRel(relativeFromLightspot)).isFile

    /** 读目标文件及其同目录拆分族（[ArticleScreen]→[ArticleOverflow*]、[MainActivity]→[LightSpotApp*]）。仅供禁止性断言（forbid*）或显式族级锁使用。 */
    fun readFamily(relativeFromLightspot: String): String {
        val primary = locate(relativeFromLightspot)
        val prefixes = familyPrefixes(primary.nameWithoutExtension)
        val dir = primary.parentFile ?: return KotlinAst.codeOnly(primary)
        val files = dir.walkTopDown()
            .maxDepth(2)
            .filter { it.isFile && it.extension == "kt" && prefixes.any { p -> it.nameWithoutExtension.startsWith(p) } }
            .sortedBy { it.path }
            .toList()
        if (files.isEmpty()) return KotlinAst.codeOnly(primary)
        return SourceMatch.register(files.joinToString("\n") { KotlinAst.codeOnly(it) })
    }

    fun listUnder(relativeDir: String): List<File> {
        val dir = File(mainJavaRoot(), relativeDir)
        require(dir.isDirectory) { "找不到目录 $relativeDir" }
        return dir.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
    }

    private fun normalizeRel(relativeFromLightspot: String): String {
        var rel = relativeFromLightspot.removePrefix("/").replace('\\', '/')
        rel = rel.removePrefix("app/src/main/java/com/xmankevin/lightspot/")
        rel = rel.removePrefix("src/main/java/com/xmankevin/lightspot/")
        rel = rel.removePrefix("java/com/xmankevin/lightspot/")
        val marker = "/com/xmankevin/lightspot/"
        val idx = rel.indexOf(marker)
        if (idx >= 0) rel = rel.substring(idx + marker.length)
        return rel
    }

    private fun familyPrefixes(stem: String): List<String> = when (stem) {
        "MainActivity" -> listOf("MainActivity", "LightSpotApp")
        "ArticleScreen" -> listOf(
            "ArticleScreen",
            "ArticleOverflow",
            "ArticleChrome",
            "ArticleFullscreen",
            "ArticleBlock",
            "FullscreenGallery",
        )
        "HomeViewModel" -> listOf("HomeViewModel", "HomeRetry", "HomeFeed", "HomeInbox")
        "InferenceTaskDetailPane" -> listOf("InferenceTaskDetail")
        "InferenceTaskCoordinator" -> listOf("InferenceTaskCoordinator")
        "InferenceTaskListScreen" -> listOf("InferenceTaskList")
        "InferenceTaskListViewModel" -> listOf("InferenceTaskList")
        "HomeScreen" -> listOf("HomeScreen", "HomeForegroundPipeline")
        "PreVecScheduler" -> listOf("PreVecScheduler", "PreVecKeepAlive", "PreVecAlarm", "PreVecRun")
        "UnifiedButton" -> listOf("UnifiedButton", "UnifiedBackToTop", "UnifiedGlassSurface")
        "LightSpotHomeTabPagerLayers" -> listOf(
            "LightSpotHomeTab",
            "LightSpotPodcastTab",
            "HomeNewsL2",
            "ResizablePane",
        )
        "NativeArticleRenderer" -> listOf("NativeArticle", "ArticleImage", "ArticleBody")
        "LlmTaskRouter" -> listOf("LlmTaskRouter", "LlmOnDeviceGenerate", "LlmCapabilityPrompt", "LlmEngineLoad")
        else -> listOf(stem)
    }

    fun readAll(vararg relativeFromLightspot: String): List<String> =
        relativeFromLightspot.map { read(it) }

    fun listMainKotlin(): List<File> =
        mainJavaRoot().walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()

    fun lineCount(file: File): Int = file.useLines { it.count() }

    fun lineBudget(relativeFromLightspot: String, maxLines: Int, label: String = relativeFromLightspot) {
        val n = lineCount(locate(relativeFromLightspot))
        check(n <= maxLines) { "$label 行数 $n 超过上限 $maxLines" }
    }

    fun forbidImport(source: String, importFqn: String, label: String = importFqn) {
        val needle = "import $importFqn"
        check(!source.contains(needle)) { "$label 禁止 import $importFqn" }
    }

    fun forbidCall(source: String, token: String, label: String = token) {
        check(!source.contains(token)) { "$label 禁止出现 $token" }
    }

    fun requireContains(source: String, token: String, label: String = token) {
        check(source.contains(token)) { "$label 必须包含 $token" }
    }

    fun hitsOutsideAllowlist(
        files: List<File>,
        pattern: Regex,
        allowlistRelative: Set<String>,
    ): List<String> {
        val root = mainJavaRoot()
        val violations = mutableListOf<String>()
        for (file in files) {
            val rel = file.relativeTo(root).path.replace('\\', '/')
            if (rel in allowlistRelative) continue
            val text = KotlinAst.codeOnly(file, bulk = true)
            val hits = pattern.findAll(text).map { it.value }.distinct().toList()
            if (hits.isNotEmpty()) {
                violations += "$rel: ${hits.joinToString(", ")}"
            }
        }
        return violations
    }

    fun allowlistEqualsExact(actual: Set<String>, frozen: Set<String>, label: String) {
        val extra = actual - frozen
        val missing = frozen - actual
        check(extra.isEmpty() && missing.isEmpty()) {
            buildString {
                append(label)
                if (extra.isNotEmpty()) append("\n多出：").append(extra.sorted().joinToString())
                if (missing.isNotEmpty()) append("\n少了：").append(missing.sorted().joinToString())
            }
        }
    }

    fun relativePaths(predicate: (rel: String, text: String) -> Boolean): Set<String> {
        val root = mainJavaRoot()
        return listMainKotlin().mapNotNull { file ->
            val rel = file.relativeTo(root).path.replace('\\', '/')
            if (predicate(rel, KotlinAst.codeOnly(file, bulk = true))) rel else null
        }.toSet()
    }

    fun repoFile(relativeFromRepo: String): File = File(repoRoot(), relativeFromRepo)

    /** 按压 chrome 已拆文件；源码锁须读整族，禁止只扫主文件漏符号。 */
    fun readUnifiedInteractiveChromeFamily(): String {
        val dir = File(mainJavaRoot(), "ui/unified")
        return dir.walkTopDown()
            .filter { it.isFile && it.name.startsWith("UnifiedInteractiveChrome") && it.extension == "kt" }
            .sortedBy { it.name }
            .joinToString("\n") { KotlinAst.codeOnly(it) }
            .let(SourceMatch::register)
    }
}
