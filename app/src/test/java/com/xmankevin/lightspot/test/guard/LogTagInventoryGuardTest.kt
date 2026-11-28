package com.xmankevin.lightspot.test.guard

import org.junit.Test

/** 现网 const val TAG 清单。阶段 1 起改领域名时只许从本表删除。 */
class LogTagInventoryGuardTest {

    @Test
    fun constValTags_matchFrozenAllowlist() {
        val actual = mutableSetOf<String>()
        for (file in SourceGuard.listMainKotlin()) {
            actual += Regex("""const val TAG\s*=\s*"([^"]+)"""")
                .findAll(file.readCode())
                .map { it.groupValues[1] }
        }
        SourceGuard.allowlistEqualsExact(actual, LogTagInventoryAllowlist, "Log TAG")
    }
}
