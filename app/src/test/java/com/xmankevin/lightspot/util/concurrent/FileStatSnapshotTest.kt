package com.xmankevin.lightspot.util.concurrent

import com.xmankevin.lightspot.test.guard.KotlinAst
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtCallableReferenceExpression
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * 正文小图缓存清理闪退（TimSort 比较规则自相矛盾）：排序时现读文件时间，别的线程同时刷新时间就会抛。
 * 缓存目录按时间排序一律先定格。
 */
class FileStatSnapshotTest {

    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun `sorts by the time read once before sorting`() {
        val old = tmp.newFile("old").apply { writeText("a"); setLastModified(1_000_000L) }
        val mid = tmp.newFile("mid").apply { writeText("bb"); setLastModified(2_000_000L) }
        val new = tmp.newFile("new").apply { writeText("ccc"); setLastModified(3_000_000L) }
        val files = listOf(new, old, mid)

        assertEquals(listOf(old, mid, new), files.sortedByLastModifiedSnapshot())
        assertEquals(listOf(new, mid, old), files.sortedByLastModifiedSnapshotDescending())
        assertEquals(listOf(3L, 1L, 2L), files.statSnapshots().map { it.bytes })
    }

    @Test
    fun `sort comparators never read lastModified live`() {
        val sorters = setOf(
            "sortedBy", "sortedByDescending", "sortBy", "sortByDescending",
            "sortedWith", "sortWith", "compareBy", "compareByDescending", "thenBy", "thenByDescending",
        )
        val offenders = KotlinAst.mainFiles().flatMap { (path, file) ->
            KotlinAst.collect<KtCallExpression>(file)
                .filter { it.calleeExpression?.text in sorters }
                .filter { call ->
                    val args = call.valueArguments.mapNotNull { it.getArgumentExpression() } +
                        call.lambdaArguments.mapNotNull { it.getLambdaExpression() }
                    args.any { arg ->
                        KotlinAst.collect<KtCallExpression>(arg).any { it.calleeExpression?.text == "lastModified" } ||
                            KotlinAst.collect<KtCallableReferenceExpression>(arg)
                                .any { it.callableReference.getReferencedName() == "lastModified" }
                    }
                }
                .map { "$path: ${it.text}" }
        }
        assertTrue("按文件时间排序须先定格（sortedByLastModifiedSnapshot / statSnapshots）：$offenders", offenders.isEmpty())
    }
}
