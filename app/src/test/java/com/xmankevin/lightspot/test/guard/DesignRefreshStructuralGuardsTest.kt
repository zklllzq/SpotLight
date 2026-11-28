package com.xmankevin.lightspot.test.guard

import org.jetbrains.kotlin.psi.KtCallExpression
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 设计焕新开工前的另外四个检查。基线是开始改外观之前的源码。
 * 只许维持或减少业务层动效字面量，着色器只留在统一视觉层。
 */
class DesignTokenLiteralGuardTest {

    @Test
    fun businessAndScreens_motionCalls_doNotIncrease() {
        val count = motionCalls(roots = listOf("ui/business/", "ui/screens/"))
        assertTrue("业务层和页面层的动效调用变多了：$count > $BaselineMotionCalls", count <= BaselineMotionCalls)
    }
}

class MotionSpecSingleSourceGuardTest {

    @Test
    fun articleTransitionNumbers_stayInCoreMotion() {
        val offenders = KotlinAst.mainFiles().filter { (path, file) ->
            path.startsWith("ui/navigation/") &&
                KotlinAst.collect<KtCallExpression>(file).any { it.calleeExpression?.text == "tween" } &&
                file.text.contains("ArticleTransition")
        }
        assertTrue("转场时长不应在导航层另写 tween：${offenders.keys}", offenders.isEmpty())
    }
}

class GestureOwnershipGuardTest {

    @Test
    fun screenPointerInput_doesNotIncrease() {
        val count = pointerInputs("ui/screens/")
        assertEquals(BaselineScreenPointerInputs, count)
    }
}

class LightEffectSingleBackendGuardTest {

    @Test
    fun runtimeShader_onlyInUnified() {
        val outside = KotlinAst.mainFiles().filter { (path, file) ->
            !path.startsWith("ui/unified/") &&
                KotlinAst.callCount(file, "RuntimeShader") > 0
        }
        assertTrue("着色器跑到统一视觉层外面了：${outside.keys}", outside.isEmpty())
    }
}

private const val BaselineMotionCalls = 74
private const val BaselineScreenPointerInputs = 5

private fun motionCalls(roots: List<String>): Int =
    KotlinAst.mainFiles().entries.sumOf { (path, file) ->
        if (roots.none { path.startsWith(it) }) return@sumOf 0
        listOf("tween", "spring", "keyframes", "snap").sumOf { KotlinAst.callCount(file, it) }
    }

private fun pointerInputs(root: String): Int =
    KotlinAst.mainFiles().entries.sumOf { (path, file) ->
        if (!path.startsWith(root)) 0 else KotlinAst.callCount(file, "pointerInput")
    }
