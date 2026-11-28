package com.xmankevin.lightspot.test.guard

import org.jetbrains.kotlin.com.intellij.psi.PsiElement
import org.jetbrains.kotlin.com.intellij.psi.util.PsiTreeUtil
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtArrayAccessExpression
import org.jetbrains.kotlin.psi.KtBinaryExpression
import org.jetbrains.kotlin.psi.KtBlockExpression
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtClassBody
import org.jetbrains.kotlin.psi.KtExpression
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtFunctionLiteral
import org.jetbrains.kotlin.psi.KtIfExpression
import org.jetbrains.kotlin.psi.KtLambdaArgument
import org.jetbrains.kotlin.psi.KtLambdaExpression
import org.jetbrains.kotlin.psi.KtNameReferenceExpression
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.KtParameter
import org.jetbrains.kotlin.psi.KtParenthesizedExpression
import org.jetbrains.kotlin.psi.KtProperty
import org.jetbrains.kotlin.psi.KtQualifiedExpression
import org.jetbrains.kotlin.psi.KtReturnExpression
import org.jetbrains.kotlin.psi.KtStringTemplateExpression
import org.jetbrains.kotlin.psi.KtValueArgument

/**
 * 识别「对源码文本做 `contains("…")` / `"…" in 源码`」的断言：接收者沿局部变量、本文件辅助函数、
 * 保持字符串的变换（`substringAfter` / `functionTail` / 拼接…）追溯到读源入口即算源码。
 * 源码断言须用 [hasCode] / [hasText]（见 [SourceMatch]）。
 */
object SourceReceiverAnalyzer {

    class Site(val call: PsiElement, val needle: KtStringTemplateExpression, val receiver: KtExpression, val infixIn: Boolean)

    private val SourceGuardReaders = setOf(
        "read", "readExact", "readFamily", "readSourceSetEntry", "readUnifiedInteractiveChromeFamily",
    )
    private val AstReaders = setOf("functionTail", "functionSpan", "codeOnly")
    private val StringPreserving = setOf(
        "substringAfter", "substringBefore", "substringAfterLast", "substringBeforeLast", "substring",
        "trim", "trimStart", "trimEnd", "trimIndent", "orEmpty", "takeIf", "takeUnless", "also", "apply",
    )
    private val ElementIterating = setOf("forEach", "all", "any", "none", "filter", "count", "first", "firstOrNull", "single")

    fun sites(file: KtFile): List<Site> {
        val out = mutableListOf<Site>()
        KotlinAst.collect<KtCallExpression>(file).forEach { call ->
            if (call.calleeExpression?.text != "contains" || call.valueArguments.size != 1) return@forEach
            val needle = call.valueArguments[0].getArgumentExpression() as? KtStringTemplateExpression ?: return@forEach
            val qualified = call.parent as? KtQualifiedExpression ?: return@forEach
            if (qualified.selectorExpression != call) return@forEach
            if (isSource(qualified.receiverExpression, 0)) out += Site(call, needle, qualified.receiverExpression, false)
        }
        KotlinAst.collect<KtBinaryExpression>(file).forEach { bin ->
            if (bin.operationToken != KtTokens.IN_KEYWORD && bin.operationToken != KtTokens.NOT_IN) return@forEach
            val needle = bin.left as? KtStringTemplateExpression ?: return@forEach
            val right = bin.right ?: return@forEach
            if (isSource(right, 0)) out += Site(bin, needle, right, true)
        }
        return out
    }

    fun isSource(expr: KtExpression?, depth: Int): Boolean {
        if (expr == null || depth > 10) return false
        return when (expr) {
            is KtParenthesizedExpression -> isSource(expr.expression, depth + 1)
            is KtQualifiedExpression -> qualifiedIsSource(expr, depth)
            is KtCallExpression -> localFunctionReturnsSource(expr, depth)
            is KtNameReferenceExpression -> referenceIsSource(expr, depth)
            is KtIfExpression -> branchIsSource(expr.then, depth) || branchIsSource(expr.`else`, depth)
            is KtArrayAccessExpression -> elementIsSource(expr.arrayExpression, depth + 1)
            is KtBlockExpression -> isSource(expr.statements.lastOrNull(), depth + 1)
            is KtBinaryExpression -> when (expr.operationToken) {
                KtTokens.PLUS, KtTokens.ELVIS -> isSource(expr.left, depth + 1) || isSource(expr.right, depth + 1)
                else -> false
            }
            else -> false
        }
    }

    private fun qualifiedIsSource(expr: KtQualifiedExpression, depth: Int): Boolean {
        val receiver = expr.receiverExpression
        val selector = expr.selectorExpression
        val call = selector as? KtCallExpression
        val name = call?.calleeExpression?.text ?: selector?.text ?: return false
        val receiverName = receiver.text.substringAfterLast('.')
        return when {
            receiverName == "SourceGuard" && name in SourceGuardReaders -> true
            receiverName == "KotlinAst" && name in AstReaders -> true
            name == "readCode" -> readsKotlinFile(receiver)
            name in StringPreserving -> isSource(receiver, depth + 1)
            name == "let" || name == "run" -> {
                val last = call?.lambdaLastExpression() ?: return false
                val lastCall = (last as? KtQualifiedExpression)
                val astCall = lastCall?.selectorExpression as? KtCallExpression
                if (lastCall != null && lastCall.receiverExpression.text == "KotlinAst" &&
                    astCall?.calleeExpression?.text in AstReaders
                ) {
                    val firstArg = astCall?.valueArguments?.firstOrNull()?.getArgumentExpression()?.text
                    val param = call.lambdaArguments.firstOrNull()?.getLambdaExpression()?.valueParameters?.firstOrNull()?.name ?: "it"
                    if (firstArg == param) isSource(receiver, depth + 1) else isSource(last, depth + 1)
                } else {
                    isSource(last, depth + 1)
                }
            }
            name == "joinToString" -> call?.lambdaLastExpression()?.let { isSource(it, depth + 1) } == true ||
                elementIsSource(receiver, depth + 1)
            else -> false
        }
    }

    private fun branchIsSource(branch: KtExpression?, depth: Int): Boolean = isSource(branch, depth + 1)

    /** `readCode()` 只对 `.kt` 去注释；接收者里写死的文件名全不是 `.kt`（md / kts / xml…）就不算源码。 */
    private fun readsKotlinFile(receiver: KtExpression): Boolean {
        val texts = mutableListOf(receiver.text)
        KotlinAst.collect<KtNameReferenceExpression>(receiver).forEach { ref ->
            findProperty(ref, ref.getReferencedName())?.let { texts += it.text }
        }
        KotlinAst.collect<KtCallExpression>(receiver).forEach { c ->
            localFunction(c)?.let { texts += it.text }
        }
        val exts = texts.flatMap { fileExtensions(it) }
        if (exts.isNotEmpty()) return "kt" in exts
        val paths = texts.flatMap { t -> Regex("\"\\s*([^\"\\s]*/[^\"\\s]*)\\s*\"").findAll(t).map { it.groupValues[1] }.toList() }
        return paths.isEmpty() || paths.any { it.endsWith(".kt") || !it.substringAfterLast('/').contains('.') && it.contains("/java/") }
    }

    private fun fileExtensions(text: String): List<String> =
        Regex("\"\\s*[^\"\\s]*\\.([A-Za-z]{1,12})\\s*\"").findAll(text).map { it.groupValues[1] }.toList()

    private fun localFunction(call: KtCallExpression): KtNamedFunction? {
        val name = call.calleeExpression?.text ?: return null
        return KotlinAst.collect<KtNamedFunction>(call.containingFile as KtFile)
            .firstOrNull { it.name == name && it.receiverTypeReference == null }
    }

    private fun localFunctionReturnsSource(call: KtCallExpression, depth: Int): Boolean {
        val name = call.calleeExpression?.text ?: return false
        val fn = (call.containingFile as KtFile).let { KotlinAst.collect<KtNamedFunction>(it) }
            .firstOrNull { it.name == name && it.receiverTypeReference == null } ?: return false
        val argExts = call.valueArgumentList?.text?.let { fileExtensions(it) }.orEmpty()
        if (argExts.isNotEmpty() && "kt" !in argExts) return false
        val returnsString = fn.typeReference?.text?.removeSuffix("?") == "String"
        if (returnsString && call.valueArguments.any { isSource(it.getArgumentExpression(), depth + 1) }) return true
        fn.bodyExpression?.let { body ->
            if (body !is KtBlockExpression) return isSource(body, depth + 1)
            return KotlinAst.collect<KtReturnExpression>(body).any { isSource(it.returnedExpression, depth + 1) }
        }
        return false
    }

    private fun referenceIsSource(ref: KtNameReferenceExpression, depth: Int): Boolean {
        val name = ref.getReferencedName()
        if (name == "it") return implicitItIsSource(ref, depth)
        lambdaParameter(ref, name)?.let { return it.second.let { p -> lambdaParameterIsSource(p, depth) } }
        findProperty(ref, name)?.let { prop ->
            prop.initializer?.let { return isSource(it, depth + 1) }
            prop.delegateExpression?.let { d ->
                return (d as? KtCallExpression)?.lambdaLastExpression()?.let { isSource(it, depth + 1) } == true
            }
            prop.getter?.bodyExpression?.let { return isSource(it, depth + 1) }
            return false
        }
        functionParameter(ref, name)?.let { (fn, index) -> return callersPassSource(fn, index, name, depth) }
        return false
    }

    private fun lambdaParameter(ref: PsiElement, name: String): Pair<KtFunctionLiteral, KtParameter>? {
        var cur: PsiElement? = ref.parent
        while (cur != null) {
            if (cur is KtFunctionLiteral) {
                cur.valueParameters.firstOrNull { it.name == name }?.let { return cur to it }
            }
            cur = cur.parent
        }
        return null
    }

    private fun lambdaParameterIsSource(param: KtParameter, depth: Int): Boolean {
        val literal = param.parent?.parent as? KtFunctionLiteral ?: return false
        val call = lambdaOwnerCall(literal) ?: return false
        val callee = call.calleeExpression?.text
        val index = literal.valueParameters.indexOf(param)
        if (callee in setOf("relativePaths", "relativePathsAcrossSourceSets") && index == 1) return true
        if (callee in setOf("let", "also", "takeIf", "takeUnless") && literal.valueParameters.size == 1) {
            val q = call.parent as? KtQualifiedExpression ?: return false
            return isSource(q.receiverExpression, depth + 1)
        }
        if (callee in ElementIterating && literal.valueParameters.size == 1) {
            val q = call.parent as? KtQualifiedExpression ?: return false
            return elementIsSource(q.receiverExpression, depth + 1)
        }
        return false
    }

    private fun implicitItIsSource(ref: KtNameReferenceExpression, depth: Int): Boolean {
        val literal = PsiTreeUtil.getParentOfType(ref, KtFunctionLiteral::class.java) ?: return false
        if (literal.valueParameters.isNotEmpty()) return false
        val call = lambdaOwnerCall(literal) ?: return false
        val q = call.parent as? KtQualifiedExpression ?: return false
        return when (call.calleeExpression?.text) {
            "let", "run", "also", "apply", "takeIf" -> isSource(q.receiverExpression, depth + 1)
            in ElementIterating -> elementIsSource(q.receiverExpression, depth + 1)
            else -> false
        }
    }

    private fun elementIsSource(collection: KtExpression?, depth: Int): Boolean {
        if (collection == null || depth > 10) return false
        return when (collection) {
            is KtCallExpression -> when (collection.calleeExpression?.text) {
                "listOf", "setOf", "arrayOf", "sequenceOf" -> collection.valueArguments.any { isSource(it.getArgumentExpression(), depth + 1) }
                else -> false
            }
            is KtQualifiedExpression -> {
                val call = collection.selectorExpression as? KtCallExpression
                when (call?.calleeExpression?.text) {
                    "readAll" -> collection.receiverExpression.text.substringAfterLast('.') == "SourceGuard"
                    "map", "mapNotNull" -> call.lambdaLastExpression()?.let { isSource(it, depth + 1) } == true
                    "flatMap" -> call.lambdaLastExpression()?.let { elementIsSource(it, depth + 1) } == true
                    "lines", "lineSequence" -> isSource(collection.receiverExpression, depth + 1)
                    "filter", "filterNot", "toList", "toSet", "sorted", "distinct" -> elementIsSource(collection.receiverExpression, depth + 1)
                    else -> false
                }
            }
            is KtNameReferenceExpression -> findProperty(collection, collection.getReferencedName())
                ?.initializer?.let { elementIsSource(it, depth + 1) } == true
            else -> false
        }
    }

    private fun findProperty(ref: PsiElement, name: String): KtProperty? {
        var cur: PsiElement? = ref.parent
        while (cur != null) {
            val scope = when (cur) {
                is KtBlockExpression -> cur.statements
                is KtClassBody -> cur.properties
                is KtFile -> cur.declarations
                else -> null
            }
            scope?.filterIsInstance<KtProperty>()?.lastOrNull {
                it.name == name && (cur !is KtBlockExpression || it.textRange.startOffset < ref.textRange.startOffset)
            }?.let { return it }
            cur = cur.parent
        }
        return null
    }

    private fun functionParameter(ref: PsiElement, name: String): Pair<KtNamedFunction, Int>? {
        val fn = PsiTreeUtil.getParentOfType(ref, KtNamedFunction::class.java) ?: return null
        val index = fn.valueParameters.indexOfFirst { it.name == name }
        return if (index >= 0) fn to index else null
    }

    private fun callersPassSource(fn: KtNamedFunction, index: Int, name: String, depth: Int): Boolean {
        val file = fn.containingFile as KtFile
        return KotlinAst.collect<KtCallExpression>(file)
            .filter { it.calleeExpression?.text == fn.name }
            .any { call ->
                val arg = call.valueArguments.firstOrNull { it.getArgumentName()?.asName?.asString() == name }
                    ?: call.valueArguments.filter { it.getArgumentName() == null }.getOrNull(index)
                isSource(arg?.getArgumentExpression(), depth + 1)
            }
    }

    private fun lambdaOwnerCall(literal: KtFunctionLiteral): KtCallExpression? {
        val lambda = literal.parent as? KtLambdaExpression ?: return null
        return when (val p = lambda.parent) {
            is KtLambdaArgument -> p.parent as? KtCallExpression
            is KtValueArgument -> PsiTreeUtil.getParentOfType(p, KtCallExpression::class.java)
            else -> null
        }
    }

    private fun KtCallExpression.lambdaLastExpression(): KtExpression? =
        lambdaArguments.firstOrNull()?.getLambdaExpression()?.bodyExpression?.statements?.lastOrNull()
}
