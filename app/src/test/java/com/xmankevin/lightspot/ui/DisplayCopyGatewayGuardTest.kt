package com.xmankevin.lightspot.ui

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.DisplayCopyFormatterAllowlist
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Test

/** ui/ 与 data/ 禁直调 DisplayCopyFormatter。阶段 0 冻结现网。 */
class DisplayCopyGatewayGuardTest {

    @Test
    fun uiAndDataDirectFormatter_matchFrozenAllowlist() {
        val actual = SourceGuard.relativePaths { rel, text ->
            (rel.startsWith("ui/") || rel.startsWith("data/")) &&
                text.hasCode("DisplayCopyFormatter")
        }
        SourceGuard.allowlistEqualsExact(actual, DisplayCopyFormatterAllowlist, "直调 DisplayCopyFormatter")
    }
}
