package com.xmankevin.lightspot.cli

import com.xmankevin.lightspot.test.guard.hasText
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CliAgentGuideTest {

    @Test
    fun guideCommandsAreHandshakeAndExempt() {
        listOf("handbook", "catalog", "how", "serial").forEach { id ->
            assertTrue(id, CliAgentGuide.isGuideCommand(id))
            assertTrue(id, CliWarmPolicy.isHandshake(id))
            assertTrue(id, id in CliHitCoverage.exemptIds)
            assertTrue(id, CliCatalog.get(id) != null)
        }
        assertFalse(CliWarmPolicy.isHandshake("settings.more.hdr"))
        assertFalse(CliAgentGuide.isGuideCommand("ping"))
    }

    @Test
    fun serialStepsAreCatalogCommands() {
        CliAgentGuide.recipes.forEach { recipe ->
            recipe.steps.forEach { step ->
                assertTrue(
                    "${recipe.id} → ${step.id} 须在目录",
                    CliCatalog.get(step.id) != null,
                )
            }
        }
    }

    @Test
    fun howCandybarExplainsLargeScreenGate() {
        val how = CliAgentGuide.how("settings.more.candybar")
        assertEquals(true, how["ok"])
        assertEquals("candybar_phone", how["featureGate"])
        val notes = how["notes"] as List<*>
        assertTrue(notes.joinToString().contains("直板机"))
        val open = CliAgentGuide.how("article.open")
        assertTrue((open["notes"] as List<*>).joinToString().contains("article.card"))
        assertTrue((open["notes"] as List<*>).joinToString().contains("弹窗"))
        assertEquals("right", open["pane"])
        assertTrue((how["invoke"] as String).contains("settings.more.candybar"))
    }

    @Test
    fun howUnknownIsNotOk() {
        val how = CliAgentGuide.how("journey.not.real")
        assertEquals(false, how["ok"])
    }

    @Test
    fun handbookKeepsArchitectureAndCollect() {
        val book = CliAgentGuide.handbook()
        assertEquals("./scripts/lsctl", book["invoke"])
        assertTrue((book["rules"] as List<*>).isNotEmpty())
        assertTrue((book["collect"] as List<*>).any { it.toString().contains("禁止 --uid") })
        assertTrue((book["architecture"] as List<*>).any { it.toString().contains("CliPaneModel") })
        assertTrue((book["rules"] as List<*>).any { it.toString().contains("leftover") })
        assertTrue((book["rules"] as List<*>).any { it.toString().contains("--run") })
        assertTrue((book["look"] as List<*>).any { it.toString().contains("--run") })
        assertTrue((book["common"] as List<*>).isNotEmpty())
        assertTrue((book["recipes"] as List<*>).isNotEmpty())
    }

    @Test
    fun serialRecipesUseHitTokensNotExampleCom() {
        CliAgentGuide.recipes.forEach { recipe ->
            recipe.steps.forEach { step ->
                step.args.values.forEach { value ->
                    assertFalse(
                        "${recipe.id} 禁止 example.com 假链接: $value",
                        value.contains("example.com"),
                    )
                }
            }
        }
        val ids = CliAgentGuide.recipes.map { it.id }.toSet()
        listOf(
            "pane-leftover",
            "pane-then-open",
            "article-open-pin",
            "scroll-home",
            "scroll-article",
        ).forEach { id ->
            assertTrue("须有场景 $id", id in ids)
        }
    }

    @Test
    fun skillAndHostHelpStayWithGuide() {
        val skill = readRepo(" .cursor/skills/lightspot-cli/SKILL.md".trim())
        val host = readRepo("scripts/lsctl-agent.py")
        val lsctl = readRepo("scripts/lsctl")
        assertTrue(skill.contains("./scripts/lsctl help"))
        assertTrue(skill.contains("./scripts/lsctl serial"))
        assertTrue(skill.contains("--run"))
        assertTrue(skill.contains("CliAgentGuide"))
        assertTrue(skill.contains("没有 `journey.*`") || skill.contains("没有 journey"))
        assertTrue("skill 须锁每次总结 HTML", skill.contains("总结 HTML（每次都必须）"))
        assertTrue("skill 须锁分段大白话", skill.contains("换页") && skill.contains("意图说明"))
        assertTrue("skill 须锁表头大白话", skill.contains("停在哪一页") && skill.contains("毛玻璃还在不在"))
        val guide = CliAgentGuide.collectRules.joinToString()
        assertTrue("handbook 须跟 skill 总结 HTML", guide.contains("每次都必须") && guide.contains("停在哪一页"))
        assertTrue("help/collect 须跟 skill 总结 HTML", host.contains("总结 HTML"))
        assertTrue(host.contains("先 command.outcome"))
        assertTrue(host.contains("禁止 --uid"))
        assertTrue(host.contains("run-serial"))
        assertTrue(host.contains("parse_lsctl_json"))
        assertTrue(lsctl.hasText("lsctl-agent.py"))
        assertTrue(lsctl.hasText("help") && lsctl.hasText("collect"))
        assertTrue(lsctl.hasCode("stamp"))
        assertTrue(lsctl.hasCode("--run"))
        assertTrue(lsctl.hasCode("run-serial"))
        CliAgentGuide.recipes.forEach { recipe ->
            assertTrue("skill 须点名连发 ${recipe.id}", skill.contains(recipe.id))
            assertTrue("help 须点名场景 ${recipe.id}", host.contains(recipe.id))
        }
    }

    private fun readRepo(rel: String): String {
        val cwd = SourceGuard.repoFile("app")
        return listOf(File(cwd, rel), File(cwd, "../$rel"))
            .firstOrNull { it.isFile }
            ?.readCode()
            ?: error("找不到 $rel")
    }
}
