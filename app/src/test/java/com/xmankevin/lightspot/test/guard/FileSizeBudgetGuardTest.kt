package com.xmankevin.lightspot.test.guard

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * item 51 · 2026-09-16 用户拍板「登记值 = 目标」：
 * - [FileSizeBudgetTarget] 里的数是目标（实测 × 0.9），超过即红，达到后只许再减；
 * - 任意主源集文件绝对上限 [AbsoluteMaxFileLines]；>1200 行的文件必须登记目标；
 * - 新文件不再卡 500。
 * 禁止为过线机械拆 A/B/Part 文件；行数只能靠所有权真拆（见 plan §60 B 批）。
 */
class FileSizeBudgetGuardTest {

    @Test
    fun registeredFiles_meetTarget() {
        val root = SourceGuard.mainJavaRoot()
        val overTarget = mutableListOf<String>()
        for ((rel, target) in FileSizeBudgetTarget) {
            val file = root.resolve(rel)
            assertTrue("登记目标指向不存在的文件：$rel", file.isFile)
            val lines = SourceGuard.lineCount(file)
            if (lines > target) overTarget += "$rel: $lines 行 > 目标 $target（+${lines - target}）"
        }
        assertTrue(
            "未达目标 ${overTarget.size}/${FileSizeBudgetTarget.size}：\n" + overTarget.joinToString("\n"),
            overTarget.isEmpty(),
        )
    }

    @Test
    fun noFileAbove1700_andEveryHugeFileHasTarget() {
        val root = SourceGuard.mainJavaRoot()
        val overAbsolute = mutableListOf<String>()
        val hugeMissingTarget = mutableListOf<String>()
        for (file in SourceGuard.listMainKotlin()) {
            val rel = file.relativeTo(root).path.replace('\\', '/')
            val lines = SourceGuard.lineCount(file)
            if (lines > AbsoluteMaxFileLines) overAbsolute += "$rel: $lines 行，超过绝对上限 $AbsoluteMaxFileLines"
            if (lines > 1200 && rel !in FileSizeBudgetTarget) hugeMissingTarget += "$rel: $lines"
        }
        assertTrue("超过绝对上限：\n" + overAbsolute.joinToString("\n"), overAbsolute.isEmpty())
        assertTrue(">1200 行必须登记目标：\n" + hugeMissingTarget.joinToString("\n"), hugeMissingTarget.isEmpty())
    }

    @Test
    fun noMechanicalSplitFileNames() {
        val root = SourceGuard.mainJavaRoot()
        val suspicious = SourceGuard.listMainKotlin()
            .map { it.relativeTo(root).path.replace('\\', '/') }
            .filter { rel ->
                val stem = rel.substringAfterLast('/').removeSuffix(".kt")
                Regex("""(Part\d*|Ext\d*|More|Rest|Misc|Impl\d+|\d)$""").containsMatchIn(stem) &&
                    stem !in MechanicalSplitNameAllowlist
            }
        assertTrue("疑似机械拆分命名（按所有权拆，不许 Part/Ext/数字后缀）：$suspicious", suspicious.isEmpty())
    }
}

/** 历史命名里带数字/后缀但确有领域含义的文件；只许删。 */
internal val MechanicalSplitNameAllowlist: Set<String> = setOf(
    "LightSpotAppBackAndL2",
    "ConfigImportStreamKeysA",
    "ConfigImportStreamKeysB",
)
