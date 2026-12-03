plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

import org.gradle.jvm.toolchain.JavaLanguageVersion
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipFile

fun sha256Hex(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buf = ByteArray(8192)
        var n = input.read(buf)
        while (n > 0) {
            digest.update(buf, 0, n)
            n = input.read(buf)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}

/** third_party 重建 libMNN 后须同步到 jniLibs，否则 APK 仍打包旧 .so（与 JNI 符号不一致会 dlopen 失败）。 */
val syncMnnJniLibs = tasks.register("syncMnnJniLibs") {
    group = "build"
    description = "Sync libMNN.so from third_party into app jniLibs before packaging"
    val srcLib = rootProject.file("third_party/mnn/libs/arm64-v8a/libMNN.so")
    val dstLib = file("src/main/jniLibs/arm64-v8a/libMNN.so")
    inputs.file(srcLib).optional()
    outputs.file(dstLib)
    doLast {
        if (!srcLib.isFile) {
            logger.warn("syncMnnJniLibs: skip (missing ${srcLib.absolutePath})")
            return@doLast
        }
        dstLib.parentFile.mkdirs()
        srcLib.copyTo(dstLib, overwrite = true)
        logger.lifecycle("syncMnnJniLibs: ${srcLib.name} -> ${dstLib.relativeTo(projectDir)}")
    }
}

tasks.named("preBuild").configure { dependsOn(syncMnnJniLibs) }

/** Hexagon HTP stub/skel 由 htp-ops-lib 单独编出，不在 libMNN.so 里。探测读 libMNN_htpops_skel.so，设备按架构加载 libMNN_htpops_skelV81.so。 */
val syncHexagonHtpJniLibs = tasks.register("syncHexagonHtpJniLibs") {
    group = "build"
    description = "Sync Hexagon HTP stub and v81 skel into app jniLibs before packaging"
    val srcDir = rootProject.file("third_party/mnn/source/backend/hexagon/htp-ops-lib/outputs")
    val dstDir = file("src/main/jniLibs/arm64-v8a")
    val names = listOf(
        "libMNN_htpops.so",
        "libMNN_htpops_skel.so",
        "libMNN_htpops_skelV81.so",
    )
    names.forEach { name ->
        inputs.file(File(srcDir, name)).optional()
        outputs.file(File(dstDir, name))
    }
    doLast {
        dstDir.mkdirs()
        names.forEach { name ->
            val src = File(srcDir, name)
            if (!src.isFile) {
                logger.warn("syncHexagonHtpJniLibs: skip (missing ${src.absolutePath})")
                return@forEach
            }
            src.copyTo(File(dstDir, name), overwrite = true)
            logger.lifecycle("syncHexagonHtpJniLibs: $name -> ${dstDir.relativeTo(projectDir)}")
        }
    }
}

tasks.named("preBuild").configure { dependsOn(syncHexagonHtpJniLibs) }

// Release 需要 NPU health 失败时 CPU 孪生对照（双载内存、仅排障）：`-PlightspotNpuHealthCpuTwin=true`
val lightspotNpuHealthCpuTwinRelease =
    (project.findProperty("lightspotNpuHealthCpuTwin") as? String)?.equals("true", ignoreCase = true) == true

// Release 卡顿归因诊断包（仅排障，正式包不得带）：`-PlightspotComposeTracing=true`
// 打开后 release 带 Compose composition tracing 并可被 Perfetto 分析（profileable），Perfetto 里能看到 Composable 名字。
val lightspotComposeTracingRelease =
    (project.findProperty("lightspotComposeTracing") as? String)?.equals("true", ignoreCase = true) == true

val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = mutableMapOf<String, String>().apply {
    if (keystorePropertiesFile.exists()) {
        keystorePropertiesFile.readLines().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isNotEmpty() && !trimmed.startsWith("#")) {
                val eq = trimmed.indexOf('=')
                if (eq > 0) put(trimmed.substring(0, eq).trim(), trimmed.substring(eq + 1).trim())
            }
        }
    }
}
// 云端私人字段（DeepSeek Key、火山 Key/应用编号/访问密钥/实例号）只取用户在设置里保存的值，不进安装包。
// 资源号和文档固定 App-Key 是服务常量，仍保留。
val volcEngineTtsResourceId = (project.findProperty("VOLC_ENGINE_TTS_RESOURCE_ID") as? String)?.takeIf { it.isNotBlank() }
    ?: "volc.service_type.10050"
val volcEngineTtsAppKey = (project.findProperty("VOLC_ENGINE_TTS_APP_KEY") as? String)?.takeIf { it.isNotBlank() }
    ?: "aGjiRDfUWi"

fun readLocalProp(key: String, envVar: String? = null): String? {
    val f = rootProject.file("local.properties")
    if (!f.exists()) return envVar?.takeIf { it.isNotBlank() }
    val line = f.readLines().firstOrNull { it.trimStart().startsWith("$key=") }
        ?.substringAfter("=")?.trim()?.takeIf { it.isNotBlank() }
    return line ?: envVar?.takeIf { it.isNotBlank() }
}
val sdkDir: String? = readLocalProp("sdk.dir", System.getenv("ANDROID_HOME"))
val ndkVer = "30.0.16248370"
val cmakeVer = "4.1.2"
val buildToolsVer = "37.0.0"
val inferredNdkDir: String? = sdkDir?.let { base ->
    File(base, "ndk/$ndkVer").takeIf { it.exists() }?.absolutePath
}
// 编译前自动拉取/准备 third_party（sqlite-vec），无需手动运行脚本；产物已存在时跳过，避免每次构建都执行
tasks.register<Exec>("setupThirdParty") {
    group = "build"
    description = "Prepare third_party deps (sqlite-vec); runs automatically before native build"
    workingDir = rootProject.projectDir
    commandLine("bash", rootProject.file("scripts/setup-third-party.sh").absolutePath)
    isIgnoreExitValue = false
}

// MNN-LLM 框架下载与构建（自动化集成）；产物已存在时跳过，避免每次 debug/release 构建都完整重编 MNN
tasks.register<Exec>("setupMnnLlm") {
    group = "build"
    description = "Download and build MNN-LLM framework (3.6.2, OpenCL/Hexagon/CPU, no Vulkan/QNN); runs automatically before native build"
    workingDir = rootProject.projectDir
    commandLine("bash", rootProject.file("scripts/setup-mnn-llm.sh").absolutePath)
    isIgnoreExitValue = false
    if (!inferredNdkDir.isNullOrBlank()) {
        environment("ANDROID_NDK", inferredNdkDir)
        environment("ANDROID_NDK_VERSION", ndkVer)
    }
    onlyIf {
        val mnnLibsDir = rootProject.file("third_party/mnn/libs/arm64-v8a")
        !mnnLibsDir.exists() || mnnLibsDir.listFiles()?.none { it.name.endsWith(".so") } == true
    }
}

// 强制重建 MNN-LLM（删除已编 .so 后重新编译），用于启用 encoder 缓存等 LightSpot 补丁
tasks.register<Exec>("rebuildMnnLlm") {
    group = "build"
    description = "Force rebuild MNN-LLM (delete libs then build); enables encoder cache (setOpEncoderNumberForCommit/getOpEncoderNumberForCommit)"
    workingDir = rootProject.projectDir
    commandLine("bash", rootProject.file("scripts/setup-mnn-llm.sh").absolutePath, "--rebuild")
    isIgnoreExitValue = false
    if (!inferredNdkDir.isNullOrBlank()) {
        environment("ANDROID_NDK", inferredNdkDir)
        environment("ANDROID_NDK_VERSION", ndkVer)
    }
}

fun registerApkNativeGuard(variantName: String) {
    val variantCap = variantName.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
    val verifyTaskName = "verify${variantCap}ApkNativeLibs"
    tasks.register(verifyTaskName) {
        group = "verification"
        description = "Verify ${variantName} APK contains required native libraries"
        doLast {
            val apkRoot = layout.buildDirectory.dir("outputs/apk/$variantName").get().asFile
            val apk = apkRoot
                .walkTopDown()
                .firstOrNull { it.isFile && it.extension.equals("apk", ignoreCase = true) }
                ?: throw GradleException("APK guard failed: no ${variantName} APK found under ${apkRoot.absolutePath}")
            val allowedJniLibs = setOf(
                "libMNN.so",
                "libMNN_htpops.so",
                "libMNN_htpops_skel.so",
                "libMNN_htpops_skelV81.so",
            )
            val jniDir = file("src/main/jniLibs/arm64-v8a")
            if (jniDir.isDirectory) {
                jniDir.listFiles().orEmpty()
                    .filter { it.isFile && it.extension.equals("so", ignoreCase = true) }
                    .forEach { so ->
                        if (so.name !in allowedJniLibs) {
                            throw GradleException(
                                "APK guard failed: jniLibs 只允许 MNN 与 Hexagon 同步产物，发现 ${so.name}。" +
                                    "androidx 自带 .so 由 AAR 打包，不要再手工放进 jniLibs。"
                            )
                        }
                    }
            }
            val requiredEntries = listOf(
                "lib/arm64-v8a/liblightspot_mnn_jni.so",
                "lib/arm64-v8a/libMNN.so",
            )
            val forbiddenEntries = listOf(
                "lib/arm64-v8a/libQnnHtp.so",
                "lib/arm64-v8a/libQnnSystem.so",
                "lib/arm64-v8a/libQnnHtpPrepare.so",
                "lib/arm64-v8a/libQnnHtpV81Stub.so",
                "lib/arm64-v8a/libQnnHtpV81Skel.so",
            )
            val expectedMnn = rootProject.file("third_party/mnn/libs/arm64-v8a/libMNN.so")
            ZipFile(apk).use { zip ->
                requiredEntries.forEach { entryPath ->
                    if (zip.getEntry(entryPath) == null) {
                        throw GradleException(
                            "APK guard failed: ${apk.name} missing required native lib entry: $entryPath"
                        )
                    }
                }
                forbiddenEntries.forEach { entryPath ->
                    if (zip.getEntry(entryPath) != null) {
                        throw GradleException(
                            "APK guard failed: ${apk.name} must not pack NPU runtime: $entryPath"
                        )
                    }
                }
                if (expectedMnn.isFile) {
                    val expectedHash = sha256Hex(expectedMnn)
                    zip.getInputStream(zip.getEntry("lib/arm64-v8a/libMNN.so")).use { input ->
                        val digest = MessageDigest.getInstance("SHA-256")
                        val buf = ByteArray(8192)
                        var n = input.read(buf)
                        while (n > 0) {
                            digest.update(buf, 0, n)
                            n = input.read(buf)
                        }
                        val apkHash = digest.digest().joinToString("") { b -> "%02x".format(b) }
                        if (apkHash != expectedHash) {
                            throw GradleException(
                                "APK guard failed: libMNN.so in ${apk.name} does not match " +
                                    "third_party/mnn/libs (APK=$apkHash expected=$expectedHash). " +
                                    "Run syncMnnJniLibs or scripts/setup-mnn-llm.sh --rebuild"
                            )
                        }
                    }
                }
            }
            logger.lifecycle("APK guard passed: ${apk.name} contains required native libs")
        }
    }
    tasks.configureEach {
        if (name == "package$variantCap") {
            finalizedBy(verifyTaskName)
        }
    }
}

registerApkNativeGuard("debug")
registerApkNativeGuard("release")

android {
    namespace = "com.xmankevin.lightspot"
    // Backdrop 2.0.0 AAR 要求 minCompileSdk 37；平台目录为 android-37.0
    compileSdk {
        version = release(37) {
            minorApiLevel = 0
        }
    }
    buildToolsVersion = buildToolsVer
    // 与 SDK Manager 中安装的 NDK (Side by side) 版本一致，否则会报 "NDK is not installed"
    ndkVersion = ndkVer

    defaultConfig {
        applicationId = "com.xmankevin.lightspot"
        minSdk = 31
        targetSdk = 37
        versionCode = 15013
        versionName = "1.5.0.13"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "VOLC_ENGINE_TTS_RESOURCE_ID", "\"$volcEngineTtsResourceId\"")
        buildConfigField("String", "VOLC_ENGINE_TTS_APP_KEY", "\"$volcEngineTtsAppKey\"")
        // 豆包语音播客 WebSocket 请求地址，以文档为准：https://www.volcengine.com/docs/6561/1668014
        val volcTtsWsUrl = (project.findProperty("VOLC_ENGINE_TTS_WS_URL") as? String)?.takeIf { it.isNotBlank() }
            ?: "wss://openspeech.bytedance.com/api/v3/sami/podcasttts"
        buildConfigField("String", "VOLC_ENGINE_TTS_WS_URL", "\"$volcTtsWsUrl\"")
        ndk {
            abiFilters += listOf("arm64-v8a")
        }
        // v14804：不再向 CMake 传 QNN/NeuroPilot SDK 路径，应用不随包装 NPU so。
    }
    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = cmakeVer
        }
    }

    signingConfigs {
        getByName("debug") {
            enableV1Signing = true
            enableV2Signing = true
        }
        if (keystorePropertiesFile.exists()) {
            create("release") {
                storeFile = rootProject.file(keystoreProperties["storeFile"]!!)
                storePassword = keystoreProperties["storePassword"]!!
                keyAlias = keystoreProperties["keyAlias"]!!
                keyPassword = keystoreProperties["keyPassword"]!!
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }
    // Debug 使用 applicationIdSuffix = ".debug"，与 Release 不同包名，可同机安装不冲突。
    // 若安装 Release 时提示「已安装了签名冲突的应用」，多为设备上已有同包名(com.xmankevin.lightspot)但不同签名的旧包，请先卸载再装。
    buildTypes {
        getByName("debug") {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            // 必须为 true：否则 BuildConfig.DEBUG=false、adb run-as 不可用、磁盘推理 log / 自动化测试等 Debug 能力全失效。
            // AGP 9：同一 build type 不能同时 debuggable + profileable。性能基线走 release + Perfetto（scripts/PERF_ARTICLE_ENTER.md）。
            isDebuggable = true
            resValue("string", "app_name", "聚光灯 Debug")
            // NPU 健康检查失败时：可选加载 CPU 同配置做 prefill logits 对比（仅 Debug，避免 Release 双载内存）
            externalNativeBuild {
                cmake {
                    arguments += listOf("-DLIGHTSPOT_NPU_HEALTH_CPU_TWIN=1")
                }
            }
        }
        release {
            if (keystorePropertiesFile.exists()) {
                signingConfig = signingConfigs.getByName("release")
            }
            isMinifyEnabled = true
            isShrinkResources = true
            if (lightspotComposeTracingRelease) {
                isProfileable = true
            }
            // 使用非优化版 ProGuard，避免 R8 激进优化导致摘要卡片按钮 onClick 在 release 中无响应
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (lightspotNpuHealthCpuTwinRelease) {
                externalNativeBuild {
                    cmake {
                        arguments += listOf("-DLIGHTSPOT_NPU_HEALTH_CPU_TWIN=1")
                    }
                }
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_25
        targetCompatibility = JavaVersion.VERSION_25
    }
    buildFeatures {
        compose = true
        buildConfig = true
        resValues = true
    }
    packaging {
        jniLibs {
            useLegacyPackaging = true
            keepDebugSymbols += listOf("**/*.so")
            // setup-mnn-llm 经 copy_mnn_libs 写入 jniLibs；AGP 亦从 IMPORTED 库产出 cxx/obj，避免 merge 重复
            pickFirsts += listOf("lib/arm64-v8a/libMNN.so")
        }
    }
    lint {
        // Gradle 进程保持 21。Release 的 lint 要能读 Java 25 字节码，单独给它一条 25 的工具链。
        toolchain {
            languageVersion.set(JavaLanguageVersion.of(25))
        }
        disable += listOf(
            "LockedOrientationActivity",
            "ChromeOsAbiSupport",
            "StaticFieldLeak",
            "ObsoleteSdkInt",
            "UnusedResources",
            "DiscouragedApi",
            "GradleDependency",
            "NewerVersionAvailable",
            "UseKtx",
            "MonochromeLauncherIcon"
        )
    }
    testOptions {
        unitTests {
            // Robolectric 需要合并后的 Android 资源/资产才能读取 res/raw（如 podcast_intro_bed），
            // 否则 openRawResource 失败、PodcastIntroBedRawResourceTest 取到空 PCM。
            isIncludeAndroidResources = true
            // Robolectric + Compose Recomposer 在测试间累积 ShadowTrace 队列易 OOM；
            // 调大测试 JVM 堆到 2g（默认 512m 不足），避免 ArticleHelperReloadTest 等大测试类 OOM。
            all { test ->
                // JDK 25 单测进程：Robolectric 的 conscrypt 加载本地库、datastore 的 protobuf 调 sun.misc.Unsafe，
                // JDK 24 起都要显式放行，否则每次打警告。
                test.jvmArgs(
                    "-Xmx2g",
                    "--enable-native-access=ALL-UNNAMED",
                    "--sun-misc-unsafe-memory-access=allow",
                    // Robolectric 会追加 bootstrap classpath，JDK 会因此打印 CDS 警告。
                    "-Xshare:off",
                )
            }
        }
    }
}

kotlin {
    jvmToolchain(25)
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_25)
    }
}

composeCompiler {
    stabilityConfigurationFiles.add(project.layout.projectDirectory.file("compose_stability.conf"))
    reportsDestination = layout.buildDirectory.dir("compose_reports")
}

/**
 * Compose 可跳过性预算：「可重启但不可跳过」的具名 Composable 数只许减（docs/architecture/constraints.md ADR-05）。
 * 增量编译只写本轮重编文件的报告，必须经 scripts/compose-skippability-check.sh 全量编译后再跑本任务。
 * 数量下降后须带 -PupdateComposeSkippabilityBaseline 把基线压低；数量上升时该参数拒绝写入。
 */
tasks.register("composeSkippabilityCheck") {
    group = "verification"
    description = "Fail when restartable-but-not-skippable composables exceed compose_skippability_baseline.txt"
    val baselineFile = layout.projectDirectory.file("compose_skippability_baseline.txt").asFile
    // compose_reports 被主源集与单测源集编译共用同名文件，只读脚本在全量编译 release 后立即拷出的快照。
    val snapshot = layout.buildDirectory.file("compose_skippability/release-composables.csv")
    val updateBaseline = providers.gradleProperty("updateComposeSkippabilityBaseline").isPresent
    doLast {
        val csv = snapshot.get().asFile.takeIf { it.isFile }
            ?: throw GradleException("缺少 compose_skippability/release-composables.csv：先跑 scripts/compose-skippability-check.sh")
        // 列：package,name,composable,skippable,restartable,readonly,inline,isLambda,...
        val named = csv.readLines().drop(1)
            .map { it.split(',') }
            .filter { it.size > 7 && it[2] == "1" && it[7] == "0" }
        val nonSkippable = named.filter { it[4] == "1" && it[3] == "0" }
            .map { "${it[0]}.${it[1]}" }
            .toSortedSet()

        val baseline = if (baselineFile.isFile) baselineFile.readLines() else emptyList()
        val baseComposables = baseline.firstOrNull { it.startsWith("composables=") }?.substringAfter('=')?.toInt()
        val baseCount = baseline.firstOrNull { it.startsWith("restartableNotSkippable=") }?.substringAfter('=')?.toInt()
        val baseNames = baseline.filter { it.startsWith("fn=") }.map { it.removePrefix("fn=") }.toSet()

        if (baseComposables != null && named.size < baseComposables * 9 / 10) {
            throw GradleException(
                "报告只含 ${named.size} 个 Composable（基线 $baseComposables），疑似增量编译残缺报告；" +
                    "改跑 scripts/compose-skippability-check.sh",
            )
        }
        val newOnes = nonSkippable - baseNames
        if (baseCount != null && nonSkippable.size > baseCount) {
            throw GradleException(
                "可重启但不可跳过 ${nonSkippable.size} > 基线 $baseCount（只许减）。新增：\n" +
                    newOnes.joinToString("\n"),
            )
        }
        if (updateBaseline || baseCount == null) {
            if (baseCount == null && !updateBaseline) {
                throw GradleException("缺少基线：首次建立须带 -PupdateComposeSkippabilityBaseline")
            }
            baselineFile.writeText(
                buildString {
                    appendLine("# Compose 可跳过性预算基线：restartableNotSkippable 只许减。由 composeSkippabilityCheck 写入，勿手改。")
                    appendLine("composables=${named.size}")
                    appendLine("restartableNotSkippable=${nonSkippable.size}")
                    nonSkippable.forEach { appendLine("fn=$it") }
                },
            )
            logger.lifecycle("compose_skippability_baseline.txt 已写入：${nonSkippable.size} / ${named.size}")
            return@doLast
        }
        if (nonSkippable.size < baseCount) {
            throw GradleException(
                "可重启但不可跳过已降到 ${nonSkippable.size}（基线 $baseCount），" +
                    "请带 -PupdateComposeSkippabilityBaseline 压低基线锁住成果",
            )
        }
        logger.lifecycle("Compose 可跳过性预算通过：${nonSkippable.size} / ${named.size}（基线 $baseCount）")
    }
}

/**
 * macOS / iCloud 偶发复制出「文件名 2.ext」「文件名 3.ext」等重复产物，会导致 mergeDex / javac 报 duplicate class。
 * 构建前扫描 app 源码树与 build/intermediates，删除名称含「 <digit>.」的重复文件。
 */
tasks.register("purgeDuplicateBuildArtifacts") {
    group = "build"
    description = "Remove macOS duplicate artifacts (names containing ' 2.') under app build dirs"
    val srcRoot = layout.projectDirectory.dir("src")
    val buildRoot = layout.buildDirectory
    val cxxRoot = layout.projectDirectory.dir(".cxx")
    val projectRoot = layout.projectDirectory
    doLast {
        val duplicateNameRegex = Regex(""" \d+\.""")
        val projectRootFile = projectRoot.asFile
        fun purgeDir(root: File) {
            if (!root.isDirectory) return
            root.walkTopDown().filter { it.isFile && duplicateNameRegex.containsMatchIn(it.name) }.forEach { file ->
                logger.lifecycle("purgeDuplicateBuildArtifacts: delete ${file.relativeTo(projectRootFile)}")
                file.delete()
            }
        }
        listOf(
            srcRoot.asFile,
            buildRoot.get().asFile,
            cxxRoot.asFile,
        ).forEach(::purgeDir)
    }
}

// 任意变体（debug / release）构建前均先准备原生依赖
tasks.named("preBuild").configure {
    dependsOn("setupThirdParty", "setupMnnLlm", "purgeDuplicateBuildArtifacts")
}

tasks.matching {
    it.name.startsWith("mergeDex") ||
        (it.name.startsWith("compile") && it.name.endsWith("JavaWithJavac"))
}.configureEach {
    dependsOn("purgeDuplicateBuildArtifacts")
}

// 确保所有 CMake 配置/编译任务晚于 third_party 与 MNN 预置（与 debug/release/RelWithDebInfo 等变体无关，一律相同顺序）
afterEvaluate {
    tasks.configureEach {
        val taskName = name
        if (taskName.startsWith("configureCMake") || taskName.startsWith("buildCMake")) {
            dependsOn(tasks.named("setupThirdParty"), tasks.named("setupMnnLlm"))
        }
    }
}

// 避免 androidx.activity.compose.R 在合并 dex 时重复定义（多路径引入同一库）
configurations.configureEach {
    resolutionStrategy {
        force("androidx.activity:activity-compose:1.13.0")
        force("com.squareup.okhttp3:okhttp:5.5.1")
        force("com.squareup.okhttp3:okhttp-android:5.5.1")
        force("com.squareup.okhttp3:okhttp-jvm:5.5.1")
        force("com.squareup.okhttp3:logging-interceptor:5.5.1")
    }
}

tasks.register("writeV14719OkHttpClasspath") {
    val out = layout.buildDirectory.file("reports/v14719-okhttp-releaseRuntimeClasspath.txt")
    outputs.file(out)
    doLast {
        val conf = configurations.getByName("releaseRuntimeClasspath")
        val lines = conf.resolvedConfiguration.resolvedArtifacts
            .map { it.moduleVersion.id }
            .filter { it.group == "com.squareup.okhttp3" || it.group == "com.squareup.retrofit2" }
            .map { "${it.group}:${it.name}:${it.version}" }
            .distinct()
            .sorted()
        val file = out.get().asFile
        file.parentFile.mkdirs()
        file.writeText(lines.joinToString("\n") + "\n")
    }
}

tasks.matching { it.name == "testReleaseUnitTest" }.configureEach {
    dependsOn("writeV14719OkHttpClasspath")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material3.window.size)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.animation)
    implementation(libs.androidx.lifecycle.viewmodel.compose) {
        exclude(group = "androidx.activity", module = "activity-compose")
    }
    implementation(libs.androidx.lifecycle.runtime.compose) {
        exclude(group = "androidx.activity", module = "activity-compose")
    }
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.retrofit)
    implementation(libs.retrofit.converter.kotlinx.serialization)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging.interceptor)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.coil.svg) {
        // 与正文 Sidecar 共用的 com.caverock:androidsvg:1.4 一致，避免与 coil-svg 自带的 androidsvg-aar 重复类。
        exclude(group = "com.caverock", module = "androidsvg-aar")
    }
    implementation(libs.coil.gif)
    implementation(libs.coil.video)
    implementation(libs.chrisbanes.photoview)
    implementation(libs.caverock.androidsvg)
    implementation(libs.androidx.exifinterface)
    implementation(libs.jsoup)
    implementation(libs.rssparser)
    implementation(libs.readability4j)
    // readability4j 只带 slf4j-api 1.7，没有日志绑定；补官方空实现，R8 不缺类，运行时也不打「找不到绑定」
    runtimeOnly(libs.slf4j.nop)
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.ui)
    implementation(libs.androidx.media3.common)
    implementation(libs.androidx.media3.session)
    implementation(libs.androidx.profileinstaller)
    implementation(libs.androidx.window)
    implementation(libs.backdrop)
    implementation(libs.androidx.graphics.core)
    implementation(libs.androidx.pdf.compose)
    implementation(libs.androidx.pdf.document.service)
    // Bundled 中文+拉丁 OCR（免 Play 服务下模型）；扫描 PDF 选中用
    implementation(libs.mlkit.text.recognition.chinese)
    implementation(libs.kotlinx.coroutines.play.services)
    testImplementation(libs.junit4)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.mockk)
    testImplementation(libs.kotlin.reflect)
    testImplementation(libs.kotlin.compiler.embeddable)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui)
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.espresso.core)
    androidTestImplementation(libs.androidx.test.rules)
    debugImplementation(libs.androidx.compose.ui.tooling)
    // 仅 debug：Compose composition tracing 的前置依赖，用于定量看过渡窗内「哪几个 Composable 在重组」。
    // 注意：只有用 Perfetto protobuf 采集并开启 android.tracing_perfetto 数据源时才输出 Composable 名字切片；
    // atrace 文本模式（scripts/_atrace_*.py 走的路径）只能看到 Compose:recompose 这类无名段。
    debugImplementation(libs.androidx.compose.runtime.tracing)
    if (lightspotComposeTracingRelease) {
        releaseImplementation(libs.androidx.compose.runtime.tracing)
        // 版本须与 runtime-tracing 传递来的 tracing-perfetto 一致（当前 1.0.1）；打进包后无需 sideload 本地库
        releaseRuntimeOnly(libs.androidx.tracing.perfetto.binary)
    }
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
