package com.xmankevin.lightspot.test.guard

import org.junit.Test

/** 禁新文件 Helper / UseCase / Manager / Util 后缀（9A）；新行为类只许白名单后缀（架构约束 §4.3）。现网名单只许删。 */
class NamingConventionGuardTest {

    @Test
    fun helperManagerUtilUseCaseFiles_matchLegacyAllowlist() {
        val actual = SourceGuard.relativePaths { rel, _ ->
            rel.endsWith("Helper.kt") ||
                rel.endsWith("Manager.kt") ||
                rel.endsWith("Util.kt") ||
                rel.endsWith("UseCase.kt")
        }
        SourceGuard.allowlistEqualsExact(actual, NamingConventionLegacyAllowlist, "禁止后缀文件")
    }

    /**
     * 顶层 class / object 须以 §4.3 白名单后缀结尾；值对象（data / enum / annotation / sealed / value class、
     * interface）与异常类型不套后缀表。ViewModel / Dependencies / Runtime / Graph 为 §4.2 点名的装配名。
     */
    @Test
    fun behaviorClasses_useAllowedSuffixes() {
        val allowedSuffixes = listOf(
            "Runner", "Coordinator", "Scheduler", "Policy", "Gate", "Store", "Stores", "Repository", "Engine",
            "Cache", "Warmup", "Migration", "ViewModel", "Dependencies", "Runtime", "Graph",
        )
        val declaration = Regex(
            """^(?:(?:public|internal|private|open|abstract|final|inner)\s+)*(?:class|object)\s+([A-Z][A-Za-z0-9_]*)""",
            RegexOption.MULTILINE,
        )
        val offenders = mutableSetOf<String>()
        SourceGuard.relativePaths { rel, text ->
            declaration.findAll(text).map { it.groupValues[1] }
                .filterNot { name -> name.endsWith("Exception") || name.endsWith("Error") }
                .filterNot { name -> allowedSuffixes.any(name::endsWith) }
                .forEach { offenders += "$rel#$it" }
            false
        }
        SourceGuard.allowlistEqualsExact(offenders, ClassSuffixLegacyAllowlist, "新行为类后缀不在 §4.3 白名单")
    }
}
