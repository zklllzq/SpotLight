package com.xmankevin.lightspot.test.guard

import org.jetbrains.kotlin.CoreEnvironmentDeprecation
import org.jetbrains.kotlin.K1Deprecation
import org.jetbrains.kotlin.cli.common.environment.setIdeaIoUseFallback
import org.jetbrains.kotlin.cli.common.messages.MessageCollector
import org.jetbrains.kotlin.cli.diagnosticFactoriesStorage
import org.jetbrains.kotlin.cli.extensionsStorage
import org.jetbrains.kotlin.compiler.plugin.CompilerPluginRegistrar
import org.jetbrains.kotlin.compiler.plugin.ExperimentalCompilerApi
import org.jetbrains.kotlin.diagnostics.KtRegisteredDiagnosticFactoriesStorage
import org.jetbrains.kotlin.cli.jvm.compiler.EnvironmentConfigFiles
import org.jetbrains.kotlin.cli.jvm.compiler.KotlinCoreEnvironment
import org.jetbrains.kotlin.com.intellij.openapi.util.Disposer
import org.jetbrains.kotlin.com.intellij.psi.PsiComment
import org.jetbrains.kotlin.com.intellij.psi.PsiElement
import org.jetbrains.kotlin.com.intellij.psi.util.PsiTreeUtil
import org.jetbrains.kotlin.config.CommonConfigurationKeys
import org.jetbrains.kotlin.config.CompilerConfiguration
import org.jetbrains.kotlin.config.MessageCollectorAccess
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtClass
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.KtModifierListOwner
import org.jetbrains.kotlin.psi.KtNameReferenceExpression
import org.jetbrains.kotlin.psi.KtPsiFactory
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * 语法结构守卫入口：按 Kotlin PSI 判断导入、调用、声明，注释与字符串字面量天然不参与。
 * 新守卫优先走本对象；[SourceGuard] 的 `contains` 文本扫描只许减、不许再新增。
 * 解析器与工程 Kotlin 同版本（`libs.kotlin.compiler.embeddable` 引 `version.ref = "kotlin"`）。
 */
object KotlinAst {

    private val psiFactory: KtPsiFactory by lazy { createPsiFactory() }

    /** 只做语法解析、不做类型分析，K1 环境够用；解析器换代时只改这一处。 */
    @OptIn(
        K1Deprecation::class,
        CoreEnvironmentDeprecation::class,
        CompilerConfiguration.Internals::class,
        MessageCollectorAccess::class,
        ExperimentalCompilerApi::class,
    )
    private fun createPsiFactory(): KtPsiFactory {
        setIdeaIoUseFallback()
        val configuration = CompilerConfiguration().apply {
            put(CommonConfigurationKeys.MESSAGE_COLLECTOR_KEY, MessageCollector.NONE)
            put(CommonConfigurationKeys.MODULE_NAME, "lightspot-guard")
            // createForProduction 要求先登记扩展与诊断存储；只做语法解析，两份都给空的。
            extensionsStorage = CompilerPluginRegistrar.ExtensionStorage()
            diagnosticFactoriesStorage = KtRegisteredDiagnosticFactoriesStorage()
        }
        val environment = KotlinCoreEnvironment.createForProduction(
            Disposer.newDisposable("KotlinAst"),
            configuration,
            EnvironmentConfigFiles.JVM_CONFIG_FILES,
        )
        return KtPsiFactory(environment.project, markGenerated = false)
    }

    private val cache = ConcurrentHashMap<String, KtFile>()

    fun parse(file: File): KtFile =
        cache.getOrPut(file.canonicalPath) { psiFactory.createFile(file.name, file.readText()) }

    private val codeCache = ConcurrentHashMap<String, String>()

    /** 去掉注释（含 KDoc）后的源码；注释换成同等行数的换行，行号与缩进不变。非 `.kt` 原样返回。 */
    fun codeOnly(file: File, bulk: Boolean = false): String {
        if (file.extension != "kt") return file.readText()
        val code = codeCache.getOrPut(file.canonicalPath) { stripComments(parse(file)) }
        return SourceMatch.register(code, bulk)
    }

    fun stripComments(file: KtFile): String {
        val text = file.text
        val comments = allComments(file).map { it.textRange }.sortedBy { it.startOffset }
        if (comments.isEmpty()) return text
        val sb = StringBuilder(text.length)
        var cursor = 0
        for (range in comments) {
            if (range.startOffset < cursor) continue
            sb.append(text, cursor, range.startOffset)
            repeat(text.substring(range.startOffset, range.endOffset).count { it == '\n' }) { sb.append('\n') }
            cursor = range.endOffset
        }
        sb.append(text, cursor, text.length)
        return sb.toString()
    }

    /** [collect] 漏掉 `//` 行注释叶子，注释必须逐节点走 firstChild / nextSibling。 */
    fun allComments(root: PsiElement): List<PsiComment> {
        val out = mutableListOf<PsiComment>()
        val stack = ArrayDeque<PsiElement>().apply { add(root) }
        while (stack.isNotEmpty()) {
            val e = stack.removeLast()
            if (e is PsiComment) {
                out += e
                continue
            }
            var child = e.firstChild
            while (child != null) {
                stack.add(child)
                child = child.nextSibling
            }
        }
        return out
    }

    /** 守卫自检用：解析内联样例源码（不入缓存）。 */
    fun parseText(fileName: String, text: String): KtFile = psiFactory.createFile(fileName, text)

    /** main 源集相对 `com/xmankevin/lightspot/` 的路径。 */
    fun parseMain(relativeFromLightspot: String): KtFile = parse(SourceGuard.locate(relativeFromLightspot))

    /** main 源集全部 kt：相对路径 → 语法树。 */
    fun mainFiles(): Map<String, KtFile> {
        val root = SourceGuard.mainJavaRoot()
        return SourceGuard.listMainKotlin().associate { file ->
            file.relativeTo(root).path.replace('\\', '/') to parse(file)
        }
    }

    inline fun <reified T : PsiElement> collect(root: PsiElement): List<T> =
        PsiTreeUtil.collectElementsOfType(root, T::class.java).toList()

    fun importedFqNames(file: KtFile): List<String> =
        file.importDirectives.mapNotNull { it.importedFqName?.asString() }

    /** 文件内名为 [name] 的函数（含成员 / 顶层 / 扩展）；不存在则报「守卫锚点过期」。 */
    fun function(file: KtFile, name: String): KtNamedFunction =
        collect<KtNamedFunction>(file).firstOrNull { it.name == name }
            ?: error("找不到函数 $name（守卫锚点过期，跟随结构更新）")

    /**
     * 源码文本中名为 [name] 的函数：自参数列表起到函数末尾（不含自身 KDoc / 修饰符 / 函数名）。
     * 取代 `src.substringAfter("fun name(").substringBefore("fun next")` 截窗：终点精确停在本函数末尾。
     */
    fun functionTail(source: String, name: String): String {
        val fn = collect<KtNamedFunction>(parseText("Window.kt", source)).firstOrNull { it.name == name }
            ?: error("找不到函数 $name（守卫锚点过期，跟随结构更新）")
        val params = fn.valueParameterList ?: return fn.text
        return fn.text.substring(params.startOffsetInParent)
    }

    /** 函数 [function] 体内名为 [property] 的局部声明全文（常用于锁局部 lambda）；终点精确停在声明末尾。 */
    fun localProperty(source: String, function: String, property: String): String {
        val fn = function(parseText("Local.kt", source), function)
        return collect<org.jetbrains.kotlin.psi.KtProperty>(fn).firstOrNull { it.name == property }?.text
            ?: error("找不到 $function 内的 $property（守卫锚点过期，跟随结构更新）")
    }

    /** 从 [from] 的参数表起，到其后第一个名为 [until] 的函数声明前（含中间所有辅助声明）。 */
    fun functionSpan(source: String, from: String, until: String): String {
        val fns = collect<KtNamedFunction>(parseText("Span.kt", source))
        val start = fns.firstOrNull { it.name == from }
            ?: error("找不到函数 $from（守卫锚点过期，跟随结构更新）")
        val end = fns.firstOrNull { it.name == until && it.textRange.startOffset >= start.textRange.endOffset }
            ?: error("找不到 $from 之后的函数 $until（守卫锚点过期，跟随结构更新）")
        val begin = start.valueParameterList?.textRange?.startOffset ?: start.textRange.startOffset
        return source.substring(begin, end.textRange.startOffset)
    }

    /** [root] 内所有 `接收者.选择器` 点调用链的去空白文本，用于判断某条调用链是否真实出现（注释 / 字符串不算）。 */
    fun dotChains(root: PsiElement): Set<String> =
        collect<KtDotQualifiedExpression>(root).map { it.text.filterNot(Char::isWhitespace) }.toSet()

    /** 调用表达式中被调用名等于 [calleeName] 的次数（含 `a.b.calleeName { }` 限定调用）。 */
    fun callCount(root: PsiElement, calleeName: String): Int =
        collect<KtCallExpression>(root).count { it.calleeExpression?.text == calleeName }

    /** 对标识符 [name] 的引用次数（不含 import 行）。 */
    fun referenceCount(root: PsiElement, name: String): Int =
        collect<KtNameReferenceExpression>(root).count {
            it.getReferencedName() == name &&
                PsiTreeUtil.getParentOfType(it, org.jetbrains.kotlin.psi.KtImportDirective::class.java) == null
        }

    fun isPrivateOrProtected(owner: KtModifierListOwner): Boolean =
        owner.hasModifier(KtTokens.PRIVATE_KEYWORD) || owner.hasModifier(KtTokens.PROTECTED_KEYWORD)

    fun isNonPublic(owner: KtModifierListOwner): Boolean =
        isPrivateOrProtected(owner) || owner.hasModifier(KtTokens.INTERNAL_KEYWORD)

    /** 直接超类型（按书写的短名，去泛型与构造参数）。 */
    fun superTypeNames(klass: KtClass): List<String> =
        klass.superTypeListEntries.mapNotNull { entry ->
            entry.typeReference?.text?.substringBefore('<')?.substringAfterLast('.')?.trim()
        }
}
