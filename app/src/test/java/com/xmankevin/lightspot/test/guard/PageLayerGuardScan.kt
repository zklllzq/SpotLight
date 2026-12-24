package com.xmankevin.lightspot.test.guard

import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtConstantExpression
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression
import java.io.File

/** 业务 UI 层与页面层扫描：不含纯视觉层 `ui/unified/`。 */
internal object PageLayerGuardScan {

    fun isPageLayer(rel: String): Boolean =
        rel.startsWith("ui/") && !rel.startsWith("ui/unified/") && !rel.startsWith("ui/theme/")

    fun pageFiles(): List<Pair<String, File>> {
        val root = SourceGuard.mainJavaRoot()
        return SourceGuard.listMainKotlin()
            .map { file -> file.relativeTo(root).path.replace('\\', '/') to file }
            .filter { (rel, _) -> isPageLayer(rel) }
    }

    fun countCalls(file: File, names: Set<String>): Int {
        val tree = KotlinAst.parse(file)
        return KotlinAst.collect<KtCallExpression>(tree).count { call ->
            call.calleeExpression?.text in names
        }
    }

    fun countHexColor(file: File): Int {
        val tree = KotlinAst.parse(file)
        return KotlinAst.collect<KtCallExpression>(tree).count { call ->
            call.calleeExpression?.text == "Color" &&
                call.valueArguments.any { arg ->
                    arg.text.contains("0x", ignoreCase = true)
                }
        }
    }

    fun countSpLiterals(file: File): Int {
        val tree = KotlinAst.parse(file)
        return KotlinAst.collect<KtDotQualifiedExpression>(tree).count { expr ->
            expr.selectorExpression?.text == "sp" &&
                expr.receiverExpression is KtConstantExpression
        }
    }

    fun freezeMismatches(live: Map<String, Int>, frozen: Map<String, Int>): List<String> {
        val extras = (live.keys - frozen.keys).sorted().map { "$it 新增 ${live.getValue(it)}，冻结清单没有" }
        val missing = (frozen.keys - live.keys).sorted().map { "$it 冻结 ${frozen.getValue(it)}，现已为 0，应从清单删除" }
        val grown = frozen.keys.intersect(live.keys).sorted().mapNotNull { key ->
            val now = live.getValue(key)
            val old = frozen.getValue(key)
            when {
                now > old -> "$key $old -> $now，只许删或减"
                now < old -> "$key $old -> $now，次数已减少，须同步改冻结清单"
                else -> null
            }
        }
        return extras + missing + grown
    }
}
