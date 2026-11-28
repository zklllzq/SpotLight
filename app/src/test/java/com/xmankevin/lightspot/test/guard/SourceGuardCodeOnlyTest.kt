package com.xmankevin.lightspot.test.guard

import org.junit.Assert.assertEquals
import org.junit.Test

/** [SourceGuard] 默认去注释读源：块内 `//`、行尾注释、KDoc、块注释都不能让正向断言通过。 */
class SourceGuardCodeOnlyTest {
    @Test
    fun stripComments_removesLineTailKDocAndBlockComments_keepingLineCount() {
        val f = KotlinAst.parseText("A.kt", "fun a(x: Int) {\n    if (x > 0) {\n        // gone.call()\n        kept()\n    }\n}\n/** doc */\nfun b() = 1 // tail\n/* block\n */\n")
        assertEquals(
            "fun a(x: Int) {\n    if (x > 0) {\n        \n        kept()\n    }\n}\n\nfun b() = 1 \n\n\n",
            KotlinAst.stripComments(f),
        )
    }
}
