package com.xmankevin.lightspot.cli

import com.xmankevin.lightspot.test.guard.hasText
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import com.xmankevin.lightspot.test.guard.KotlinAst


class CliAdapterSourceGuardTest {

    @Test
    fun adaptersDoNotAssignRouteOrTeleportScroll() {
        val roots = listOf(
            SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/cli"),
            SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/cli"),
            SourceGuard.repoFile("app/src/debug/java/com/xmankevin/lightspot/debug/cli"),
            SourceGuard.repoFile("app/src/debug/java/com/xmankevin/lightspot/debug/cli"),
        ).filter { it.isDirectory }
        assertTrue(roots.isNotEmpty())
        val hits = mutableListOf<String>()
        val forbidden = listOf(
            Regex("""selectedTab\s*="""),
            Regex("""openSubPage\s*="""),
            Regex("""scrollToItem\s*\("""),
            Regex("""finalizeCloseArticle\s*\("""),
        )
        roots.forEach { root ->
            root.walkTopDown().filter { it.extension == "kt" }.forEach { file ->
                val text = file.readCode()
                forbidden.forEach { pat ->
                    if (pat.containsMatchIn(text)) hits += "${file.path}:${pat.pattern}"
                }
            }
        }
        assertTrue("命令适配器禁止赋值路由/瞬移: $hits", hits.isEmpty())
    }

    @Test
    fun mainSourcesHaveNoDebugSocket() {
        val roots = listOf(SourceGuard.repoFile("app/src/main"), SourceGuard.repoFile("app/src/main")).filter { it.isDirectory }
        val hits = mutableListOf<String>()
        roots.forEach { root ->
            root.walkTopDown()
                .filter { it.isFile && it.extension in setOf("kt", "xml") }
                .forEach { file ->
                    val text = file.readCode()
                    if (text.hasCode("\"lightspot.cli\"") || text.hasCode("LocalServerSocket")) {
                        hits += file.path
                    }
                }
        }
        assertTrue("正式源码不得出现调试套接字: $hits", hits.isEmpty())
    }

    @Test
    fun productSurfaceMatchesCatalog() {
        assertTrue("对照表缺项: ${CliProductSurface.missingCatalogIds()}", CliProductSurface.missingCatalogIds().isEmpty())
        assertTrue("对照表僵尸: ${CliProductSurface.zombieCatalogIds()}", CliProductSurface.zombieCatalogIds().isEmpty())
        val dupes = CliProductSurface.commands.groupBy { it.id }.filter { it.value.size > 1 }.keys
        assertTrue("对照表重复命令: $dupes", dupes.isEmpty())
        CliCatalog.entries.forEach { e ->
            assertTrue(e.id, e.portraitChain.isNotBlank())
            assertTrue(e.id, e.landscapeChain.isNotBlank())
        }
    }

    @Test
    fun settingsL2TabsPanelsAndArticleMenuAreCovered() {
        val pager = source("ui/LightSpotHomeTabPagerLayers.kt")
        val l2 = Regex("""onSelectSubPage\("([a-z0-9_]+)"\)""").findAll(pager).map { it.groupValues[1] }.toSet()
        assertTrue("设置子页扫描为空", l2.isNotEmpty())
        val missingL2 = l2 - CliProductSurface.settingsL2Keys
        assertTrue("设置子页未入对照表: $missingL2", missingL2.isEmpty())

        val tabs = source("ui/business/BottomToolbarTabRow.kt")
        val routes = Regex("""route\s*=\s*"([a-z_]+)"""").findAll(tabs).map { it.groupValues[1] }.toSet()
        assertTrue(routes.containsAll(setOf("home", "podcast", "settings")))
        val missingTabs = routes.mapNotNull { CliProductSurface.tabRoutes[it] }.toSet().let { mapped ->
            mapped - CliCatalog.byId.keys
        }
        assertTrue("底栏未入目录: $missingTabs", missingTabs.isEmpty())

        val panel = source("ui/panel/GlobalPanelType.kt")
        val block = panel.substringAfter("sealed class GlobalPanelType")
        CliProductSurface.panelTypeCommands.keys.forEach { type ->
            assertTrue("面板类型 $type 已从源码消失", block.contains(type))
            assertTrue("面板 $type 未入目录", CliCatalog.byId.containsKey(CliProductSurface.panelTypeCommands.getValue(type)))
        }

        val menuBlock = source("ui/screens/ArticleOverflowMenu.kt")
        CliProductSurface.articleMenuAnchors.forEach { (label, id) ->
            assertTrue("文章菜单缺少文案 $label", menuBlock.contains(label))
            assertTrue("文章菜单 $label 未入目录", CliCatalog.byId.containsKey(id))
        }
    }

    @Test
    fun viewModelUserFunctionsExist() {
        val missing = mutableListOf<String>()
        CliProductSurface.viewModelAnchors().forEach { cmd ->
            val file = sourceFile("ui/screens/${cmd.vmFile}")
                ?: sourceFile("ui/panel/${cmd.vmFile}")
                ?: sourceFile("ui/article/${cmd.vmFile}")
                ?: sourceFile("ui/shell/${cmd.vmFile}")
                ?: java.io.File(SourceGuard.debugJavaRoot(), "ui/screens/${cmd.vmFile}").takeIf { it.isFile }
            if (file == null) {
                missing += "${cmd.id}:${cmd.vmFile} 找不到文件"
                return@forEach
            }
            val text = file.readCode()
            val fn = cmd.vmFunction.orEmpty()
            if (!text.hasCode("fun $fn(") && !text.hasCode("suspend fun $fn(")) {
                missing += "${cmd.id}:${cmd.vmFile}#$fn"
            }
        }
        assertTrue("对照表 VM 锚点失效: $missing", missing.isEmpty())
    }

    @Test
    fun settingsArriveDoesNotJumpTabAndL2Together() {
        val arrive = source("cli/CliSettingsArrive.kt")
        assertTrue("换 TAB 进设置须真机点 TAB", arrive.hasCode("CliFinger.tap(\"nav.tab.settings\")"))
        assertTrue("分步到达须真机点设置行", arrive.hasText("nav.settings.\$key"))
        assertTrue("松手间隔须对齐光晕回弹", arrive.hasCode("MinStepMs = 640"))
        assertTrue("已在目标子页不得再点 chrome", arrive.hasCode("alreadyOnSettingsPage"))
        assertTrue("已在设置 TAB 不得再点当前 TAB", arrive.hasCode("settingsNeedsTabTap"))
        val rails = source("cli/CliGestureAdapters.kt")
        assertTrue("所有页已在目标面不得再点 chrome", rails.hasCode("alreadyOnTargetSurface"))
        assertTrue("设置主列表从子页回须走返回", rails.hasCode("settingsNeedsBackToMain"))
        val step = source("cli/CliFinger.kt").substringAfter("object CliStepArrive")
        assertTrue("已在当前 TAB 不得再点底栏/侧栏", step.hasCode("alreadyOnTab"))
        val gesture = source("cli/CliUserGesture.kt")
        assertTrue("设置命令须走分步到达", gesture.hasCode("CliSettingsArrive.openPage"))
        assertTrue("换到首页仍走真手指 TAB", gesture.hasText("nav.tab.home"))
    }

    @Test
    fun fingerTapUsesDownUpAndSwitchHits() {
        val finger = source("cli/CliFinger.kt")
        assertTrue("须注入 ACTION_DOWN", finger.hasCode("ACTION_DOWN"))
        assertTrue("须注入 ACTION_MOVE", finger.hasCode("ACTION_MOVE"))
        assertTrue("须注入 ACTION_UP", finger.hasCode("ACTION_UP"))
        assertTrue("窗口坐标须换到命中 View", finger.hasCode("getLocationInWindow"))
        assertTrue("按住须看得见", finger.hasCode("PressHoldMs = 320"))
        assertTrue("列表寻找不得 animateScrollBy", !finger.hasCode("animateScrollBy"))
        assertTrue("列表甩滑须单独注入", finger.hasCode("injectFling"))
        assertTrue("点按须先把前缀收成真实卡", finger.hasCode("CliHitResolve.liveId"))
        val resolve = source("cli/CliHitResolve.kt")
        assertTrue("前缀不得当精确 id", resolve.hasCode("firstLivePrefix"))
        val fling = source("cli/CliListFling.kt")
        assertTrue("列表须等惯性停稳", fling.hasCode("isScrollInProgress"))
        assertFalse("列表禁止硬挪 offset", fling.hasCode("animateScrollBy("))
        val adapters = source("cli/CliGestureAdapters.kt")
        assertTrue("首页滑动须走甩滑", adapters.hasCode("CliListFling.page"))
        assertFalse("首页滑动不得再调 Host.scrollHome", adapters.hasCode("scrollHome"))
        val binding = KotlinAst.parseMain("cli/CliUnifiedObserveBinding.kt")
        assertTrue("列表须登记甩滑视口", KotlinAst.callCount(KotlinAst.parseMain("ui/unified/UnifiedListScroll.kt"), "unifiedListViewport") > 0)
        assertTrue("甩滑视口钩子须接到命令行", KotlinAst.callCount(binding, "cliListViewport") > 0)
        val flingSrc = source("cli/CliListFling.kt")
        assertTrue("甩滑须走顶栏让开后的空档", flingSrc.hasCode("CliListFlingLane.open"))
        assertTrue("顶栏须登记遮挡", KotlinAst.callCount(KotlinAst.parseMain("ui/unified/glass/TopBarFrostedBackdrop.kt"), "unifiedChromeOcclusion") > 0)
        assertTrue("底栏须登记遮挡", KotlinAst.callCount(KotlinAst.parseMain("ui/unified/UnifiedBottomToolbar.kt"), "unifiedChromeOcclusion") > 0)
        assertTrue("遮挡钩子须接到命令行", KotlinAst.callCount(binding, "cliChromeOcclusion") > 0)
        assertTrue("开关须拨过去", finger.hasCode("fun swipeSwitch"))
        assertFalse("已在目标态不得先拨反再拨回", finger.hasCode("swipeSwitch(id, !desired)"))
        assertTrue("只朝命令要的方向拨一次", finger.hasCode("swipeSwitch(id, desired)"))
        val sw = source("ui/unified/UnifiedSwitch.kt")
        assertTrue("开关须可登记命中", sw.hasCode("cliId"))
        val path = source("cli/CliUserPath.kt")
        val gesture = source("cli/CliUserGesture.kt")
        assertTrue("开关须走仿真手指路径", gesture.hasCode("CliSwitchTap.to"))
        listOf(
            "settings.more.hdr",
            "settings.more.candybar",
            "settings.llm.web_search",
            "settings.llm.residency",
            "settings.llm.prevec_foreground",
            "settings.podcast.progress_memory",
            "settings.podcast.auto_continue",
            "settings.podcast.aac",
        ).forEach { id ->
            val journey = CliUserPath.resolve(id, mapOf("enabled" to "1"))
            assertTrue("开关命令须有仿真路径 $id", journey?.steps?.any { it.kind == CliHitKind.SWITCH } == true)
        }
        assertEquals(
            "直板机横屏开关须挂 candybar_phone 门，大屏不可用",
            "candybar_phone",
            CliCatalog.requireRegistered("settings.more.candybar").featureGate,
        )
    }

    @Test
    fun debugRuntimeDispatchesOnMainThread() {
        val runtime = listOf(
            SourceGuard.repoFile("app/src/debug/java/com/xmankevin/lightspot/debug/cli/CliRuntime.kt"),
            SourceGuard.repoFile("app/src/debug/java/com/xmankevin/lightspot/debug/cli/CliRuntime.kt"),
        ).firstOrNull { it.isFile }?.readCode() ?: error("找不到 CliRuntime.kt")
        assertTrue(
            "套接字线程须把命令打到主线程",
            runtime.hasCode("CliMainThread.run"),
        )
        assertTrue(
            "开文弹窗挡着须 FAILURE 不得 SUCCESS",
            runtime.hasCode("DialogBlocking"),
        )
        assertTrue(
            "大屏须按 candybar_phone 门拦截直板机横屏命令",
            runtime.hasCode("\"candybar_phone\"") && runtime.hasCode("deviceIsCandybarPhone"),
        )
    }

    @Test
    fun lsctlSkipsWarmWhenMainFocused() {
        val script = listOf(
            File("scripts/lsctl"),
            File("../scripts/lsctl"),
        ).firstOrNull { it.isFile }?.readCode() ?: error("找不到 scripts/lsctl")
        assertTrue("已在前台不得再起透明页", script.contains("main_focused"))
        assertTrue("唤起后须等到首页有焦点", script.contains("MainActivity"))
        assertTrue("每条命令须走 Mac 会话落盘", script.contains("lsctl-session.py"))
        assertTrue("会话落盘须写 response", script.contains("finish"))
        assertTrue("help/collect 本机说明书不得进套接字", script.contains("lsctl-agent.py"))
        assertTrue("回包须盖 host 采集路径", script.contains("stamp"))
        assertTrue("长任务须本机 --run，不得把 --run 打进套接字", script.contains("--run") && script.contains("run-serial"))
    }

    @Test
    fun sessionHtmlShowsFullThumbAndClickToEnlarge() {
        val session = listOf(
            File("scripts/lsctl-session.py"),
            File("../scripts/lsctl-session.py"),
        ).firstOrNull { it.isFile }?.readCode() ?: error("找不到 lsctl-session.py")
        val report = listOf(
            File("scripts/lsctl_report.py"),
            File("../scripts/lsctl_report.py"),
        ).firstOrNull { it.isFile }?.readCode() ?: error("找不到 lsctl_report.py")
        assertTrue("缩略图须完整 contain，不得 cover 裁切", report.contains("object-fit: contain"))
        assertFalse("报告不得再用 cover 裁掉截图", report.contains("object-fit: cover"))
        assertTrue("截图须可点击放大", report.contains("shot-open") && report.contains("id=\"lb\""))
        assertTrue("须抽出端侧推理行", session.contains("extract_inference"))
        assertTrue("未 end 的会话须续写", !session.contains("IDLE_SEC"))
        assertTrue("报告须有端侧推理栏", report.contains("端侧推理"))
        assertTrue("须按测试意图汇总", session.contains("group_intent_clusters"))
        assertTrue("写出 HTML 须自检文案", session.contains("assert_html_copy") && session.contains("HTML_REQUIRED_TH"))
        val intent = session.substringAfter("INTENT_META = {").substringBefore("HTML_FORBIDDEN_TITLES")
        assertTrue("分段标题须大白话", session.contains("cluster_heading") && intent.contains("换页"))
        assertFalse("INTENT 不得用到达与面", intent.contains("到达与面"))
        assertFalse("INTENT 不得用握手与说明书", intent.contains("握手与说明书"))
        assertTrue(
            "表头须大白话",
            session.contains("停在哪一页") &&
                session.contains("毛玻璃还在不在") &&
                session.contains("屏幕上能点到什么"),
        )
        assertFalse("表头不得再用路由", session.contains("<th>路由</th>"))
        assertFalse("表头不得再用可见命中", session.contains("<th>可见命中</th>"))
        assertFalse("表头不得再用孤立层列", session.contains("<th>层</th>"))
        assertFalse("表头不得再用孤立玻璃列", session.contains("<th>玻璃</th>"))
        assertFalse("表头不得再用孤立排队列", session.contains("<th>排队</th>"))
        assertFalse("表头不得再用孤立环境列", session.contains("<th>环境</th>"))
        assertTrue("须有侧栏导航", report.contains("side-nav"))
        assertTrue("意图表须横向滑动", report.contains("sheet-scroll"))
        assertTrue("非端侧步骤不得刷推理", session.contains("queue_is_on_device") && session.contains("command_owns_inference"))
        assertTrue("滑动意图须出掉帧图", session.contains("svg_metric_chart"))
        assertTrue("图表须有高度上限，不得随窗口拉满", report.contains("chart-wrap") && report.contains("max-height: 180px"))
        assertTrue("长任务须推迟 HTML", session.contains("LSCTL_DEFER_HTML"))
        assertTrue("设备 log 须会话缓存，禁止每步全量 cat", session.contains("device-log-cache") && session.contains("DEVICE_LOG_PULL_LIMIT"))
        assertTrue("说明书命令不拉设备 log", session.contains("GUIDE_CMDS"))
    }

    @Test
    fun settingsCommandsResolveToFingerJourneys() {
        val missing = CliProductSurface.commands
            .filter { it.id.startsWith("settings.") || it.id.startsWith("data.cleanup.") }
            .map { it.id }
            .filterNot { id ->
                id.startsWith("nav.settings.") ||
                    CliUserPath.resolve(id, CliUserPath.sampleArgs(id)) != null
            }
        assertTrue("设置命令未解析成仿真手指路径: $missing", missing.isEmpty())
    }

    private fun source(rel: String): String {
        val file = sourceFile(rel) ?: error("找不到 $rel")
        return file.readCode()
    }

    private fun sourceFile(rel: String): File? = runCatching { SourceGuard.locate(rel) }.getOrNull()
}
