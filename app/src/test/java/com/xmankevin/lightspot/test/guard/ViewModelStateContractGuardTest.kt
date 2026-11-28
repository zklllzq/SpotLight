package com.xmankevin.lightspot.test.guard

import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtCallableDeclaration
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression
import org.jetbrains.kotlin.psi.KtNameReferenceExpression
import org.jetbrains.kotlin.psi.KtParameter
import org.jetbrains.kotlin.psi.KtClass
import org.jetbrains.kotlin.psi.KtProperty
import org.junit.Test

/**
 * ADR-04 页面状态契约：ViewModel 对外只暴露只读状态（`StateFlow` / `State` / 函数）；可变容器只在 VM 文件族内读写；
 * Compose 侧订阅走 `collectAsStateWithLifecycle`（`collectAsState` 已清零）。
 */
class ViewModelStateContractGuardTest {

    /**
     * 单模块里跨拆分文件共享的字段做不到 private：契约落为「可变状态只在 ViewModel 文件族内读写」。
     * 文件族 = 声明文件 + 声明以该 VM 为接收者的扩展函数 / 属性的文件；族外出现 `x.字段` 限定访问即违规。
     */
    @Test
    fun viewModelMutableState_onlyAccessedWithinFamily() {
        val files = KotlinAst.mainFiles()
        val vms = files.flatMap { (rel, file) ->
            KotlinAst.collect<KtClass>(file)
                .filter { klass -> KotlinAst.superTypeNames(klass).any { it == "ViewModel" || it == "AndroidViewModel" } }
                .map { klass -> Triple(rel, klass.name.orEmpty(), klass.body?.properties.orEmpty().filter { exposesMutableState(it) }.mapNotNull { it.name }.toSet()) }
        }.filter { it.third.isNotEmpty() }
        // 无类型解析：同名属性在别处也有声明（如上下文类同名字段）时无法区分接收者，只查全主源集唯一的名字。
        val declaredCounts = files.values.flatMap { f ->
            KotlinAst.collect<KtProperty>(f).mapNotNull { it.name } +
                KotlinAst.collect<KtParameter>(f).filter { it.hasValOrVar() }.mapNotNull { it.name }
        }.groupingBy { it }.eachCount()
        val actual = vms.flatMap { (declRel, vmName, allProps) ->
            val props = allProps.filter { declaredCounts[it] == 1 }.toSet()
            val family = files.filter { (rel, file) ->
                rel == declRel || KotlinAst.collect<KtCallableDeclaration>(file).any { it.receiverTypeReference?.text?.trim() == vmName }
            }.keys
            files.filterKeys { it !in family }.flatMap { (rel, file) ->
                KotlinAst.collect<KtDotQualifiedExpression>(file)
                    .mapNotNull { (it.selectorExpression as? KtNameReferenceExpression)?.getReferencedName() }
                    .filter { it in props }
                    .distinct()
                    .map { "$rel -> $vmName.$it" }
            }
        }.toSet()
        SourceGuard.allowlistEqualsExact(
            actual,
            ViewModelMutableStateOutsideFamilyAllowlist,
            "ViewModel 可变状态被文件族外访问（只许删；族外只读公开 StateFlow / 调函数）",
        )
    }

    @Test
    fun composeCollectAsState_onlyShrink() {
        val actual = KotlinAst.mainFiles().mapNotNull { (rel, file) ->
            val n = KotlinAst.callCount(file, "collectAsState")
            if (n == 0) null else "$rel collectAsState=$n"
        }.toSet()
        SourceGuard.allowlistEqualsExact(
            actual,
            CollectAsStateAllowlist,
            "collectAsState 冻结清单（只许删或减次数；新代码用 collectAsStateWithLifecycle）",
        )
    }

    private fun exposesMutableState(property: KtProperty): Boolean {
        if (KotlinAst.isPrivateOrProtected(property)) return false
        val typeText = property.typeReference?.text.orEmpty()
        val initCallee = (property.initializer as? KtCallExpression)?.calleeExpression?.text
            ?: property.delegateExpression?.let { (it as? KtCallExpression)?.calleeExpression?.text }
        val mutableType = MutableContainers.any { typeText.startsWith(it) } ||
            (typeText.isEmpty() && initCallee in MutableFactories)
        val publicSetter = property.isVar &&
            property.setter?.let { KotlinAst.isPrivateOrProtected(it) } != true
        return mutableType || publicSetter
    }

    private companion object {
        val MutableContainers = listOf("MutableStateFlow", "MutableSharedFlow", "MutableLiveData", "MutableState<", "SnapshotStateList", "SnapshotStateMap")
        val MutableFactories = setOf("MutableStateFlow", "MutableSharedFlow", "MutableLiveData", "mutableStateListOf", "mutableStateMapOf")
    }
}

/** 已清零（2026-10-20）：文章会话改经 ArticleSessionStateWriter 写入，mutableSession 收为 private。 */
private val ViewModelMutableStateOutsideFamilyAllowlist: Set<String> = emptySet()

/** 已清零（2026-10-20 全量改 collectAsStateWithLifecycle）。 */
private val CollectAsStateAllowlist: Set<String> = emptySet()
