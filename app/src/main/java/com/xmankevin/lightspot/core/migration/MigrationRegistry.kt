package com.xmankevin.lightspot.core.migration

/**
 * 从 14807 起的版本差异账本：每版必须声明有变化或无存储变化。
 * 版本窗口选择见 [MigrationRegistry.plan]。
 */
data class MigrationStepDescriptor(
    val id: String,
    val introducedIn: Int,
    val dependsOn: List<String> = emptyList(),
    val affectedStores: List<String> = emptyList(),
)

data class MigrationReleaseDeclaration(
    val versionCode: Int,
    val noStorageChanges: Boolean = false,
    val changes: List<MigrationStepDescriptor> = emptyList(),
)

enum class MigrationWindowKind {
    FRESH_INSTALL,
    LEGACY_BASELINE_14807,
    MANIFEST_CHAIN,
    SAME_VERSION_RECOVERY,
    /** 个人配置导入后：重检当前目标版本及以前全部 step，忽略已完成水印。 */
    CONFIG_IMPORT_REINSPECT,
}

data class MigrationPlan(
    val fromVersion: Int,
    val targetVersion: Int,
    val windowKind: MigrationWindowKind,
    val mergedVersionCodes: List<Int>,
    val candidateStepIds: List<String>,
)

class InvalidMigrationRegistryException(message: String) : IllegalArgumentException(message)

class MigrationDowngradeException(message: String) : IllegalArgumentException(message)

class MigrationRegistry private constructor(
    private val releases: Map<Int, MigrationReleaseDeclaration>,
    private val stepsById: Map<String, MigrationStepDescriptor>,
) {
    fun stepIds(): Set<String> = stepsById.keys.toSet()

    fun descriptor(id: String): MigrationStepDescriptor? = stepsById[id]

    fun manifestFingerprint(): String {
        val canonical = stepsById.entries
            .sortedBy { it.key }
            .joinToString("|") { (id, step) ->
                "$id:${step.introducedIn}:${step.dependsOn.sorted().joinToString(",")}"
            }
        return Integer.toHexString(canonical.hashCode())
    }

    fun plan(
        fromVersion: Int,
        targetVersion: Int,
        completedStepIds: Set<String> = emptySet(),
    ): MigrationPlan {
        if (fromVersion > targetVersion) {
            throw MigrationDowngradeException("拒绝降级：$fromVersion → $targetVersion")
        }
        val windowKind = when {
            fromVersion == 0 -> MigrationWindowKind.FRESH_INSTALL
            fromVersion == targetVersion -> MigrationWindowKind.SAME_VERSION_RECOVERY
            fromVersion < BASELINE_VERSION_CODE -> MigrationWindowKind.LEGACY_BASELINE_14807
            else -> MigrationWindowKind.MANIFEST_CHAIN
        }
        val mergedVersionCodes = mergedCodes(windowKind, fromVersion, targetVersion)
        val candidates = candidateSteps(windowKind, fromVersion, targetVersion, completedStepIds)
        return MigrationPlan(
            fromVersion = fromVersion,
            targetVersion = targetVersion,
            windowKind = windowKind,
            mergedVersionCodes = mergedVersionCodes,
            candidateStepIds = topoSort(candidates),
        )
    }

    /**
     * 导入旧包后：按覆盖安装旧版→当前版的窗口重检全部 step，不跳过已完成水印。
     * inspect 仍决定是否真正执行。
     */
    fun planForConfigImport(targetVersion: Int): MigrationPlan {
        if (targetVersion < BASELINE_VERSION_CODE) {
            throw InvalidMigrationRegistryException("导入转换目标不得低于 $BASELINE_VERSION_CODE")
        }
        val fromVersion = BASELINE_VERSION_CODE - 1
        val windowKind = MigrationWindowKind.CONFIG_IMPORT_REINSPECT
        val candidates = candidateSteps(windowKind, fromVersion, targetVersion, completedStepIds = emptySet())
        return MigrationPlan(
            fromVersion = fromVersion,
            targetVersion = targetVersion,
            windowKind = windowKind,
            mergedVersionCodes = (BASELINE_VERSION_CODE..targetVersion).filter { it in releases },
            candidateStepIds = topoSort(candidates),
        )
    }

    private fun mergedCodes(
        kind: MigrationWindowKind,
        fromVersion: Int,
        targetVersion: Int,
    ): List<Int> = when (kind) {
        MigrationWindowKind.FRESH_INSTALL -> emptyList()
        MigrationWindowKind.SAME_VERSION_RECOVERY -> listOf(fromVersion)
        MigrationWindowKind.LEGACY_BASELINE_14807 ->
            (BASELINE_VERSION_CODE..targetVersion).filter { it in releases }
        MigrationWindowKind.MANIFEST_CHAIN ->
            ((fromVersion + 1)..targetVersion).filter { it in releases }
        MigrationWindowKind.CONFIG_IMPORT_REINSPECT ->
            (BASELINE_VERSION_CODE..targetVersion).filter { it in releases }
    }

    private fun candidateSteps(
        kind: MigrationWindowKind,
        fromVersion: Int,
        targetVersion: Int,
        completedStepIds: Set<String>,
    ): List<MigrationStepDescriptor> {
        if (kind == MigrationWindowKind.FRESH_INSTALL) return emptyList()
        val inWindow = stepsById.values.filter { step ->
            when (kind) {
                MigrationWindowKind.SAME_VERSION_RECOVERY,
                MigrationWindowKind.CONFIG_IMPORT_REINSPECT,
                ->
                    step.introducedIn <= targetVersion
                MigrationWindowKind.LEGACY_BASELINE_14807,
                MigrationWindowKind.MANIFEST_CHAIN,
                ->
                    fromVersion < step.introducedIn && step.introducedIn <= targetVersion
                MigrationWindowKind.FRESH_INSTALL -> false
            }
        }
        if (kind == MigrationWindowKind.CONFIG_IMPORT_REINSPECT) return inWindow
        return inWindow.filterNot { it.id in completedStepIds }
    }

    private fun topoSort(steps: List<MigrationStepDescriptor>): List<String> {
        if (steps.isEmpty()) return emptyList()
        val ids = steps.map { it.id }.toSet()
        val remaining = steps.associateBy { it.id }.toMutableMap()
        val inDegree = remaining.keys.associateWith { id ->
            remaining.getValue(id).dependsOn.count { dep -> dep in ids }
        }.toMutableMap()
        val ready = inDegree.filter { it.value == 0 }.keys.sorted().toMutableList()
        val ordered = ArrayList<String>(remaining.size)
        while (ready.isNotEmpty()) {
            val id = ready.removeAt(0)
            ordered += id
            remaining.remove(id)
            val newlyReady = ArrayList<String>()
            for (other in remaining.values) {
                if (id in other.dependsOn) {
                    val next = (inDegree.getValue(other.id) - 1).coerceAtLeast(0)
                    inDegree[other.id] = next
                    if (next == 0) newlyReady += other.id
                }
            }
            ready += newlyReady
            ready.sort()
        }
        if (ordered.size != ids.size) {
            throw InvalidMigrationRegistryException("step dependsOn cycle")
        }
        return ordered
    }

    companion object {
        const val BASELINE_VERSION_CODE = 14807

        fun fromDeclarations(declarations: List<MigrationReleaseDeclaration>): MigrationRegistry {
            if (declarations.isEmpty()) {
                throw InvalidMigrationRegistryException("release manifest 不能为空")
            }
            val byVersion = LinkedHashMap<Int, MigrationReleaseDeclaration>()
            val stepsById = LinkedHashMap<String, MigrationStepDescriptor>()
            for (release in declarations) {
                validateRelease(release)
                if (release.versionCode in byVersion) {
                    throw InvalidMigrationRegistryException("重复 versionCode ${release.versionCode}")
                }
                byVersion[release.versionCode] = release
                for (step in release.changes) {
                    if (step.id in stepsById) {
                        throw InvalidMigrationRegistryException("重复 step id ${step.id}")
                    }
                    stepsById[step.id] = step
                }
            }
            val versions = byVersion.keys.sorted()
            if (versions.first() < BASELINE_VERSION_CODE) {
                throw InvalidMigrationRegistryException(
                    "不得登记 $BASELINE_VERSION_CODE 以前的逐版 manifest（收到 ${versions.first()}）",
                )
            }
            if (versions.first() != BASELINE_VERSION_CODE) {
                throw InvalidMigrationRegistryException("manifest 必须从 $BASELINE_VERSION_CODE 起连续")
            }
            for (i in 1 until versions.size) {
                if (versions[i] != versions[i - 1] + 1) {
                    val missing = versions[i - 1] + 1
                    throw InvalidMigrationRegistryException("14807 起必须连续，缺少 $missing")
                }
            }
            for (step in stepsById.values) {
                for (dep in step.dependsOn) {
                    if (dep !in stepsById) {
                        throw InvalidMigrationRegistryException("未知 dependsOn $dep")
                    }
                }
            }
            detectCycle(stepsById)
            return MigrationRegistry(byVersion, stepsById)
        }

        private fun validateRelease(release: MigrationReleaseDeclaration) {
            if (release.versionCode < BASELINE_VERSION_CODE) {
                throw InvalidMigrationRegistryException(
                    "不得登记 $BASELINE_VERSION_CODE 以前的逐版 manifest（收到 ${release.versionCode}）",
                )
            }
            if (release.noStorageChanges && release.changes.isNotEmpty()) {
                throw InvalidMigrationRegistryException("不得同时声明 noStorageChanges 与 changes")
            }
            if (!release.noStorageChanges && release.changes.isEmpty()) {
                throw InvalidMigrationRegistryException("有存储变化的版本不得空 changes")
            }
            for (step in release.changes) {
                if (step.introducedIn != release.versionCode) {
                    throw InvalidMigrationRegistryException(
                        "step ${step.id} introducedIn=${step.introducedIn} 必须等于 ${release.versionCode}",
                    )
                }
                if (step.id.isBlank()) {
                    throw InvalidMigrationRegistryException("step id 不能为空")
                }
            }
        }

        private fun detectCycle(stepsById: Map<String, MigrationStepDescriptor>) {
            val visiting = HashSet<String>()
            val visited = HashSet<String>()
            fun dfs(id: String) {
                if (id in visited) return
                if (id in visiting) {
                    throw InvalidMigrationRegistryException("step dependsOn cycle")
                }
                visiting += id
                for (dep in stepsById.getValue(id).dependsOn) {
                    dfs(dep)
                }
                visiting -= id
                visited += id
            }
            for (id in stepsById.keys) dfs(id)
        }
    }
}
