package com.xmankevin.lightspot.cli

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class CliArticleMenuInsightGuardTest {

    @Test
    fun articleScreenHasNoNewInsightEnqueueChannel() {
        val file = listOf(
            SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/screens/ArticleScreen.kt"),
            SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/screens/ArticleScreen.kt"),
        ).first { it.isFile }
        val text = file.readCode()
        val calls = text.lineSequence().filter { line ->
            val t = line.trimStart()
            !t.startsWith("//") && t.hasCode("scheduleAiInsightForFeedItems(")
        }.toList()
        assertTrue("文章页不得新增速览入队调用: $calls", calls.isEmpty())
        assertTrue(file.readText().contains("仅由首页"))
    }
}
